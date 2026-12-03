package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueuePlayNext
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.AlbumArtwork
import com.example.R
import com.example.data.AlbumGroup
import com.example.data.ArtistGroup
import com.example.data.FolderGroup
import com.example.data.GenreGroup
import com.example.data.LibrarySortOrder
import com.example.data.MusicTrack
import com.example.data.PlaylistUiModel
import com.example.data.formatDuration
import com.example.data.formatTrackCount
import com.example.ui.theme.AppThemeMode
import com.example.viewmodel.LibraryDetailFilter
import com.example.viewmodel.SamsungMusicTab
import com.example.viewmodel.SleepTimerState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private val MainSheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private val GridCardShape = RoundedCornerShape(20.dp)
private val TabTextShape = RoundedCornerShape(8.dp)
private val GroupArtShape = RoundedCornerShape(12.dp)
private val DialogCornerShape = RoundedCornerShape(24.dp)
private val FavoriteCardScrimBrush = Brush.verticalGradient(
    0f to Color.Black.copy(alpha = 0.22f),
    0.5f to Color.Black.copy(alpha = 0.36f),
    1f to Color.Black.copy(alpha = 0.28f)
)

/**
 * Soundbox — authentic Samsung Music One UI dashboard:
 * - Clean top bar ("Soundbox" on left, Search + MoreVert on right, zero clutter)
 * - Horizontal scrollable text-only tab bar (selected 22.sp bold, unselected 16.sp muted gray)
 * - Smooth HorizontalPager swipe navigation synced with tabs
 * - Main bottom-anchored rounded sheet (28.dp top corners) containing each tab's content
 */
