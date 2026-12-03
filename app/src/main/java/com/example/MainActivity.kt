package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.MusicTrack
import com.example.ui.player.PlayerChromeState
import com.example.ui.player.SamsungPlayerSheet
import com.example.ui.player.toPlayerChromeState
import com.example.ui.screens.AddToPlaylistDialog
import com.example.ui.screens.EqualizerScreen
import com.example.ui.screens.PlaybackSpeedDialog
import com.example.ui.screens.QaChecklistScreen
import com.example.ui.screens.SamsungMusicDashboard
import com.example.ui.screens.SetAsDialog
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SleepTimerDialog
import com.example.ui.screens.ThemeModeDialog
import com.example.ui.screens.TrackDetailsDialog
import com.example.ui.theme.AcdcMusicTheme
import com.example.ui.theme.isAppDarkTheme
import com.example.viewmodel.MusicViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class MainActivity : ComponentActivity() {

    private val viewModel: MusicViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val darkTheme = isAppDarkTheme(themeMode)
            SideEffect {
                val barStyle = if (darkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
            }
            AcdcMusicTheme(themeMode = themeMode) {
                AcdcMusicApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun AcdcMusicApp(viewModel: MusicViewModel) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val audioPermission = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[audioPermission] == true ||
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        hasAudioPermission = granted
        if (granted) {
            viewModel.rescanLibrary(silent = false)
        }
    }

    val requestPermissions = {
        val perms = buildList {
            add(audioPermission)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        permissionLauncher.launch(perms)
    }

    val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val hasDemoTracks by viewModel.hasDemoTracks.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedDashboardTab.collectAsStateWithLifecycle()
    val isSearchActive by viewModel.isSearchActive.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val sortOrder by viewModel.sortOrder.collectAsStateWithLifecycle()
    val isFullPlayerExpanded by viewModel.isFullPlayerExpanded.collectAsStateWithLifecycle()
    val isEqualizerOpen by viewModel.isEqualizerOpen.collectAsStateWithLifecycle()
    val isSettingsOpen by viewModel.isSettingsOpen.collectAsStateWithLifecycle()
    val isQaScreenOpen by viewModel.isQaScreenOpen.collectAsStateWithLifecycle()
    val equalizerActive by viewModel.isEqualizerActive.collectAsStateWithLifecycle()
    val sleepTimerActive by viewModel.isSleepTimerActive.collectAsStateWithLifecycle()
    val visibleTabs by viewModel.visibleDashboardTabs.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val activeLibraryDetail by viewModel.activeLibraryDetail.collectAsStateWithLifecycle()
    val selectedPlaylistId by viewModel.selectedPlaylistId.collectAsStateWithLifecycle()

    val favouriteUris by viewModel.favouriteUris.collectAsStateWithLifecycle()
    val recentlyPlayed by viewModel.recentlyPlayedTracks.collectAsStateWithLifecycle()
    val mostPlayed by viewModel.mostPlayedTracks.collectAsStateWithLifecycle()
    val recentlyAdded by viewModel.recentlyAddedTracks.collectAsStateWithLifecycle()
    val filteredTracks by viewModel.filteredSortedTracks.collectAsStateWithLifecycle()
    val favouriteTracks by viewModel.favouriteTracks.collectAsStateWithLifecycle()
    val albums by viewModel.albumGroups.collectAsStateWithLifecycle()
    val artists by viewModel.artistGroups.collectAsStateWithLifecycle()
    val genres by viewModel.genreGroups.collectAsStateWithLifecycle()
    val folders by viewModel.folderGroups.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()

    // Scope high-frequency positionMs ticks out of dashboard recompositions
    val currentTrackIdFlow = remember(viewModel) {
        viewModel.playbackState.map { it.currentTrack?.id }.distinctUntilChanged()
    }
    val isPlayingFlow = remember(viewModel) {
        viewModel.playbackState.map { it.isPlaying }.distinctUntilChanged()
    }
    val currentTrackId by currentTrackIdFlow.collectAsStateWithLifecycle(initialValue = null)
    val isPlaying by isPlayingFlow.collectAsStateWithLifecycle(initialValue = false)
    val hasActiveTrack = currentTrackId != null

    var trackForPlaylistDialog by remember { mutableStateOf<MusicTrack?>(null) }
    var trackForDetailsDialog by remember { mutableStateOf<MusicTrack?>(null) }
    var trackForSetAsDialog by remember { mutableStateOf<MusicTrack?>(null) }
    var pendingCoverTargetTrack by remember { mutableStateOf<MusicTrack?>(null) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showPlaybackSpeedDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }

    // Zero-permission Android Photo Picker for strictly offline local cover image replacement
    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { pickedUri ->
        val target = pendingCoverTargetTrack
        pendingCoverTargetTrack = null
        if (pickedUri != null && target != null) {
            viewModel.saveCustomCover(pickedUri, target, applyToAlbum = true)
        }
    }
    val launchCoverPicker: (MusicTrack) -> Unit = { track ->
        pendingCoverTargetTrack = track
        coverPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Root container ensures Mini/Full Player and tool overlays never tear down MediaController
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = if (hasActiveTrack) 80.dp else 0.dp)
                ) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        actionColor = MaterialTheme.colorScheme.primary
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
            ) {
                val bottomInset = innerPadding.calculateBottomPadding()
                val bottomPadding = remember(bottomInset, hasActiveTrack) {
                    PaddingValues(bottom = bottomInset + if (hasActiveTrack) 88.dp else 0.dp)
                }
                val isDashboardVisible = !isFullPlayerExpanded && !isSettingsOpen && !isEqualizerOpen && !isQaScreenOpen
                val onCreatePlaylistCallback = remember(viewModel) { { name: String -> viewModel.createPlaylist(name) } }
                val onRescanCallback = remember(viewModel) { { viewModel.rescanLibrary(silent = false) } }
                val onPlayTrackCallback = remember(viewModel) {
                    { track: MusicTrack, list: List<MusicTrack> ->
                        viewModel.playSingleTrackInLibrary(track, list)
                    }
                }
                SamsungMusicDashboard(
                    selectedTab = selectedTab,
                    isSearchActive = isSearchActive,
                    searchQuery = searchQuery,
                    sortOrder = sortOrder,
                    allTracks = allTracks,
                    filteredTracks = filteredTracks,
                    favouriteTracks = favouriteTracks,
                    recentlyAdded = recentlyAdded,
                    recentlyPlayed = recentlyPlayed,
                    mostPlayed = mostPlayed,
                    albums = albums,
                    artists = artists,
                    folders = folders,
                    genres = genres,
                    playlists = playlists,
                    favouriteUris = favouriteUris,
                    selectedPlaylistId = selectedPlaylistId,
                    activeDetail = activeLibraryDetail,
                    currentTrackId = currentTrackId,
                    isPlaying = isPlaying && isDashboardVisible,
                    sleepTimerActive = sleepTimerActive,
                    sleepTimerStateFlow = viewModel.sleepTimerState,
                    equalizerActive = equalizerActive,
                    themeMode = themeMode,
                    hasAudioPermission = hasAudioPermission,
                    isScanning = isScanning,
                    hasDemoTracks = hasDemoTracks,
                    visibleTabs = visibleTabs,
                    bottomContentPadding = bottomPadding,
                    onSelectTab = viewModel::selectDashboardTab,
                    onOpenSearch = viewModel::openSearch,
                    onCloseSearch = viewModel::closeSearch,
                    onSearchQueryChange = viewModel::updateSearchQuery,
                    onSortOrderChange = viewModel::updateSortOrder,
                    onOpenDetail = viewModel::openLibraryDetail,
                    onCloseDetail = viewModel::closeLibraryDetail,
                    onOpenPlaylist = viewModel::openPlaylistDetail,
                    onClosePlaylist = viewModel::closePlaylistDetail,
                    onCreatePlaylist = onCreatePlaylistCallback,
                    onRenamePlaylist = viewModel::renamePlaylist,
                    onDeletePlaylist = viewModel::deletePlaylist,
                    onAddTrackToPlaylist = viewModel::addTrackToPlaylist,
                    onRemoveTrackFromPlaylist = viewModel::removeTrackFromPlaylist,
                    onMoveTrackInPlaylist = viewModel::moveTrackInPlaylist,
                    onOpenSettings = viewModel::openSettings,
                    onOpenEqualizer = viewModel::openEqualizer,
                    onOpenSleepTimer = { showSleepTimerDialog = true },
                    onOpenThemePicker = { showThemeDialog = true },
                    onOpenQaScreen = viewModel::openQaScreen,
                    onRescan = onRescanCallback,
                    onToggleDemoTracks = {
                        if (hasDemoTracks) viewModel.clearOfflineDemoTracks()
                        else viewModel.installOfflineDemoTracks()
                    },
                    onRequestAudioPermission = requestPermissions,
                    onLoadDemoTracks = viewModel::installOfflineDemoTracks,
                    onPlayTrack = onPlayTrackCallback,
                    onPlayList = viewModel::playTrackList,
                    onToggleFavourite = viewModel::toggleFavourite,
                    onPlayNext = viewModel::addPlayNext,
                    onAddToPlaylistDialog = { trackForPlaylistDialog = it },
                    onChangeCoverImage = launchCoverPicker
                )
            }
        }

        // Unified Physics-Driven Samsung Music Mini + Full Player Sheet
        // Mounted above Scaffold so expanding, collapsing, or swiping tracks never interrupts Media3 playback.
        if (hasActiveTrack && !isQaScreenOpen) {
            PlayerSheetHost(
                viewModel = viewModel,
                isExpanded = isFullPlayerExpanded,
                favouriteUris = favouriteUris,
                equalizerActive = equalizerActive,
                sleepTimerActive = sleepTimerActive,
                onAddToPlaylist = { trackForPlaylistDialog = it },
                onOpenSleepTimer = { showSleepTimerDialog = true },
                onOpenPlaybackSpeed = { showPlaybackSpeedDialog = true },
                onOpenTrackDetails = { trackForDetailsDialog = it },
                onOpenSetAs = { trackForSetAsDialog = it },
                onChangeCoverImage = launchCoverPicker,
                onOpenSettings = viewModel::openSettings
            )
        }

        // Phase 1 QA & Stability overlay (accessible via More menu or Drawer)
        AnimatedVisibility(
            visible = isQaScreenOpen,
            enter = slideInVertically(tween(220)) { it / 5 } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(180)) { it / 5 } + fadeOut(tween(150))
        ) {
            BackHandler(onBack = viewModel::closeQaScreen)
            val qaChecklist by viewModel.qaChecklist.collectAsStateWithLifecycle()
            val diagnostics by viewModel.serviceDiagnostics.collectAsStateWithLifecycle()
            val qaPlaybackState by viewModel.playbackState.collectAsStateWithLifecycle()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = viewModel::closeQaScreen,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Text(
                        text = "Playback QA & Stability",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                QaChecklistScreen(
                    items = qaChecklist,
                    playbackState = qaPlaybackState,
                    diagnostics = diagnostics,
                    bottomContentPadding = PaddingValues(bottom = 16.dp),
                    onOpenDrawer = viewModel::closeQaScreen,
                    onCycleStatus = viewModel::cycleQaStatus,
                    onSetStatus = viewModel::setQaStatus,
                    onSaveNotes = viewModel::saveQaNotes,
                    onResetChecklist = viewModel::resetQaChecklist,
                    onRunRapidSkipTest = viewModel::runRapidSkipStressTest
                )
            }
        }

        // Samsung Music-style Settings overlay — opens cleanly from Dashboard or Full Player without interrupting playback
        AnimatedVisibility(
            visible = isSettingsOpen,
            enter = slideInVertically(tween(220)) { it / 4 } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(180)) { it / 4 } + fadeOut(tween(150))
        ) {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            SettingsScreen(
                settings = settings,
                sleepTimerStateFlow = viewModel.sleepTimerState,
                equalizerActive = equalizerActive,
                themeMode = themeMode,
                onBack = viewModel::closeSettings,
                onCrossfadeEnabledChange = viewModel::setCrossfadeEnabled,
                onCrossfadeDurationChange = viewModel::setCrossfadeDurationSec,
                onSkipSilenceChange = viewModel::setSkipSilenceEnabled,
                onPlaybackSpeedChange = { speed -> viewModel.setPlaybackSpeed(speed, silent = true) },
                onLockScreenControlsChange = viewModel::setLockScreenControlsEnabled,
                onTtPodLockScreenChange = viewModel::setTtPodLockScreenEnabled,
                onPreviewLockScreenPlayer = { LockScreenPlayerActivity.launchPreview(context) },
                onDontAllowDuplicatesChange = viewModel::setDontAllowDuplicateSongs,
                onTabVisibilityChange = viewModel::setTabVisible,
                onOpenSleepTimer = { showSleepTimerDialog = true },
                onOpenEqualizer = viewModel::openEqualizer,
                onOpenThemePicker = { showThemeDialog = true }
            )
        }

        // Native AudioEffect Equalizer overlay — opens cleanly without interrupting playback
        AnimatedVisibility(
            visible = isEqualizerOpen,
            enter = slideInVertically(tween(220)) { it / 4 } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(180)) { it / 4 } + fadeOut(tween(150))
        ) {
            val equalizerState by viewModel.equalizerState.collectAsStateWithLifecycle()
            EqualizerScreen(
                state = equalizerState,
                onBack = viewModel::closeEqualizer,
                onToggleEnabled = viewModel::setEqualizerEnabled,
                onSelectPreset = viewModel::selectEqualizerPreset,
                onBandLevelChange = viewModel::setEqualizerBandLevel,
                onBassBoostChange = viewModel::setBassBoostStrength,
                onResetFlat = viewModel::resetEqualizer
            )
        }

        trackForPlaylistDialog?.let { selectedTrack ->
            AddToPlaylistDialog(
                track = selectedTrack,
                playlists = playlists,
                onDismiss = { trackForPlaylistDialog = null },
                onSelectPlaylist = { playlist ->
                    viewModel.addTrackToPlaylist(playlist.id, playlist.name, selectedTrack)
                },
                onCreatePlaylistWithTrack = { newName ->
                    viewModel.createPlaylist(newName, initialTrack = selectedTrack)
                }
            )
        }

        if (showSleepTimerDialog) {
            val dialogSleepTimerState by viewModel.sleepTimerState.collectAsStateWithLifecycle()
            SleepTimerDialog(
                state = dialogSleepTimerState,
                onDismiss = { showSleepTimerDialog = false },
                onSelectMinutes = viewModel::setSleepTimerMinutes,
                onSelectEndOfTrack = viewModel::setSleepTimerEndOfTrack,
                onTurnOff = { viewModel.cancelSleepTimer() }
            )
        }

        if (showPlaybackSpeedDialog) {
            val speedFlow = remember(viewModel) {
                viewModel.playbackState.map { it.playbackSpeed }.distinctUntilChanged()
            }
            val currentSpeed by speedFlow.collectAsStateWithLifecycle(
                initialValue = viewModel.playbackState.value.playbackSpeed
            )
            PlaybackSpeedDialog(
                currentSpeed = currentSpeed,
                onDismiss = { showPlaybackSpeedDialog = false },
                onSelectSpeed = { speed -> viewModel.setPlaybackSpeed(speed) }
            )
        }

        trackForDetailsDialog?.let { track ->
            val customCoverOverrides by viewModel.customCoverOverrides.collectAsStateWithLifecycle()
            val liveTrack = remember(allTracks, track) {
                allTracks.firstOrNull { it.id == track.id } ?: track
            }
            val hasCustomCover = remember(liveTrack, customCoverOverrides) {
                viewModel.hasCustomCover(liveTrack)
            }
            TrackDetailsDialog(
                track = liveTrack,
                hasCustomCover = hasCustomCover,
                onChangeCoverImage = { launchCoverPicker(liveTrack) },
                onResetCoverImage = { viewModel.resetCustomCover(liveTrack, clearAlbum = true) },
                onDismiss = { trackForDetailsDialog = null }
            )
        }

        trackForSetAsDialog?.let { track ->
            SetAsDialog(
                track = track,
                onApplySetAs = { type, callback ->
                    viewModel.setTrackAsSystemSound(track, type, callback)
                },
                onDismiss = { trackForSetAsDialog = null }
            )
        }

        if (showThemeDialog) {
            ThemeModeDialog(
                currentMode = themeMode,
                onDismiss = { showThemeDialog = false },
                onSelectMode = viewModel::setThemeMode
            )
        }
    }
}

