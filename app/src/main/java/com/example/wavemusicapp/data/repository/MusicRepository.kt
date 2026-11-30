package com.example.wavemusicapp.data.repository

import android.net.Uri
import com.example.wavemusicapp.data.local.FavoriteEntity
import com.example.wavemusicapp.data.local.MusicDao
import com.example.wavemusicapp.data.local.PlaylistEntity
import com.example.wavemusicapp.data.local.PlaylistSongEntity
import com.example.wavemusicapp.data.media.LocalAudioScanner
import com.example.wavemusicapp.data.preferences.ScanPreferences
import com.example.wavemusicapp.model.AudioFolderInfo
import com.example.wavemusicapp.model.PlaylistWithSongs
import com.example.wavemusicapp.model.ScanSettings
import com.example.wavemusicapp.model.Song
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class MusicRepository(
    private val dao: MusicDao,
    private val scanner: LocalAudioScanner,
    private val scanPreferences: ScanPreferences
) {
    private val rawDeviceSongs = MutableStateFlow<List<Song>>(emptyList())

    val scanSettings: Flow<ScanSettings> = scanPreferences.scanSettings

    val detectedFolders: Flow<List<AudioFolderInfo>> = rawDeviceSongs.map { songs ->
        songs
            .filter { it.folderPath.isNotBlank() }
            .groupBy { it.folderPath }
            .map { (path, group) ->
                AudioFolderInfo(
                    folderPath = path,
                    folderName = group.first().folderName,
                    songCount = group.size,
                    isWhatsApp = group.any { it.isWhatsApp }
                )
            }
            .sortedWith(compareByDescending<AudioFolderInfo> { it.isWhatsApp }.thenBy { it.folderName.lowercase() })
    }

    val songs: Flow<List<Song>> = combine(
        rawDeviceSongs,
        dao.observeImportedSongs(),
        scanSettings
    ) { scanned, importedEntities, settings ->
        val filteredScanned = scanned.filter { song ->
            if (settings.excludeWhatsApp && song.isWhatsApp) return@filter false
            if (settings.excludeShortAudio && song.durationMs in 1L..14_999L) return@filter false
            val isFolderExcluded = settings.excludedFolders.any { excluded ->
                song.folderPath.equals(excluded, ignoreCase = true) ||
                    song.folderPath.startsWith("$excluded/", ignoreCase = true)
            }
            !isFolderExcluded
        }

        val imported = importedEntities.map { entity ->
            Song(
                id = "imported_${entity.uri.hashCode()}",
                uri = entity.uri,
                title = entity.title,
                artist = entity.artist,
                album = entity.album,
                genre = entity.genre,
                durationMs = entity.durationMs,
                albumArtUri = entity.artCachePath,
                isImported = true
            )
        }
        val merged = LinkedHashMap<String, Song>()
        imported.forEach { merged[it.uri] = it }
        filteredScanned.forEach { merged.putIfAbsent(it.uri, it) }
        merged.values.toList().sortedBy { it.title.lowercase() }
    }

    val favoriteUris: Flow<Set<String>> = dao.observeFavoriteUris().map { it.toSet() }

    val playlists: Flow<List<PlaylistWithSongs>> = dao.observePlaylistsWithSongs().map { list ->
        list.map { entry ->
            PlaylistWithSongs(
                id = entry.playlist.id,
                name = entry.playlist.name,
                accentIndex = entry.playlist.accentIndex,
                createdAt = entry.playlist.createdAt,
                songUris = entry.songs.sortedBy { it.position }.map { it.songUri }
            )
        }
    }

    suspend fun refreshDeviceLibrary(): Int {
        val found = scanner.scanDeviceAudio()
        rawDeviceSongs.value = found
        return found.size
    }

    suspend fun setExcludeWhatsApp(enabled: Boolean) {
        scanPreferences.setExcludeWhatsApp(enabled)
    }

    suspend fun setExcludeShortAudio(enabled: Boolean) {
        scanPreferences.setExcludeShortAudio(enabled)
    }

    suspend fun toggleExcludedFolder(folderPath: String) {
        scanPreferences.toggleExcludedFolder(folderPath)
    }

    suspend fun addExcludedFolder(folderPath: String) {
        scanPreferences.addExcludedFolder(folderPath)
    }

    suspend fun removeExcludedFolder(folderPath: String) {
        scanPreferences.removeExcludedFolder(folderPath)
    }

    suspend fun importLocalFiles(uris: List<Uri>): Int {
        if (uris.isEmpty()) return 0
        val imported = uris.mapNotNull { scanner.extractImportedSong(it) }
        if (imported.isNotEmpty()) {
            dao.insertImportedSongs(imported)
        }
        return imported.size
    }

    suspend fun removeImportedSong(uri: String) {
        dao.deleteImportedSong(uri)
    }

    suspend fun toggleFavorite(songUri: String) {
        if (dao.isFavorite(songUri)) {
            dao.removeFavorite(songUri)
        } else {
            dao.addFavorite(FavoriteEntity(songUri = songUri))
        }
    }

    suspend fun createPlaylist(name: String, accentIndex: Int): Long {
        return dao.insertPlaylist(
            PlaylistEntity(
                name = name.trim(),
                accentIndex = accentIndex
            )
        )
    }

    suspend fun renamePlaylist(playlistId: Long, newName: String) {
        dao.renamePlaylist(playlistId, newName.trim())
    }

    suspend fun deletePlaylist(playlistId: Long) {
        dao.deletePlaylist(playlistId)
    }

    suspend fun addSongToPlaylist(playlistId: Long, songUri: String) {
        val nextPos = dao.getNextPositionForPlaylist(playlistId)
        dao.insertPlaylistSong(
            PlaylistSongEntity(
                playlistId = playlistId,
                songUri = songUri,
                position = nextPos
            )
        )
    }

    suspend fun removeSongFromPlaylist(playlistId: Long, songUri: String) {
        dao.removeSongFromPlaylist(playlistId, songUri)
    }
}