@Composable
fun SamsungMusicDashboard(
    selectedTab: SamsungMusicTab,
    isSearchActive: Boolean,
    searchQuery: String,
    sortOrder: LibrarySortOrder,
    allTracks: List<MusicTrack>,
    filteredTracks: List<MusicTrack>,
    favouriteTracks: List<MusicTrack>,
    recentlyAdded: List<MusicTrack>,
    recentlyPlayed: List<MusicTrack>,
    mostPlayed: List<MusicTrack>,
    albums: List<AlbumGroup>,
    artists: List<ArtistGroup>,
    folders: List<FolderGroup>,
    genres: List<GenreGroup>,
    playlists: List<PlaylistUiModel>,
    favouriteUris: Set<String>,
    selectedPlaylistId: Long?,
    activeDetail: LibraryDetailFilter?,
    currentTrackId: String?,
    isPlaying: Boolean,
    sleepTimerActive: Boolean,
    sleepTimerStateFlow: StateFlow<SleepTimerState>,
    equalizerActive: Boolean,
    themeMode: AppThemeMode,
    hasAudioPermission: Boolean,
    isScanning: Boolean,
    hasDemoTracks: Boolean,
    visibleTabs: List<SamsungMusicTab> = SamsungMusicTab.entries,
    bottomContentPadding: PaddingValues,
    onSelectTab: (SamsungMusicTab) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSortOrderChange: (LibrarySortOrder) -> Unit,
    onOpenDetail: (String, String, List<MusicTrack>) -> Unit,
    onCloseDetail: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onClosePlaylist: () -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onAddTrackToPlaylist: (Long, String, MusicTrack) -> Unit,
    onRemoveTrackFromPlaylist: (Long, MusicTrack) -> Unit,
    onMoveTrackInPlaylist: (Long, Int, Int) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenThemePicker: () -> Unit,
    onOpenQaScreen: () -> Unit,
    onRescan: () -> Unit,
    onToggleDemoTracks: () -> Unit,
    onRequestAudioPermission: () -> Unit,
    onLoadDemoTracks: () -> Unit,
    onPlayTrack: (MusicTrack, List<MusicTrack>) -> Unit,
    onPlayList: (List<MusicTrack>, Int, Boolean) -> Unit,
    onToggleFavourite: (MusicTrack) -> Unit,
    onPlayNext: (MusicTrack) -> Unit,
    onAddToPlaylistDialog: (MusicTrack) -> Unit,
    onChangeCoverImage: (MusicTrack) -> Unit = {}
) {
    // Playlist Detail View (reuses full Room playlist manager)
    if (selectedPlaylistId != null) {
        PlaylistsScreen(
            playlists = playlists,
            allTracks = allTracks,
            selectedPlaylistId = selectedPlaylistId,
            currentTrackId = currentTrackId,
            isPlaying = isPlaying,
            bottomContentPadding = bottomContentPadding,
            onOpenDrawer = onClosePlaylist,
            onOpenPlaylist = onOpenPlaylist,
            onClosePlaylist = onClosePlaylist,
            onCreatePlaylist = onCreatePlaylist,
            onRenamePlaylist = onRenamePlaylist,
            onDeletePlaylist = onDeletePlaylist,
            onAddTrackToPlaylist = onAddTrackToPlaylist,
            onRemoveTrackFromPlaylist = onRemoveTrackFromPlaylist,
            onMoveTrackInPlaylist = onMoveTrackInPlaylist,
            onPlayPlaylist = onPlayList
        )
        return
    }

    // Album / Artist / Folder / Genre / Smart Playlist Detail View
    if (activeDetail != null) {
        BackHandler(onBack = onCloseDetail)
        SamsungDetailView(
            detail = activeDetail,
            favouriteUris = favouriteUris,
            currentTrackId = currentTrackId,
            isPlaying = isPlaying,
            bottomContentPadding = bottomContentPadding,
            onBack = onCloseDetail,
            onPlayTrack = onPlayTrack,
            onPlayAll = { onPlayList(activeDetail.tracks, 0, false) },
            onShuffle = { onPlayList(activeDetail.tracks, 0, true) },
            onToggleFavourite = onToggleFavourite,
            onPlayNext = onPlayNext,
            onAddToPlaylist = onAddToPlaylistDialog,
            onChangeCoverImage = onChangeCoverImage
        )
        return
    }

    val scope = rememberCoroutineScope()
    val tabs = remember(visibleTabs) {
        visibleTabs.ifEmpty { listOf(SamsungMusicTab.TRACKS) }
    }
    var overflowMenuOpen by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var playlistToRename by remember { mutableStateOf<PlaylistUiModel?>(null) }
    var playlistToDelete by remember { mutableStateOf<PlaylistUiModel?>(null) }

    if (isSearchActive) {
        BackHandler(onBack = onCloseSearch)
    }

    key(tabs) {
        val pagerState = rememberPagerState(
            initialPage = tabs.indexOf(selectedTab).coerceIn(0, tabs.lastIndex),
            pageCount = { tabs.size }
        )
        val tabRowState = rememberLazyListState()

        val latestSelectedTab by rememberUpdatedState(selectedTab)
        val latestOnSelectTab by rememberUpdatedState(onSelectTab)

        // Sync ViewModel tab selection -> pager
        LaunchedEffect(selectedTab, tabs) {
            val targetIndex = tabs.indexOf(selectedTab).coerceIn(0, tabs.lastIndex)
            if (pagerState.currentPage != targetIndex) {
                pagerState.animateScrollToPage(targetIndex)
            }
            tabRowState.animateScrollToItem((targetIndex - 1).coerceAtLeast(0))
        }

        // Sync user horizontal pager swipe -> ViewModel tab selection & tab bar scroll
        LaunchedEffect(pagerState, tabs) {
            snapshotFlow { pagerState.currentPage }
                .distinctUntilChanged()
                .collect { page ->
                    val tab = tabs.getOrNull(page) ?: return@collect
                    if (tab != latestSelectedTab) {
                        latestOnSelectTab(tab)
                    }
                    tabRowState.animateScrollToItem((page - 1).coerceAtLeast(0))
                }
        }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("samsung_music_dashboard")
    ) {
        // 1. Clean Top Header ("Soundbox" on left, Search + MoreVert on right)
        if (isSearchActive) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 12.dp, top = 8.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onCloseSearch,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("search_close_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                SearchFieldBar(
                    query = searchQuery,
                    onQueryChange = onSearchQueryChange,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.brand_title),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    letterSpacing = (-0.3).sp
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (sleepTimerActive) {
                        HeaderSleepTimerChip(
                            sleepTimerStateFlow = sleepTimerStateFlow,
                            onOpenSleepTimer = onOpenSleepTimer
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }

                    IconButton(
                        onClick = onOpenSearch,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("header_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = stringResource(R.string.cd_search),
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(25.dp)
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { overflowMenuOpen = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("header_more_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.cd_more_options),
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        if (overflowMenuOpen) {
                            DropdownMenu(
                                expanded = true,
                                onDismissRequest = { overflowMenuOpen = false },
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.settings_title)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Settings,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    onClick = {
                                        overflowMenuOpen = false
                                        onOpenSettings()
                                    },
                                    modifier = Modifier.testTag("header_menu_settings")
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.create_playlist)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = {
                                        overflowMenuOpen = false
                                        showCreatePlaylistDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (equalizerActive) "Sound quality and effects (On)"
                                            else stringResource(R.string.sound_quality_effects)
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Equalizer,
                                            contentDescription = null,
                                            tint = if (equalizerActive) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = {
                                        overflowMenuOpen = false
                                        onOpenEqualizer()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.sleep_timer)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Bedtime,
                                            contentDescription = null,
                                            tint = if (sleepTimerActive) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = {
                                        overflowMenuOpen = false
                                        onOpenSleepTimer()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Theme (${themeMode.label})") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.DarkMode,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    onClick = {
                                        overflowMenuOpen = false
                                        onOpenThemePicker()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.rescan_library)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = {
                                        overflowMenuOpen = false
                                        onRescan()
                                    }
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(if (hasDemoTracks) "Remove demo tracks" else "Load offline demo tracks")
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.GraphicEq,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = {
                                        overflowMenuOpen = false
                                        onToggleDemoTracks()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Playback QA & Stability") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.VerifiedUser,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = {
                                        overflowMenuOpen = false
                                        onOpenQaScreen()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // 2. Clean Horizontal Scrollable Text-Only Tab Bar (selected 22.sp bold, unselected 16.sp muted gray)
            val activeTabIndex by remember(pagerState) { derivedStateOf { pagerState.currentPage } }
            LazyRow(
                state = tabRowState,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 14.dp),
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                itemsIndexed(tabs, key = { _, it -> it.name }, contentType = { _, _ -> "text_tab" }) { index, tab ->
                    val isSelected = activeTabIndex == index
                    Text(
                        text = tab.label,
                        fontSize = if (isSelected) 22.sp else 16.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onBackground
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier
                            .clip(TabTextShape)
                            .clickable {
                                onSelectTab(tab)
                                scope.launch { pagerState.animateScrollToPage(index) }
                            }
                            .padding(vertical = 4.dp, horizontal = 2.dp)
                            .testTag("samsung_tab_${tab.name.lowercase()}")
                    )
                }
            }
        }

        // 3. Main Rounded Sheet Surface Container (28.dp top corners)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(MainSheetShape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
        ) {
            if (isSearchActive) {
                SearchResultsSheetBody(
                    searchQuery = searchQuery,
                    filteredTracks = filteredTracks,
                    currentTrackId = currentTrackId,
                    isPlaying = isPlaying,
                    favouriteUris = favouriteUris,
                    bottomContentPadding = bottomContentPadding,
                    onPlayTrack = onPlayTrack,
                    onToggleFavourite = onToggleFavourite,
                    onPlayNext = onPlayNext,
                    onAddToPlaylist = onAddToPlaylistDialog
                )
            } else {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1
                ) { page ->
                    when (tabs[page]) {
                        SamsungMusicTab.FAVOURITES -> FavoritesTabPage(
                            favouriteTracks = favouriteTracks,
                            albums = albums,
                            playlists = playlists,
                            hasAudioPermission = hasAudioPermission,
                            isScanning = isScanning,
                            allTracksEmpty = allTracks.isEmpty(),
                            bottomContentPadding = bottomContentPadding,
                            onRequestPermission = onRequestAudioPermission,
                            onLoadDemoTracks = onLoadDemoTracks,
                            onRescan = onRescan,
                            onOpenDetail = onOpenDetail,
                            onOpenPlaylist = onOpenPlaylist
                        )

                        SamsungMusicTab.PLAYLISTS -> PlaylistsTabPage(
                            recentlyPlayed = recentlyPlayed,
                            mostPlayed = mostPlayed,
                            recentlyAdded = recentlyAdded,
                            playlists = playlists,
                            bottomContentPadding = bottomContentPadding,
                            onOpenDetail = onOpenDetail,
                            onOpenPlaylist = onOpenPlaylist,
                            onCreatePlaylistClick = { showCreatePlaylistDialog = true },
                            onPlayPlaylist = onPlayList,
                            onRenamePlaylist = { playlistToRename = it },
                            onDeletePlaylist = { playlistToDelete = it }
                        )

                        SamsungMusicTab.TRACKS -> TracksTabPage(
                            tracks = filteredTracks,
                            sortOrder = sortOrder,
                            currentTrackId = currentTrackId,
                            isPlaying = isPlaying,
                            favouriteUris = favouriteUris,
                            hasAudioPermission = hasAudioPermission,
                            isScanning = isScanning,
                            bottomContentPadding = bottomContentPadding,
                            onSortOrderChange = onSortOrderChange,
                            onRequestPermission = onRequestAudioPermission,
                            onLoadDemoTracks = onLoadDemoTracks,
                            onRescan = onRescan,
                            onPlayTrack = onPlayTrack,
                            onPlayList = onPlayList,
                            onToggleFavourite = onToggleFavourite,
                            onPlayNext = onPlayNext,
                            onAddToPlaylist = onAddToPlaylistDialog
                        )

                        SamsungMusicTab.ALBUMS -> AlbumsTabPage(
                            albums = albums,
                            sortOrder = sortOrder,
                            bottomContentPadding = bottomContentPadding,
                            onSortOrderChange = onSortOrderChange,
                            onOpenDetail = onOpenDetail
                        )

                        SamsungMusicTab.ARTISTS -> ArtistsTabPage(
                            artists = artists,
                            bottomContentPadding = bottomContentPadding,
                            onOpenDetail = onOpenDetail
                        )

                        SamsungMusicTab.GENRES -> GenresTabPage(
                            genres = genres,
                            bottomContentPadding = bottomContentPadding,
                            onOpenDetail = onOpenDetail
                        )

                        SamsungMusicTab.FOLDERS -> FoldersTabPage(
                            folders = folders,
                            bottomContentPadding = bottomContentPadding,
                            onOpenDetail = onOpenDetail
                        )
                    }
                }
            }
        }
    }
    }

    if (showCreatePlaylistDialog) {
        SimplePlaylistNameDialog(
            title = stringResource(R.string.create_playlist),
            initialValue = "",
            confirmLabel = "Create",
            onDismiss = { showCreatePlaylistDialog = false },
            onConfirm = { name ->
                onCreatePlaylist(name)
                showCreatePlaylistDialog = false
            }
        )
    }

    playlistToRename?.let { target ->
        SimplePlaylistNameDialog(
            title = stringResource(R.string.rename_playlist),
            initialValue = target.name,
            confirmLabel = "Save",
            onDismiss = { playlistToRename = null },
            onConfirm = { newName ->
                onRenamePlaylist(target.id, newName)
                playlistToRename = null
            }
        )
    }

    playlistToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { playlistToDelete = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            shape = DialogCornerShape,
            title = { Text("Delete \"${target.name}\"?") },
            text = {
                Text(
                    text = "Only the playlist entry is removed. Your local audio files remain untouched.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeletePlaylist(target.id)
                        playlistToDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_playlist")
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { playlistToDelete = null }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurface)
                }
            }
        )
    }
}

