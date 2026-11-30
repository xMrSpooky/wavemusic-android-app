package com.example.wavemusicapp

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.wavemusicapp.model.Song
import com.example.wavemusicapp.model.ThemeMode
import com.example.wavemusicapp.ui.WaveMusicViewModel
import com.example.wavemusicapp.ui.components.AddToPlaylistSheet
import com.example.wavemusicapp.ui.components.CreatePlaylistDialog
import com.example.wavemusicapp.ui.components.MiniPlayerBar
import com.example.wavemusicapp.ui.screens.EqualizerSheet
import com.example.wavemusicapp.ui.screens.FavoritesScreen
import com.example.wavemusicapp.ui.screens.LibraryScreen
import com.example.wavemusicapp.ui.screens.NowPlayingOverlay
import com.example.wavemusicapp.ui.screens.PlaylistDetailScreen
import com.example.wavemusicapp.ui.screens.PlaylistsScreen
import com.example.wavemusicapp.ui.screens.ScanSettingsSheet
import com.example.wavemusicapp.ui.screens.SleepTimerSheet
import com.example.wavemusicapp.ui.theme.LocalIsDarkTheme
import com.example.wavemusicapp.ui.theme.WaveMusicTheme
import kotlinx.serialization.Serializable

@Serializable
data object LibraryRoute

@Serializable
data object FavoritesRoute

@Serializable
data object PlaylistsRoute

