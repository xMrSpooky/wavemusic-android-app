package com.example.wavemusicapp.model

data class Song(
    val id: String,
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val durationMs: Long,
    val albumArtUri: String?,
    val isImported: Boolean = false,
    val folderPath: String = "",
    val folderName: String = "",
    val isWhatsApp: Boolean = false
)

data class PlaylistWithSongs(
    val id: Long,
    val name: String,
    val accentIndex: Int,
    val createdAt: Long,
    val songUris: List<String>
)

data class AudioFolderInfo(
    val folderPath: String,
    val folderName: String,
    val songCount: Int,
    val isWhatsApp: Boolean
)

data class ScanSettings(
    val excludeWhatsApp: Boolean = true,
    val excludeShortAudio: Boolean = false,
    val excludedFolders: Set<String> = emptySet()
)

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}