@Composable
private fun HeaderSleepTimerChip(
    sleepTimerStateFlow: StateFlow<SleepTimerState>,
    onOpenSleepTimer: () -> Unit
) {
    val sleepTimerState by sleepTimerStateFlow.collectAsStateWithLifecycle()
    if (sleepTimerState.isActive) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .clickable(onClick = onOpenSleepTimer)
                .padding(horizontal = 10.dp, vertical = 4.dp)
                .testTag("header_sleep_timer_chip")
        ) {
            Text(
                text = sleepTimerState.remainingMs?.let { formatDuration(it) } ?: "End",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun SheetHeaderBar(
    sortOrder: LibrarySortOrder? = null,
    onSortOrderChange: ((LibrarySortOrder) -> Unit)? = null,
    trailingContent: @Composable () -> Unit = {}
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Box {
            IconButton(
                onClick = { if (onSortOrderChange != null) sortMenuExpanded = true },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("sheet_sort_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Sort,
                    contentDescription = stringResource(R.string.cd_sort),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
            if (sortMenuExpanded && sortOrder != null && onSortOrderChange != null) {
                DropdownMenu(
                    expanded = true,
                    onDismissRequest = { sortMenuExpanded = false },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    LibrarySortOrder.entries.forEach { order ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = order.label,
                                    color = if (order == sortOrder) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            },
                            onClick = {
                                sortMenuExpanded = false
                                onSortOrderChange(order)
                            }
                        )
                    }
                }
            }
        }
        trailingContent()
    }
}

@Composable
private fun FavoritesTabPage(
    favouriteTracks: List<MusicTrack>,
    albums: List<AlbumGroup>,
    playlists: List<PlaylistUiModel>,
    hasAudioPermission: Boolean,
    isScanning: Boolean,
    allTracksEmpty: Boolean,
    bottomContentPadding: PaddingValues,
    onRequestPermission: () -> Unit,
    onLoadDemoTracks: () -> Unit,
    onRescan: () -> Unit,
    onOpenDetail: (String, String, List<MusicTrack>) -> Unit,
    onOpenPlaylist: (Long) -> Unit
) {
    val gridState = rememberLazyGridState()
    val isScrolled by remember(gridState) {
        derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0 }
    }
    val favAlbumCount = remember(favouriteTracks) {
        favouriteTracks.mapTo(HashSet()) { it.album }.size
    }
    val favFooterText = remember(favAlbumCount, favouriteTracks.size) {
        "$favAlbumCount album${if (favAlbumCount == 1) "" else "s"} | ${formatTrackCount(favouriteTracks.size)}"
    }
    val favDetailSubtitle = remember(favouriteTracks.size) { formatTrackCount(favouriteTracks.size) }
    val topFavAlbums = remember(favouriteTracks, albums) {
        val base = if (favouriteTracks.isEmpty()) albums.take(3)
        else {
            val favAlbumNames = favouriteTracks.mapTo(HashSet()) { it.album }
            val matched = albums.filter { it.albumName in favAlbumNames }
            if (matched.isNotEmpty()) matched else albums.take(3)
        }
        base.take(4)
    }
    val topFavPlaylists = remember(playlists) { playlists.take(4) }

    Column(modifier = Modifier.fillMaxSize()) {
        if (isScrolled) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), thickness = 0.5.dp)
        }
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 18.dp,
                end = 18.dp,
                top = 18.dp,
                bottom = bottomContentPadding.calculateBottomPadding() + 24.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            if (!hasAudioPermission || allTracksEmpty) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "fav_empty_perm", contentType = "empty_prompt") {
                    EmptyLibraryPromptCard(
                        hasAudioPermission = hasAudioPermission,
                        isScanning = isScanning,
                        onRequestPermission = onRequestPermission,
                        onLoadDemoTracks = onLoadDemoTracks,
                        onRescan = onRescan
                    )
                }
            }

            // Primary Favorites Card (matches reference screenshot 5)
            item(key = "fav_primary_card", contentType = "favorite_card") {
                val firstFav = favouriteTracks.firstOrNull()
                SamsungFavoriteOverlayCard(
                    overlaySubtitle = null,
                    overlayTitle = "Favorites",
                    footerText = favFooterText,
                    artworkUri = firstFav?.artworkUri,
                    albumId = firstFav?.albumId ?: -1L,
                    onClick = {
                        onOpenDetail("Favorites", favDetailSubtitle, favouriteTracks)
                    }
                )
            }

            // Album Highlight Cards
            items(
                topFavAlbums,
                key = { "fav_album_${it.albumName}" },
                contentType = { "favorite_card" }
            ) { album ->
                SamsungFavoriteOverlayCard(
                    overlaySubtitle = "Album",
                    overlayTitle = album.albumName,
                    footerText = "1 album | ${album.trackCountLabel}",
                    artworkUri = album.artworkUri,
                    albumId = album.firstAlbumId,
                    onClick = {
                        onOpenDetail(album.albumName, album.artistName, album.tracks)
                    }
                )
            }

            // User Playlist Cards inside Favorites Grid
            items(
                topFavPlaylists,
                key = { "fav_playlist_${it.id}" },
                contentType = { "favorite_card" }
            ) { playlist ->
                SamsungFavoriteOverlayCard(
                    overlaySubtitle = "Playlist",
                    overlayTitle = playlist.name,
                    footerText = playlist.trackCountLabel,
                    artworkUri = playlist.firstArtworkUri,
                    albumId = playlist.firstAlbumId,
                    onClick = { onOpenPlaylist(playlist.id) }
                )
            }
        }
    }
}

