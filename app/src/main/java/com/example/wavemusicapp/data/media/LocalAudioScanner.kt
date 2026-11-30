package com.example.wavemusicapp.data.media

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.wavemusicapp.R
import com.example.wavemusicapp.data.local.ImportedSongEntity
import com.example.wavemusicapp.data.preferences.ScanPreferences
import com.example.wavemusicapp.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class LocalAudioScanner(private val context: Context) {

    suspend fun scanDeviceAudio(): List<Song> = withContext(Dispatchers.IO) {
        val songs = mutableListOf<Song>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            @Suppress("DEPRECATION")
            add(MediaStore.Audio.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
                add(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.Audio.Media.GENRE)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"

        val unknownArtist = context.getString(R.string.unknown_artist)
        val unknownAlbum = context.getString(R.string.unknown_album)
        val unknownGenre = context.getString(R.string.unknown_genre)
        val albumArtBase = Uri.parse("content://media/external/audio/albumart")

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val relativePathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else {
                    -1
                }
                val bucketCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
                } else {
                    -1
                }
                val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val duration = cursor.getLong(durationCol)
                    if (duration < 1000L) continue

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    val albumId = cursor.getLong(albumIdCol)
                    val artUri = if (albumId > 0L) {
                        ContentUris.withAppendedId(albumArtBase, albumId).toString()
                    } else {
                        null
                    }

                    val rawTitle = cursor.getString(titleCol)?.trim().orEmpty()
                    val rawArtist = cursor.getString(artistCol)?.trim().orEmpty()
                    val rawAlbum = cursor.getString(albumCol)?.trim().orEmpty()
                    val rawGenre = if (genreCol >= 0) cursor.getString(genreCol)?.trim().orEmpty() else ""

                    val rawRelative = if (relativePathCol >= 0) {
                        cursor.getString(relativePathCol)?.trim().orEmpty()
                    } else {
                        ""
                    }
                    val rawDataPath = if (dataCol >= 0) {
                        cursor.getString(dataCol)?.trim().orEmpty()
                    } else {
                        ""
                    }
                    val rawBucket = if (bucketCol >= 0) {
                        cursor.getString(bucketCol)?.trim().orEmpty()
                    } else {
                        ""
                    }

                    val folderPath = resolveFolderPath(rawRelative, rawDataPath)
                    val folderName = rawBucket.ifBlank {
                        folderPath.substringAfterLast('/').ifBlank { "Almacenamiento" }
                    }
                    val title = rawTitle.ifBlank { "Audio $id" }
                    val isWhatsApp = isWhatsAppAudio(folderPath, folderName, title, rawDataPath)

                    val artist = if (rawArtist.isBlank() || rawArtist == "<unknown>") unknownArtist else rawArtist
                    val album = if (rawAlbum.isBlank() || rawAlbum == "<unknown>") unknownAlbum else rawAlbum
                    val genre = if (rawGenre.isBlank() || rawGenre == "<unknown>") unknownGenre else rawGenre

                    songs.add(
                        Song(
                            id = "media_$id",
                            uri = contentUri.toString(),
                            title = title,
                            artist = artist,
                            album = album,
                            genre = genre,
                            durationMs = duration,
                            albumArtUri = artUri,
                            isImported = false,
                            folderPath = folderPath,
                            folderName = folderName,
                            isWhatsApp = isWhatsApp
                        )
                    )
                }
            }
        }
        songs
    }

    suspend fun extractImportedSong(uri: Uri): ImportedSongEntity? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }

        val fallbackTitle = resolveDisplayName(uri)
            ?.substringBeforeLast('.')
            ?.ifBlank { null }
            ?: "Audio local"

        val unknownArtist = context.getString(R.string.unknown_artist)
        val unknownAlbum = context.getString(R.string.unknown_album)
        val unknownGenre = context.getString(R.string.unknown_genre)

        var title = fallbackTitle
        var artist = unknownArtist
        var album = unknownAlbum
        var genre = unknownGenre
        var durationMs = 0L
        var artCachePath: String? = null

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.trim()?.takeIf { it.isNotBlank() }?.let { title = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.trim()?.takeIf { it.isNotBlank() && it != "<unknown>" }?.let { artist = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.trim()?.takeIf { it.isNotBlank() && it != "<unknown>" }?.let { album = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                ?.trim()?.takeIf { it.isNotBlank() && it != "<unknown>" }?.let { genre = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.let { durationMs = it }

            val artBytes = retriever.embeddedPicture
            if (artBytes != null && artBytes.isNotEmpty()) {
                val coversDir = File(context.filesDir, "covers").apply { mkdirs() }
                val coverFile = File(coversDir, "cover_${uri.toString().hashCode()}.jpg")
                coverFile.writeBytes(artBytes)
                artCachePath = Uri.fromFile(coverFile).toString()
            }
        } catch (_: Exception) {
            // Fallback metadata already prepared above
        } finally {
            runCatching { retriever.release() }
        }

        ImportedSongEntity(
            uri = uri.toString(),
            title = title,
            artist = artist,
            album = album,
            genre = genre,
            durationMs = durationMs,
            artCachePath = artCachePath
        )
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull()
    }

    companion object {
        fun extractFolderPathFromTreeUri(treeUri: Uri): String? {
            return runCatching {
                val docId = DocumentsContract.getTreeDocumentId(treeUri)
                val relative = if (docId.contains(':')) {
                    docId.substringAfter(':')
                } else {
                    docId
                }
                ScanPreferences.normalizeFolderPath(relative).takeIf { it.isNotEmpty() }
            }.getOrNull()
        }

        private fun resolveFolderPath(relativePath: String, dataPath: String): String {
            val normalizedRel = ScanPreferences.normalizeFolderPath(relativePath)
            if (normalizedRel.isNotEmpty()) return normalizedRel

            if (dataPath.isNotEmpty()) {
                val parent = File(dataPath).parent.orEmpty()
                val stripped = parent
                    .replaceFirst(Regex("^/storage/emulated/\\d+/?"), "")
                    .replaceFirst(Regex("^/storage/[^/]+/?"), "")
                val normalized = ScanPreferences.normalizeFolderPath(stripped)
                if (normalized.isNotEmpty()) return normalized
            }
            return "Almacenamiento"
        }

        private fun isWhatsAppAudio(
            folderPath: String,
            folderName: String,
            title: String,
            dataPath: String
        ): Boolean {
            val combined = "$folderPath $folderName $dataPath".lowercase()
            if (combined.contains("whatsapp") || combined.contains("com.whatsapp")) {
                return true
            }
            val lowerTitle = title.lowercase()
            return (lowerTitle.startsWith("ptt-") || lowerTitle.startsWith("aud-")) &&
                lowerTitle.contains("-wa")
        }
    }
}
