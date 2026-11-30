package com.example.wavemusicapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.wavemusicapp.R
import com.example.wavemusicapp.model.PlaylistWithSongs
import com.example.wavemusicapp.model.Song
import com.example.wavemusicapp.player.PlayerUiState
import com.example.wavemusicapp.ui.components.AlbumArtwork
import com.example.wavemusicapp.ui.components.PastelEmptyState
import com.example.wavemusicapp.ui.components.SongRowItem
import com.example.wavemusicapp.ui.components.formatDuration
import com.example.wavemusicapp.ui.theme.LocalIsDarkTheme
import com.example.wavemusicapp.ui.theme.PlaylistPastelsDark
import com.example.wavemusicapp.ui.theme.PlaylistPastelsLight

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    playlist: PlaylistWithSongs,
    allSongs: List<Song>,
    favoriteUris: Set<String>,
    playerState: PlayerUiState,
    onBack: () -> Unit,
    onPlaySong: (Song, List<Song>) -> Unit,
    onPlayAll: (List<Song>) -> Unit,
    onShuffleAll: (List<Song>) -> Unit,
    onToggleFavorite: (Song) -> Unit,
    onAddSongToPlaylist: (Song) -> Unit,
    onRemoveSongFromPlaylist: (Song) -> Unit,
    onOpenOtherPlaylistPicker: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    val songMap = remember(allSongs) { allSongs.associateBy { it.uri } }
    val playlistSongs = remember(playlist.songUris, songMap) {
        playlist.songUris.mapNotNull { songMap[it] }
    }
    val totalDurationMs = remember(playlistSongs) {
        playlistSongs.sumOf { it.durationMs.coerceAtLeast(0L) }
    }
    val isDark = LocalIsDarkTheme.current
    val swatches = if (isDark) PlaylistPastelsDark else PlaylistPastelsLight
    val swatchColor = swatches[playlist.accentIndex.mod(swatches.size)]

    var showAddSongsSheet by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("playlist_detail_back")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back)
                )
            }
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(
                onClick = { showAddSongsSheet = true },
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .padding(end = 8.dp)
                    .testTag("playlist_add_songs_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Agregar")
            }
        }

        if (playlistSongs.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                PastelEmptyState(
                    title = stringResource(R.string.empty_playlist_songs_title),
                    subtitle = stringResource(R.string.empty_playlist_songs_subtitle),
                    primaryLabel = "Agregar canciones",
                    onPrimaryClick = { showAddSongsSheet = true }
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = swatchColor,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AlbumArtwork(
                                    albumArtUri = playlistSongs.firstOrNull()?.albumArtUri,
                                    modifier = Modifier.size(72.dp),
                                    cornerRadius = 18.dp
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = playlist.name,
                                        style = MaterialTheme.typography.headlineSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "${playlistSongs.size} canciones · ${formatDuration(totalDurationMs)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { onPlayAll(playlistSongs) },
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.action_play_all))
                                }
                                FilledTonalButton(
                                    onClick = { onShuffleAll(playlistSongs) },
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.action_shuffle))
                                }
                            }
                        }
                    }
                }

                items(playlistSongs, key = { it.id }) { song ->
                    val isCurrent = playerState.currentSong?.uri == song.uri
                    SongRowItem(
                        song = song,
                        isCurrent = isCurrent,
                        isPlaying = isCurrent && playerState.isPlaying,
                        isFavorite = song.uri in favoriteUris,
                        onPlay = { onPlaySong(song, playlistSongs) },
                        onToggleFavorite = { onToggleFavorite(song) },
                        onAddToPlaylist = { onOpenOtherPlaylistPicker(song) },
                        onRemoveFromPlaylist = { onRemoveSongFromPlaylist(song) }
                    )
                }
            }
        }
    }

    if (showAddSongsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddSongsSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = "Agregar canciones a \"${playlist.name}\"",
                    style = MaterialTheme.typography.headlineSmall
                )
                Spacer(modifier = Modifier.height(12.dp))
                if (allSongs.isEmpty()) {
                    Text(
                        text = "Primero agrega o escanea canciones locales en tu Biblioteca.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(allSongs, key = { it.id }) { song ->
                            val isAdded = song.uri in playlist.songUris
                            Surface(
                                onClick = {
                                    if (!isAdded) onAddSongToPlaylist(song)
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AlbumArtwork(
                                        albumArtUri = song.albumArtUri,
                                        modifier = Modifier.size(44.dp),
                                        cornerRadius = 10.dp
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = song.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${song.artist} · ${song.genre}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = if (isAdded) Icons.Rounded.Check else Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = if (isAdded) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