@Composable
private fun SamsungFavoriteOverlayCard(
    overlaySubtitle: String?,
    overlayTitle: String,
    footerText: String,
    artworkUri: android.net.Uri?,
    albumId: Long,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(GridCardShape),
            contentAlignment = Alignment.Center
        ) {
            AlbumArtwork(
                artworkUri = artworkUri,
                cornerRadius = 20.dp,
                thumbnailSizePx = 320,
                crossfadeEnabled = false,
                albumId = albumId,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(FavoriteCardScrimBrush)
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 12.dp)
            ) {
                if (overlaySubtitle != null) {
                    Text(
                        text = overlaySubtitle,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal,
                        color = Color.White.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }
                Text(
                    text = overlayTitle,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = footerText,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun PlaylistsTabPage(
    recentlyPlayed: List<MusicTrack>,
    mostPlayed: List<MusicTrack>,
    recentlyAdded: List<MusicTrack>,
    playlists: List<PlaylistUiModel>,
    bottomContentPadding: PaddingValues,
    onOpenDetail: (String, String, List<MusicTrack>) -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onCreatePlaylistClick: () -> Unit,
    onPlayPlaylist: (List<MusicTrack>, Int, Boolean) -> Unit,
    onRenamePlaylist: (PlaylistUiModel) -> Unit,
    onDeletePlaylist: (PlaylistUiModel) -> Unit
) {
    val listState = rememberLazyListState()
    val isScrolled by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        if (isScrolled) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), thickness = 0.5.dp)
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                bottom = bottomContentPadding.calculateBottomPadding() + 24.dp
            )
        ) {
            item(key = "playlists_sheet_header", contentType = "header") {
                SheetHeaderBar(
                    trailingContent = {
                        IconButton(
                            onClick = onCreatePlaylistClick,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("create_playlist_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = stringResource(R.string.create_playlist),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                )
            }

            // Top horizontal row of large square Smart Playlist cards (matches reference screenshot 1)
            item(key = "smart_playlists_row", contentType = "smart_playlists") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item(key = "smart_recent_played", contentType = "smart_card") {
                        SmartPlaylistSquareCard(
                            title = "Recently played",
                            count = recentlyPlayed.size,
                            artworkUri = recentlyPlayed.firstOrNull()?.artworkUri,
                            albumId = recentlyPlayed.firstOrNull()?.albumId ?: -1L,
                            fallbackIcon = Icons.Filled.History,
                            onClick = {
                                onOpenDetail("Recently played", formatTrackCount(recentlyPlayed.size), recentlyPlayed)
                            }
                        )
                    }
                    item(key = "smart_most_played", contentType = "smart_card") {
                        SmartPlaylistSquareCard(
                            title = "Most played",
                            count = mostPlayed.size,
                            artworkUri = mostPlayed.firstOrNull()?.artworkUri,
                            albumId = mostPlayed.firstOrNull()?.albumId ?: -1L,
                            fallbackIcon = Icons.Filled.TrendingUp,
                            onClick = {
                                onOpenDetail("Most played", formatTrackCount(mostPlayed.size), mostPlayed)
                            }
                        )
                    }
                    item(key = "smart_recent_added", contentType = "smart_card") {
                        SmartPlaylistSquareCard(
                            title = "Recently added",
                            count = recentlyAdded.size,
                            artworkUri = recentlyAdded.firstOrNull()?.artworkUri,
                            albumId = recentlyAdded.firstOrNull()?.albumId ?: -1L,
                            fallbackIcon = Icons.Filled.Schedule,
                            onClick = {
                                onOpenDetail("Recently added", formatTrackCount(recentlyAdded.size), recentlyAdded)
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Clean vertical list of user playlists (52dp cover on left, name middle, "X tracks" on right)
            if (playlists.isEmpty()) {
                item(key = "empty_user_playlists", contentType = "empty") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onCreatePlaylistClick)
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(GroupArtShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center
                        ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(
                            text = "Create playlist",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Add, reorder, and play custom playlists",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            itemsIndexed(
                playlists,
                key = { _, it -> "user_pl_${it.id}" },
                contentType = { _, _ -> "user_playlist_row" }
            ) { index, playlist ->
                UserPlaylistRow(
                    playlist = playlist,
                    showDivider = index < playlists.lastIndex,
                    onOpen = { onOpenPlaylist(playlist.id) },
                    onPlay = {
                        if (playlist.tracks.isNotEmpty()) {
                            onPlayPlaylist(playlist.tracks, 0, false)
                        }
                    },
                    onRename = { onRenamePlaylist(playlist) },
                    onDelete = { onDeletePlaylist(playlist) }
                )
            }
        }
        }
    }
}

@Composable
private fun SmartPlaylistSquareCard(
    title: String,
    count: Int,
    artworkUri: android.net.Uri?,
    albumId: Long,
    fallbackIcon: ImageVector,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(154.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (artworkUri != null) {
            AlbumArtwork(
                artworkUri = artworkUri,
                cornerRadius = 20.dp,
                thumbnailSizePx = 300,
                crossfadeEnabled = false,
                albumId = albumId,
                modifier = Modifier.size(154.dp)
            )
        } else {
            val primaryColor = MaterialTheme.colorScheme.primary
            val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHigh
            val fallbackBrush = remember(primaryColor, surfaceHigh) {
                Brush.linearGradient(listOf(primaryColor.copy(alpha = 0.25f), surfaceHigh))
            }
            Box(
                modifier = Modifier
                    .size(154.dp)
                    .clip(GridCardShape)
                    .background(fallbackBrush),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = fallbackIcon,
                    contentDescription = null,
                    tint = primaryColor,
                    modifier = Modifier.size(44.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = "$count track${if (count == 1) "" else "s"}",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun UserPlaylistRow(
    playlist: PlaylistUiModel,
    showDivider: Boolean,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(start = 18.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AlbumArtwork(
                artworkUri = playlist.firstArtworkUri,
                cornerRadius = 12.dp,
                thumbnailSizePx = 144,
                crossfadeEnabled = false,
                albumId = playlist.firstAlbumId,
                modifier = Modifier.size(54.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = playlist.name,
                fontSize = 17.sp,
                fontWeight = FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = playlist.trackCountLabel,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.cd_more_options),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (menuExpanded) {
                    DropdownMenu(
                        expanded = true,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        DropdownMenuItem(
                            text = { Text("Play") },
                            leadingIcon = { Icon(Icons.Filled.PlayArrow, contentDescription = null) },
                            enabled = playlist.tracks.isNotEmpty(),
                            onClick = {
                                menuExpanded = false
                                onPlay()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.rename_playlist)) },
                            leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onRename()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.delete_playlist)) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outline,
                thickness = 0.5.dp,
                modifier = Modifier.padding(start = 88.dp, end = 18.dp)
            )
        }
    }
}

@Composable
private fun TracksTabPage(
    tracks: List<MusicTrack>,
    sortOrder: LibrarySortOrder,
    currentTrackId: String?,
    isPlaying: Boolean,
    favouriteUris: Set<String>,
    hasAudioPermission: Boolean,
    isScanning: Boolean,
    bottomContentPadding: PaddingValues,
    onSortOrderChange: (LibrarySortOrder) -> Unit,
    onRequestPermission: () -> Unit,
    onLoadDemoTracks: () -> Unit,
    onRescan: () -> Unit,
    onPlayTrack: (MusicTrack, List<MusicTrack>) -> Unit,
    onPlayList: (List<MusicTrack>, Int, Boolean) -> Unit,
    onToggleFavourite: (MusicTrack) -> Unit,
    onPlayNext: (MusicTrack) -> Unit,
    onAddToPlaylist: (MusicTrack) -> Unit
) {
    val listState = rememberLazyListState()
    val isScrolled by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        if (isScrolled) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), thickness = 0.5.dp)
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                bottom = bottomContentPadding.calculateBottomPadding() + 24.dp
            )
        ) {
        if (!hasAudioPermission || tracks.isEmpty()) {
            item(key = "tracks_empty_perm", contentType = "empty_prompt") {
                Box(modifier = Modifier.padding(16.dp)) {
                    EmptyLibraryPromptCard(
                        hasAudioPermission = hasAudioPermission,
                        isScanning = isScanning,
                        onRequestPermission = onRequestPermission,
                        onLoadDemoTracks = onLoadDemoTracks,
                        onRescan = onRescan
                    )
                }
            }
        } else {
            item(key = "tracks_sheet_header", contentType = "header") {
                SheetHeaderBar(
                    sortOrder = sortOrder,
                    onSortOrderChange = onSortOrderChange,
                    trailingContent = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = { onPlayList(tracks, 0, true) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("samsung_shuffle_all")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Shuffle,
                                    contentDescription = stringResource(R.string.cd_shuffle),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            IconButton(
                                onClick = { onPlayList(tracks, 0, false) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("samsung_play_all")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_play),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                )
            }

            itemsIndexed(
                tracks,
                key = { _, track -> "track_${track.id}" },
                contentType = { _, _ -> "track_row" }
            ) { index, track ->
                val isCurrent = currentTrackId == track.id
                SamsungCleanTrackRow(
                    track = track,
                    isCurrentTrack = isCurrent,
                    isPlaying = isCurrent && isPlaying,
                    isFavourite = track.id in favouriteUris,
                    showDivider = index < tracks.lastIndex,
                    onClick = { onPlayTrack(track, tracks) },
                    onToggleFavourite = { onToggleFavourite(track) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) }
                )
            }
        }
        }
    }
}

@Composable
private fun SamsungCleanTrackRow(
    track: MusicTrack,
    isCurrentTrack: Boolean,
    isPlaying: Boolean,
    isFavourite: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit,
    onToggleFavourite: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToPlaylist: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 18.dp, end = 6.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AlbumArtwork(
                artworkUri = track.artworkUri,
                isPlayingOverlay = isCurrentTrack && isPlaying,
                cornerRadius = 12.dp,
                thumbnailSizePx = 144,
                crossfadeEnabled = false,
                albumId = track.albumId,
                modifier = Modifier.size(48.dp)
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    fontSize = 16.sp,
                    fontWeight = if (isCurrentTrack) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isCurrentTrack) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = track.artist,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("track_menu_${track.title}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.cd_more_options),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (menuExpanded) {
                    DropdownMenu(
                        expanded = true,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.play_next)) },
                            leadingIcon = { Icon(Icons.Filled.QueuePlayNext, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onPlayNext()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.add_to_playlist)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onAddToPlaylist()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isFavourite) "Remove from Favorites" else "Add to Favorites") },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isFavourite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                    contentDescription = null,
                                    tint = if (isFavourite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleFavourite()
                            }
                        )
                    }
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outline,
                thickness = 0.5.dp,
                modifier = Modifier.padding(start = 80.dp, end = 18.dp)
            )
        }
    }
}