@Composable
private fun PlayerSheetHost(
    viewModel: MusicViewModel,
    isExpanded: Boolean,
    favouriteUris: Set<String>,
    equalizerActive: Boolean,
    sleepTimerActive: Boolean,
    onAddToPlaylist: (MusicTrack) -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenPlaybackSpeed: () -> Unit,
    onOpenTrackDetails: (MusicTrack) -> Unit,
    onOpenSetAs: (MusicTrack) -> Unit,
    onChangeCoverImage: (MusicTrack) -> Unit,
    onOpenSettings: () -> Unit
) {
    val chromeStateFlow = remember(viewModel) {
        viewModel.playbackState.map { it.toPlayerChromeState() }.distinctUntilChanged()
    }
    val initialChromeState = remember(viewModel) {
        viewModel.playbackState.value.toPlayerChromeState()
    }
    val chromeState by chromeStateFlow.collectAsStateWithLifecycle(initialValue = initialChromeState)
    val isFavourite = remember(chromeState.currentTrack?.id, favouriteUris) {
        chromeState.currentTrack?.contentUri?.toString() in favouriteUris
    }
    val onPrevious = remember(viewModel) { { viewModel.musicController.skipPrevious() } }
    val onPlayPause = remember(viewModel) { { viewModel.musicController.togglePlayPause() } }
    val onNext = remember(viewModel) { { viewModel.musicController.skipNext() } }
    val onSeekTo = remember(viewModel) { { pos: Long -> viewModel.musicController.seekTo(pos) } }
    val onToggleShuffle = remember(viewModel) { { viewModel.musicController.toggleShuffle() } }
    val onCycleRepeat = remember(viewModel) { { viewModel.musicController.cycleRepeatMode() } }
    val onSelectQueueIndex = remember(viewModel) { { idx: Int -> viewModel.musicController.skipToQueueIndex(idx) } }
    SamsungPlayerSheet(
        isExpanded = isExpanded,
        chromeState = chromeState,
        playbackStateFlow = viewModel.playbackState,
        isFavourite = isFavourite,
        onExpandedChange = viewModel::setFullPlayerExpanded,
        onPrevious = onPrevious,
        onPlayPause = onPlayPause,
        onNext = onNext,
        onSeekTo = onSeekTo,
        onToggleShuffle = onToggleShuffle,
        onCycleRepeat = onCycleRepeat,
        onToggleFavourite = viewModel::toggleFavourite,
        onAddToPlaylist = onAddToPlaylist,
        onSelectQueueIndex = onSelectQueueIndex,
        equalizerActive = equalizerActive,
        sleepTimerActive = sleepTimerActive,
        sleepTimerStateFlow = viewModel.sleepTimerState,
        onOpenEqualizer = viewModel::openEqualizer,
        onOpenSleepTimer = onOpenSleepTimer,
        onOpenPlaybackSpeed = onOpenPlaybackSpeed,
        onOpenTrackDetails = onOpenTrackDetails,
        onOpenSetAs = onOpenSetAs,
        onChangeCoverImage = onChangeCoverImage,
        onOpenSettings = onOpenSettings
    )
}
