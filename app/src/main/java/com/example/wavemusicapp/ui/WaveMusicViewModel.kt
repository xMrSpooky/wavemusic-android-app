package com.example.wavemusicapp.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.wavemusicapp.data.local.AppDatabase
import com.example.wavemusicapp.data.media.LocalAudioScanner
import com.example.wavemusicapp.data.preferences.AudioEffectsPreferences
import com.example.wavemusicapp.data.preferences.ScanPreferences
import com.example.wavemusicapp.data.preferences.ThemePreferences
import com.example.wavemusicapp.data.repository.MusicRepository
import com.example.wavemusicapp.model.AudioFolderInfo
import com.example.wavemusicapp.model.PlaylistWithSongs
import com.example.wavemusicapp.model.ScanSettings
import com.example.wavemusicapp.model.Song
import com.example.wavemusicapp.model.ThemeMode
import com.example.wavemusicapp.player.EqualizerPreset
import com.example.wavemusicapp.player.MusicPlayerController
import com.example.wavemusicapp.player.PlaybackEffectsBridge
import com.example.wavemusicapp.player.PlayerUiState
import com.example.wavemusicapp.player.SleepTimerOption
import com.example.wavemusicapp.player.SleepTimerState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class FilterCategory {
    ALL,
    ARTIST,
    GENRE
}

class WaveMusicViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    private val scanner = LocalAudioScanner(application)
    private val scanPreferences = ScanPreferences(application)
    private val repository = MusicRepository(database.musicDao(), scanner, scanPreferences)
    private val themePreferences = ThemePreferences(application)
    private val audioEffectsPreferences = AudioEffectsPreferences(application)
    private val playerController = MusicPlayerController(application)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _filterCategory = MutableStateFlow(FilterCategory.ALL)
    val filterCategory: StateFlow<FilterCategory> = _filterCategory.asStateFlow()

    private val _selectedArtist = MutableStateFlow<String?>(null)
    val selectedArtist: StateFlow<String?> = _selectedArtist.asStateFlow()

    private val _selectedGenre = MutableStateFlow<String?>(null)
    val selectedGenre: StateFlow<String?> = _selectedGenre.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _hasAudioPermission = MutableStateFlow(false)
    val hasAudioPermission: StateFlow<Boolean> = _hasAudioPermission.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>()
    val snackbarMessages = _snackbarMessages.asSharedFlow()

    val allSongs: StateFlow<List<Song>> = repository.songs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteUris: StateFlow<Set<String>> = repository.favoriteUris
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val playlists: StateFlow<List<PlaylistWithSongs>> = repository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val themeMode: StateFlow<ThemeMode> = themePreferences.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.SYSTEM)

    val scanSettings: StateFlow<ScanSettings> = repository.scanSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ScanSettings())

    val detectedFolders: StateFlow<List<AudioFolderInfo>> = repository.detectedFolders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playerState: StateFlow<PlayerUiState> = playerController.state

    val waveformLevels: StateFlow<List<Float>> = PlaybackEffectsBridge.waveformLevels
    val sleepTimerState: StateFlow<SleepTimerState> = PlaybackEffectsBridge.sleepTimerState
    val equalizerPreset: StateFlow<EqualizerPreset> = PlaybackEffectsBridge.equalizerPreset

    val availableArtists: StateFlow<List<String>> = allSongs
        .map { songs -> songs.map { it.artist }.distinct().sorted() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val availableGenres: StateFlow<List<String>> = allSongs
        .map { songs -> songs.map { it.genre }.distinct().sorted() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredSongs: StateFlow<List<Song>> = combine(
        allSongs,
        _searchQuery,
        _selectedArtist,
        _selectedGenre
    ) { songs, query, artist, genre ->
        val trimmed = query.trim().lowercase()
        songs.filter { song ->
            val matchesQuery = trimmed.isEmpty() ||
                song.title.lowercase().contains(trimmed) ||
                song.artist.lowercase().contains(trimmed) ||
                song.genre.lowercase().contains(trimmed) ||
                song.album.lowercase().contains(trimmed)
            val matchesArtist = artist == null || song.artist == artist
            val matchesGenre = genre == null || song.genre == genre
            matchesQuery && matchesArtist && matchesGenre
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteSongs: StateFlow<List<Song>> = combine(allSongs, favoriteUris) { songs, favs ->
        songs.filter { it.uri in favs }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        if (com.example.wavemusicapp.player.PlaybackService.isRunning) {
            playerController.connect()
        }
        viewModelScope.launch {
            audioEffectsPreferences.equalizerPreset.collect { savedPreset ->
                PlaybackEffectsBridge.updateEqualizerPreset(savedPreset)
            }
        }
    }

    override fun onCleared() {
        playerController.disconnect()
        super.onCleared()
    }

    fun onPermissionUpdated(granted: Boolean) {
        _hasAudioPermission.value = granted
        if (granted) {
            refreshLibrary()
        }
    }

    fun refreshLibrary() {
        viewModelScope.launch {
            _isScanning.value = true
            try {
                repository.refreshDeviceLibrary()
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun importLocalFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val count = repository.importLocalFiles(uris)
            if (count > 0) {
                val msg = if (count == 1) "1 canción agregada a tu biblioteca" else "$count canciones agregadas a tu biblioteca"
                _snackbarMessages.emit(msg)
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectFilterCategory(category: FilterCategory) {
        _filterCategory.value = category
        when (category) {
            FilterCategory.ALL -> {
                _selectedArtist.value = null
                _selectedGenre.value = null
            }
            FilterCategory.ARTIST -> _selectedGenre.value = null
            FilterCategory.GENRE -> _selectedArtist.value = null
        }
    }

    fun selectArtist(artist: String?) {
        _selectedArtist.value = if (_selectedArtist.value == artist) null else artist
    }

    fun selectGenre(genre: String?) {
        _selectedGenre.value = if (_selectedGenre.value == genre) null else genre
    }

    fun toggleFavorite(song: Song) {
        viewModelScope.launch {
            repository.toggleFavorite(song.uri)
        }
    }

    fun createPlaylist(name: String, accentIndex: Int) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.createPlaylist(name, accentIndex)
            _snackbarMessages.emit("Lista \"$name\" creada")
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            repository.renamePlaylist(playlistId, newName)
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            _snackbarMessages.emit("Lista eliminada")
        }
    }

    fun addSongToPlaylist(playlistId: Long, song: Song, playlistName: String? = null) {
        viewModelScope.launch {
            repository.addSongToPlaylist(playlistId, song.uri)
            val msg = if (playlistName != null) {
                "Agregada a \"$playlistName\""
            } else {
                "Canción agregada a la lista"
            }
            _snackbarMessages.emit(msg)
        }
    }

    fun removeSongFromPlaylist(playlistId: Long, songUri: String) {
        viewModelScope.launch {
            repository.removeSongFromPlaylist(playlistId, songUri)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            themePreferences.setThemeMode(mode)
        }
    }

    fun setExcludeWhatsApp(enabled: Boolean) {
        viewModelScope.launch {
            repository.setExcludeWhatsApp(enabled)
        }
    }

    fun setExcludeShortAudio(enabled: Boolean) {
        viewModelScope.launch {
            repository.setExcludeShortAudio(enabled)
        }
    }

    fun toggleExcludedFolder(folderPath: String) {
        viewModelScope.launch {
            repository.toggleExcludedFolder(folderPath)
        }
    }

    fun addExcludedFolderFromTreeUri(treeUri: Uri) {
        val folderPath = LocalAudioScanner.extractFolderPathFromTreeUri(treeUri)
        viewModelScope.launch {
            if (folderPath != null) {
                repository.addExcludedFolder(folderPath)
                _snackbarMessages.emit("Carpeta excluida: $folderPath")
            } else {
                _snackbarMessages.emit("No se pudo leer esa carpeta")
            }
        }
    }

    fun removeExcludedFolder(folderPath: String) {
        viewModelScope.launch {
            repository.removeExcludedFolder(folderPath)
        }
    }

    fun playSong(song: Song, queue: List<Song>) {
        playerController.playSong(song, queue)
    }

    fun playQueueShuffled(songs: List<Song>) {
        if (songs.isEmpty()) return
        val shuffled = songs.shuffled()
        playerController.playSong(shuffled.first(), shuffled)
    }

    fun togglePlayPause() = playerController.togglePlayPause()

    fun seekTo(positionMs: Long) = playerController.seekTo(positionMs)

    fun skipNext() = playerController.skipToNext()

    fun skipPrevious() = playerController.skipToPrevious()

    fun skipToQueueIndex(index: Int) = playerController.skipToQueueIndex(index)

    fun toggleShuffle() = playerController.toggleShuffle()

    fun cycleRepeatMode() = playerController.cycleRepeatMode()

    fun selectSleepTimer(option: SleepTimerOption) {
        PlaybackEffectsBridge.requestSleepTimer(option)
        viewModelScope.launch {
            val msg = if (option == SleepTimerOption.OFF) {
                "Temporizador desactivado"
            } else {
                "Temporizador: ${option.label}"
            }
            _snackbarMessages.emit(msg)
        }
    }

    fun selectEqualizerPreset(preset: EqualizerPreset) {
        PlaybackEffectsBridge.updateEqualizerPreset(preset)
        viewModelScope.launch {
            audioEffectsPreferences.setEqualizerPreset(preset)
        }
    }
}