@Composable
private fun AlbumsTabPage(
    albums: List<AlbumGroup>,
    sortOrder: LibrarySortOrder,
    bottomContentPadding: PaddingValues,
    onSortOrderChange: (LibrarySortOrder) -> Unit,
    onOpenDetail: (String, String, List<MusicTrack>) -> Unit
) {
    if (albums.isEmpty()) {
        OneUiEmptyMessage("No albums found on this device.")
        return
    }
    val gridState = rememberLazyGridState()
    val isScrolled by remember(gridState) {
        derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0 }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        if (isScrolled) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), thickness = 0.5.dp)
        }
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 18.dp,
                end = 18.dp,
                top = 4.dp,
                bottom = bottomContentPadding.calculateBottomPadding() + 24.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "albums_header", contentType = "header") {
                SheetHeaderBar(
                    sortOrder = sortOrder,
                    onSortOrderChange = onSortOrderChange
                )
            }
            items(albums, key = { "album_${it.albumName}" }, contentType = { "album_grid_card" }) { album ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onOpenDetail(album.albumName, album.artistName, album.tracks)
                        },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AlbumArtwork(
                        artworkUri = album.artworkUri,
                        cornerRadius = 20.dp,
                        thumbnailSizePx = 320,
                        crossfadeEnabled = false,
                        albumId = album.firstAlbumId,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = album.albumName,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = album.subtitle,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun ArtistsTabPage(
    artists: List<ArtistGroup>,
    bottomContentPadding: PaddingValues,
    onOpenDetail: (String, String, List<MusicTrack>) -> Unit
) {
    if (artists.isEmpty()) {
        OneUiEmptyMessage("No artists found on this device.")
        return
    }
    val listState = rememberLazyListState()
    val isScrolled by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        if (isScrolled) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), thickness = 0.5.dp)
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = 6.dp,
                bottom = bottomContentPadding.calculateBottomPadding() + 24.dp
            )
        ) {
            item(key = "artists_header", contentType = "header") {
                SheetHeaderBar()
            }
            itemsIndexed(artists, key = { _, it -> "artist_${it.artistName}" }, contentType = { _, _ -> "group_row" }) { idx, artist ->
                SamsungGroupListRow(
                    title = artist.artistName,
                    subtitle = artist.subtitle,
                    artworkUri = artist.artworkUri,
                    albumId = artist.firstAlbumId,
                    circularArt = true,
                    fallbackIcon = Icons.Filled.Person,
                    showDivider = idx < artists.lastIndex,
                    onClick = {
                        onOpenDetail(artist.artistName, artist.trackCountLabel, artist.tracks)
                    }
                )
            }
        }
    }
}