@Serializable
data class PlaylistDetailRoute(val playlistId: Long)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: WaveMusicViewModel = viewModel()
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()

            WaveMusicTheme(themeMode = themeMode) {
                WaveMusicApp(viewModel = viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaveMusicApp(viewModel: WaveMusicViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val allSongs by viewModel.allSongs.collectAsStateWithLifecycle()
    val filteredSongs by viewModel.filteredSongs.collectAsStateWithLifecycle()
    val artists by viewModel.availableArtists.collectAsStateWithLifecycle()
    val genres by viewModel.availableGenres.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val filterCategory by viewModel.filterCategory.collectAsStateWithLifecycle()
    val selectedArtist by viewModel.selectedArtist.collectAsStateWithLifecycle()
    val selectedGenre by viewModel.selectedGenre.collectAsStateWithLifecycle()
    val favoriteUris by viewModel.favoriteUris.collectAsStateWithLifecycle()
    val favoriteSongs by viewModel.favoriteSongs.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val scanSettings by viewModel.scanSettings.collectAsStateWithLifecycle()
    val detectedFolders by viewModel.detectedFolders.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val waveformLevels by viewModel.waveformLevels.collectAsStateWithLifecycle()
    val sleepTimerState by viewModel.sleepTimerState.collectAsStateWithLifecycle()
    val equalizerPreset by viewModel.equalizerPreset.collectAsStateWithLifecycle()
    val hasAudioPermission by viewModel.hasAudioPermission.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()

    var showNowPlaying by remember { mutableStateOf(false) }
    var songForPlaylistSheet by remember { mutableStateOf<Song?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showThemeMenu by remember { mutableStateOf(false) }
    var showScanSettings by remember { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val audioGranted = results[audioPermission] == true ||
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        viewModel.onPermissionUpdated(audioGranted)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Notification controls shown automatically when granted */ }

    val importAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importLocalFiles(uris)
        }
    }

    val excludeFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        treeUri?.let { viewModel.addExcludedFolderFromTreeUri(it) }
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        viewModel.onPermissionUpdated(granted)
        if (!granted) {
            val permsToRequest = buildList {
                add(audioPermission)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
            permissionsLauncher.launch(permsToRequest)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val notifGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!notifGranted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val requestAudioAndNotifications = {
        val permsToRequest = buildList {
            add(audioPermission)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        permissionsLauncher.launch(permsToRequest)
    }

    val launchFilePicker = {
        importAudioLauncher.launch(arrayOf("audio/*"))
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isInLibrary = currentDestination?.hasRoute<LibraryRoute>() == true
    val isInFavorites = currentDestination?.hasRoute<FavoritesRoute>() == true
    val isInPlaylists = currentDestination?.hasRoute<PlaylistsRoute>() == true ||
        currentDestination?.hasRoute<PlaylistDetailRoute>() == true

    val navigateToTopLevel: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp
        val isDark = LocalIsDarkTheme.current

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.headlineSmall
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showScanSettings = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("scan_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = stringResource(R.string.cd_scan_settings),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { showThemeMenu = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("theme_toggle_button")
                            ) {
                                Icon(
                                    imageVector = when (themeMode) {
                                        ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                                        ThemeMode.LIGHT -> if (isDark) Icons.Outlined.LightMode else Icons.Rounded.LightMode
                                        ThemeMode.DARK -> if (isDark) Icons.Rounded.DarkMode else Icons.Outlined.DarkMode
                                    },
                                    contentDescription = stringResource(R.string.cd_theme),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            DropdownMenu(
                                expanded = showThemeMenu,
                                onDismissRequest = { showThemeMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.theme_mode_auto)) },
                                    leadingIcon = { Icon(Icons.Rounded.BrightnessAuto, contentDescription = null) },
                                    trailingIcon = {
                                        if (themeMode == ThemeMode.SYSTEM) {
                                            Icon(Icons.Rounded.Check, contentDescription = null)
                                        }
                                    },
                                    onClick = {
                                        viewModel.setThemeMode(ThemeMode.SYSTEM)
                                        showThemeMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.theme_mode_light)) },
                                    leadingIcon = { Icon(Icons.Rounded.LightMode, contentDescription = null) },
                                    trailingIcon = {
                                        if (themeMode == ThemeMode.LIGHT) {
                                            Icon(Icons.Rounded.Check, contentDescription = null)
                                        }
                                    },
                                    onClick = {
                                        viewModel.setThemeMode(ThemeMode.LIGHT)
                                        showThemeMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.theme_mode_dark)) },
                                    leadingIcon = { Icon(Icons.Rounded.DarkMode, contentDescription = null) },
                                    trailingIcon = {
                                        if (themeMode == ThemeMode.DARK) {
                                            Icon(Icons.Rounded.Check, contentDescription = null)
                                        }
                                    },
                                    onClick = {
                                        viewModel.setThemeMode(ThemeMode.DARK)
                                        showThemeMenu = false
                                    }
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        AnimatedVisibility(
                            visible = playerState.currentSong != null,
                            enter = slideInVertically { it } + fadeIn(),
                            exit = slideOutVertically { it } + fadeOut()
                        ) {
                            val activeSong = playerState.currentSong
                            MiniPlayerBar(
                                playerState = playerState,
                                isFavorite = activeSong != null && activeSong.uri in favoriteUris,
                                onOpenNowPlaying = { showNowPlaying = true },
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onSkipNext = viewModel::skipNext,
                                onToggleFavorite = { activeSong?.let(viewModel::toggleFavorite) }
                            )
                        }

                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            tonalElevation = 2.dp
                        ) {
                            NavigationBarItem(
                                selected = isInLibrary,
                                onClick = { navigateToTopLevel(LibraryRoute) },
                                icon = {
                                    Icon(
                                        imageVector = if (isInLibrary) Icons.Rounded.LibraryMusic else Icons.Outlined.LibraryMusic,
                                        contentDescription = null
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_library)) },
                                colors = NavigationBarItemDefaults.colors(
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.testTag("nav_library")
                            )
                            NavigationBarItem(
                                selected = isInFavorites,
                                onClick = { navigateToTopLevel(FavoritesRoute) },
                                icon = {
                                    Icon(
                                        imageVector = if (isInFavorites) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                        contentDescription = null
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_favorites)) },
                                colors = NavigationBarItemDefaults.colors(
                                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedIconColor = MaterialTheme.colorScheme.error,
                                    selectedTextColor = MaterialTheme.colorScheme.secondary
                                ),
                                modifier = Modifier.testTag("nav_favorites")
                            )
                            NavigationBarItem(
                                selected = isInPlaylists,
                                onClick = { navigateToTopLevel(PlaylistsRoute) },
                                icon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                        contentDescription = null
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_playlists)) },
                                colors = NavigationBarItemDefaults.colors(
                                    indicatorColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    selectedIconColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.tertiary
                                ),
                                modifier = Modifier.testTag("nav_playlists")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        NavigationRailItem(
                            selected = isInLibrary,
                            onClick = { navigateToTopLevel(LibraryRoute) },
                            icon = {
                                Icon(
                                    imageVector = if (isInLibrary) Icons.Rounded.LibraryMusic else Icons.Outlined.LibraryMusic,
                                    contentDescription = null
                                )
                            },
                            label = { Text(stringResource(R.string.nav_library)) },
                            colors = NavigationRailItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                        NavigationRailItem(
                            selected = isInFavorites,
                            onClick = { navigateToTopLevel(FavoritesRoute) },
                            icon = {
                                Icon(
                                    imageVector = if (isInFavorites) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                    contentDescription = null
                                )
                            },
                            label = { Text(stringResource(R.string.nav_favorites)) },
                            colors = NavigationRailItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.secondaryContainer
                            )
                        )
                        NavigationRailItem(
                            selected = isInPlaylists,
                            onClick = { navigateToTopLevel(PlaylistsRoute) },
                            icon = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                    contentDescription = null
                                )
                            },
                            label = { Text(stringResource(R.string.nav_playlists)) },
                            colors = NavigationRailItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.tertiaryContainer
                            )
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = LibraryRoute,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable<LibraryRoute> {
                            LibraryScreen(
                                songs = filteredSongs,
                                totalLibraryCount = allSongs.size,
                                artists = artists,
                                genres = genres,
                                searchQuery = searchQuery,
                                filterCategory = filterCategory,
                                selectedArtist = selectedArtist,
                                selectedGenre = selectedGenre,
                                favoriteUris = favoriteUris,
                                playerState = playerState,
                                hasAudioPermission = hasAudioPermission,
                                isScanning = isScanning,
                                onSearchQueryChange = viewModel::updateSearchQuery,
                                onSelectFilterCategory = viewModel::selectFilterCategory,
                                onSelectArtist = viewModel::selectArtist,
                                onSelectGenre = viewModel::selectGenre,
                                onPlaySong = viewModel::playSong,
                                onPlayAll = { list -> list.firstOrNull()?.let { viewModel.playSong(it, list) } },
                                onShuffleAll = viewModel::playQueueShuffled,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onAddToPlaylist = { song -> songForPlaylistSheet = song },
                                onRequestAudioPermission = requestAudioAndNotifications,
                                onImportAudioFiles = launchFilePicker,
                                onRefreshScan = viewModel::refreshLibrary
                            )
                        }

                        composable<FavoritesRoute> {
                            FavoritesScreen(
                                favoriteSongs = favoriteSongs,
                                playerState = playerState,
                                onPlaySong = viewModel::playSong,
                                onPlayAll = { list -> list.firstOrNull()?.let { viewModel.playSong(it, list) } },
                                onShuffleAll = viewModel::playQueueShuffled,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onAddToPlaylist = { song -> songForPlaylistSheet = song }
                            )
                        }

                        composable<PlaylistsRoute> {
                            PlaylistsScreen(
                                playlists = playlists,
                                allSongs = allSongs,
                                onOpenPlaylist = { playlistId ->
                                    navController.navigate(PlaylistDetailRoute(playlistId))
                                },
                                onCreatePlaylistClick = { showCreatePlaylistDialog = true },
                                onPlayPlaylist = { songs ->
                                    songs.firstOrNull()?.let { viewModel.playSong(it, songs) }
                                },
                                onRenamePlaylist = viewModel::renamePlaylist,
                                onDeletePlaylist = viewModel::deletePlaylist
                            )
                        }

                        composable<PlaylistDetailRoute> { backStackEntry ->
                            val route = backStackEntry.toRoute<PlaylistDetailRoute>()
                            val playlist = playlists.firstOrNull { it.id == route.playlistId }
                            if (playlist == null) {
                                LaunchedEffect(Unit) {
                                    navController.popBackStack()
                                }
                            } else {
                                PlaylistDetailScreen(
                                    playlist = playlist,
                                    allSongs = allSongs,
                                    favoriteUris = favoriteUris,
                                    playerState = playerState,
                                    onBack = { navController.popBackStack() },
                                    onPlaySong = viewModel::playSong,
                                    onPlayAll = { list -> list.firstOrNull()?.let { viewModel.playSong(it, list) } },
                                    onShuffleAll = viewModel::playQueueShuffled,
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onAddSongToPlaylist = { song ->
                                        viewModel.addSongToPlaylist(playlist.id, song, playlist.name)
                                    },
                                    onRemoveSongFromPlaylist = { song ->
                                        viewModel.removeSongFromPlaylist(playlist.id, song.uri)
                                    },
                                    onOpenOtherPlaylistPicker = { song -> songForPlaylistSheet = song }
                                )
                            }
                        }
                    }

                    if (useRail) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = playerState.currentSong != null,
                            enter = slideInVertically { it } + fadeIn(),
                            exit = slideOutVertically { it } + fadeOut(),
                            modifier = Modifier.align(Alignment.BottomCenter)
                        ) {
                            val activeSong = playerState.currentSong
                            MiniPlayerBar(
                                playerState = playerState,
                                isFavorite = activeSong != null && activeSong.uri in favoriteUris,
                                onOpenNowPlaying = { showNowPlaying = true },
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onSkipNext = viewModel::skipNext,
                                onToggleFavorite = { activeSong?.let(viewModel::toggleFavorite) }
                            )
                        }
                    }
                }
            }
        }

        // Fullscreen Now Playing Overlay
        AnimatedVisibility(
            visible = showNowPlaying && playerState.currentSong != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut()
        ) {
            val activeSong = playerState.currentSong
            NowPlayingOverlay(
                playerState = playerState,
                isFavorite = activeSong != null && activeSong.uri in favoriteUris,
                waveformLevels = waveformLevels,
                sleepTimerState = sleepTimerState,
                equalizerPreset = equalizerPreset,
                onDismiss = { showNowPlaying = false },
                onTogglePlayPause = viewModel::togglePlayPause,
                onSeekTo = viewModel::seekTo,
                onSkipPrevious = viewModel::skipPrevious,
                onSkipNext = viewModel::skipNext,
                onToggleShuffle = viewModel::toggleShuffle,
                onCycleRepeatMode = viewModel::cycleRepeatMode,
                onToggleFavorite = { activeSong?.let(viewModel::toggleFavorite) },
                onAddToPlaylist = { song -> songForPlaylistSheet = song },
                onSelectQueueIndex = viewModel::skipToQueueIndex,
                onOpenSleepTimer = { showSleepTimerSheet = true },
                onOpenEqualizer = { showEqualizerSheet = true }
            )
        }
    }

    songForPlaylistSheet?.let { song ->
        AddToPlaylistSheet(
            song = song,
            playlists = playlists,
            onDismiss = { songForPlaylistSheet = null },
            onSelectPlaylist = { playlist ->
                viewModel.addSongToPlaylist(playlist.id, song, playlist.name)
            },
            onRequestCreatePlaylist = { showCreatePlaylistDialog = true }
        )
    }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylistDialog = false },
            onCreate = { name, accent ->
                viewModel.createPlaylist(name, accent)
                showCreatePlaylistDialog = false
            }
        )
    }

    if (showScanSettings) {
        ScanSettingsSheet(
            scanSettings = scanSettings,
            detectedFolders = detectedFolders,
            onDismiss = { showScanSettings = false },
            onToggleExcludeWhatsApp = viewModel::setExcludeWhatsApp,
            onToggleExcludeShortAudio = viewModel::setExcludeShortAudio,
            onToggleFolderExcluded = viewModel::toggleExcludedFolder,
            onPickFolderToExclude = { excludeFolderLauncher.launch(null) },
            onRemoveExcludedFolder = viewModel::removeExcludedFolder
        )
    }

    if (showSleepTimerSheet) {
        SleepTimerSheet(
            sleepTimerState = sleepTimerState,
            onSelectOption = viewModel::selectSleepTimer,
            onDismiss = { showSleepTimerSheet = false }
        )
    }

    if (showEqualizerSheet) {
        EqualizerSheet(
            currentPreset = equalizerPreset,
            onSelectPreset = viewModel::selectEqualizerPreset,
            onDismiss = { showEqualizerSheet = false }
        )
    }
}