@Composable
private fun GenresTabPage(
    genres: List<GenreGroup>,
    bottomContentPadding: PaddingValues,
    onOpenDetail: (String, String, List<MusicTrack>) -> Unit
) {
    if (genres.isEmpty()) {
        OneUiEmptyMessage("No genres found in your library.")
        return
    }
    val listState = rememberLazyListState()
    val isScrolled by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        if (isScrolled) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), thickness = 0.5.dp)
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = 6.dp,
                bottom = bottomContentPadding.calculateBottomPadding() + 24.dp
            )
        ) {
            item(key = "genres_header", contentType = "header") {
                SheetHeaderBar()
            }
            itemsIndexed(genres, key = { _, it -> "genre_${it.genreName}" }, contentType = { _, _ -> "group_row" }) { idx, genre ->
                SamsungGroupListRow(
                    title = genre.genreName,
                    subtitle = genre.trackCountLabel,
                    artworkUri = genre.firstArtworkUri,
                    albumId = genre.firstAlbumId,
                    circularArt = false,
                    fallbackIcon = Icons.Filled.GraphicEq,
                    showDivider = idx < genres.lastIndex,
                    onClick = {
                        onOpenDetail(genre.genreName, genre.trackCountLabel, genre.tracks)
                    }
                )
            }
        }
    }
}

@Composable
private fun FoldersTabPage(
    folders: List<FolderGroup>,
    bottomContentPadding: PaddingValues,
    onOpenDetail: (String, String, List<MusicTrack>) -> Unit
) {
    if (folders.isEmpty()) {
        OneUiEmptyMessage("No local music folders found.")
        return
    }
    val listState = rememberLazyListState()
    val isScrolled by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        if (isScrolled) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), thickness = 0.5.dp)
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = 6.dp,
                bottom = bottomContentPadding.calculateBottomPadding() + 24.dp
            )
        ) {
            item(key = "folders_header", contentType = "header") {
                SheetHeaderBar()
            }
            itemsIndexed(folders, key = { _, it -> "folder_${it.folderPath}" }, contentType = { _, _ -> "group_row" }) { idx, folder ->
                SamsungGroupListRow(
                    title = folder.folderName,
                    subtitle = folder.subtitle,
                    artworkUri = null,
                    albumId = -1L,
                    circularArt = false,
                    fallbackIcon = Icons.Filled.Folder,
                    showDivider = idx < folders.lastIndex,
                    onClick = {
                        onOpenDetail(folder.folderName, folder.folderPath, folder.tracks)
                    }
                )
            }
        }
    }
}

@Composable
private fun SamsungGroupListRow(
    title: String,
    subtitle: String,
    artworkUri: android.net.Uri?,
    albumId: Long,
    circularArt: Boolean,
    fallbackIcon: ImageVector,
    showDivider: Boolean,
    onClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val artClip = if (circularArt) CircleShape else GroupArtShape
            if (artworkUri != null) {
                AlbumArtwork(
                    artworkUri = artworkUri,
                    cornerRadius = if (circularArt) 26.dp else 12.dp,
                    thumbnailSizePx = 144,
                    crossfadeEnabled = false,
                    albumId = albumId,
                    modifier = Modifier
                        .size(50.dp)
                        .clip(artClip)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(artClip)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = fallbackIcon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outline,
                thickness = 0.5.dp,
                modifier = Modifier.padding(start = 84.dp, end = 18.dp)
            )
        }
    }
}

@Composable
private fun SearchResultsSheetBody(
    searchQuery: String,
    filteredTracks: List<MusicTrack>,
    currentTrackId: String?,
    isPlaying: Boolean,
    favouriteUris: Set<String>,
    bottomContentPadding: PaddingValues,
    onPlayTrack: (MusicTrack, List<MusicTrack>) -> Unit,
    onToggleFavourite: (MusicTrack) -> Unit,
    onPlayNext: (MusicTrack) -> Unit,
    onAddToPlaylist: (MusicTrack) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = 14.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 24.dp
        )
    ) {
        item(key = "search_count", contentType = "header") {
            Text(
                text = if (searchQuery.isBlank()) "All tracks (${filteredTracks.size})"
                else "Results (${filteredTracks.size})",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )
        }
        if (filteredTracks.isEmpty()) {
            item(key = "search_empty", contentType = "empty") {
                OneUiEmptyMessage("No local songs match \"$searchQuery\".")
            }
        } else {
            itemsIndexed(
                filteredTracks,
                key = { _, it -> "search_${it.id}" },
                contentType = { _, _ -> "track_row" }
            ) { idx, track ->
                val isCurrent = currentTrackId == track.id
                SamsungCleanTrackRow(
                    track = track,
                    isCurrentTrack = isCurrent,
                    isPlaying = isCurrent && isPlaying,
                    isFavourite = track.id in favouriteUris,
                    showDivider = idx < filteredTracks.lastIndex,
                    onClick = { onPlayTrack(track, filteredTracks) },
                    onToggleFavourite = { onToggleFavourite(track) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) }
                )
            }
        }
    }
}

@Composable
private fun SamsungDetailView(
    detail: LibraryDetailFilter,
    favouriteUris: Set<String>,
    currentTrackId: String?,
    isPlaying: Boolean,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onPlayTrack: (MusicTrack, List<MusicTrack>) -> Unit,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
    onToggleFavourite: (MusicTrack) -> Unit,
    onPlayNext: (MusicTrack) -> Unit,
    onAddToPlaylist: (MusicTrack) -> Unit,
    onChangeCoverImage: (MusicTrack) -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("library_detail_back")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = detail.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = detail.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (detail.tracks.isNotEmpty()) {
                IconButton(
                    onClick = { onChangeCoverImage(detail.tracks.first()) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("detail_change_cover_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Image,
                        contentDescription = stringResource(R.string.change_cover_image),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                IconButton(
                    onClick = onShuffle,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shuffle,
                        contentDescription = stringResource(R.string.cd_shuffle),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                IconButton(
                    onClick = onPlayAll,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(MainSheetShape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
        ) {
            if (detail.tracks.isEmpty()) {
                OneUiEmptyMessage("No tracks in this section yet.")
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = 10.dp,
                        bottom = bottomContentPadding.calculateBottomPadding() + 24.dp
                    )
                ) {
                    itemsIndexed(
                        detail.tracks,
                        key = { _, it -> "detail_${it.id}" },
                        contentType = { _, _ -> "track_row" }
                    ) { idx, track ->
                        val isCurrent = currentTrackId == track.id
                        SamsungCleanTrackRow(
                            track = track,
                            isCurrentTrack = isCurrent,
                            isPlaying = isCurrent && isPlaying,
                            isFavourite = track.id in favouriteUris,
                            showDivider = idx < detail.tracks.lastIndex,
                            onClick = { onPlayTrack(track, detail.tracks) },
                            onToggleFavourite = { onToggleFavourite(track) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OneUiEmptyMessage(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SimplePlaylistNameDialog(
    title: String,
    initialValue: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember(initialValue) { mutableStateOf(initialValue) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shape = DialogCornerShape,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                placeholder = { Text("Playlist name") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("playlist_name_input")
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text.trim()) },
                enabled = text.isNotBlank(),
                modifier = Modifier.testTag("playlist_name_confirm")
            ) {
                Text(confirmLabel, color = MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurface)
            }
        }
    )
}
