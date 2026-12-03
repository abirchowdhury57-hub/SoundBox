package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.AlbumArtwork
import com.example.PlaybackUiState
import com.example.R
import com.example.data.MusicTrack

private val HomeFocusSingleShape = RoundedCornerShape(24.dp)
private val HomeFocusTopShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
private val HomeFocusBottomShape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
private val HomeActionTileShape = RoundedCornerShape(12.dp)
private val HomeRecentCardShape = RoundedCornerShape(14.dp)
private val HomeTrailingShape = RoundedCornerShape(8.dp)

private fun homeFocusBlockShape(isFirst: Boolean, isLast: Boolean): Shape = when {
    isFirst && isLast -> HomeFocusSingleShape
    isFirst -> HomeFocusTopShape
    isLast -> HomeFocusBottomShape
    else -> RectangleShape
}

@Composable
fun HomeScreen(
    allTracks: List<MusicTrack>,
    recentlyPlayed: List<MusicTrack>,
    recentlyAdded: List<MusicTrack>,
    filteredTracks: List<MusicTrack>,
    favouriteUris: Set<String>,
    playlistCount: Int,
    searchQuery: String,
    playbackState: PlaybackUiState,
    hasAudioPermission: Boolean,
    isScanning: Boolean,
    equalizerActive: Boolean,
    equalizerPresetLabel: String,
    bottomContentPadding: PaddingValues,
    onOpenDrawer: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onExploreLibrary: () -> Unit,
    onRescan: () -> Unit,
    onRequestAudioPermission: () -> Unit,
    onLoadDemoTracks: () -> Unit,
    onPlayTrack: (MusicTrack, List<MusicTrack>) -> Unit,
    onShuffleAll: () -> Unit,
    onToggleFavourite: (MusicTrack) -> Unit,
    onPlayNext: (MusicTrack) -> Unit,
    onAddToPlaylist: (MusicTrack) -> Unit
) {
    val recentSlice = remember(recentlyAdded) { recentlyAdded.take(10) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("home_screen"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        // Minimal One UI Top Bar
        item(key = "home_top_bar", contentType = "top_bar") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = onOpenDrawer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_drawer_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Menu,
                            contentDescription = stringResource(R.string.cd_open_drawer),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Text(
                        text = stringResource(R.string.brand_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenEqualizer,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_equalizer_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Equalizer,
                            contentDescription = stringResource(R.string.cd_equalizer),
                            tint = if (equalizerActive) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    IconButton(
                        onClick = onRescan,
                        enabled = !isScanning,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("home_rescan_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.rescan_library),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Offline Search Field
        item(key = "home_search_field", contentType = "search_bar") {
            SearchFieldBar(
                query = searchQuery,
                onQueryChange = onSearchQueryChange,
                modifier = Modifier.padding(bottom = 16.dp)
            )
        }

        if (searchQuery.isNotBlank()) {
            item(key = "home_search_header", contentType = "section_header") {
                Text(
                    text = "Search Results (${filteredTracks.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }
            if (filteredTracks.isEmpty()) {
                item(key = "home_search_empty", contentType = "empty") {
                    Text(
                        text = "No local tracks match \"$searchQuery\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                itemsIndexed(
                    filteredTracks,
                    key = { _, track -> "home_search_${track.id}" },
                    contentType = { _, _ -> "track_row" }
                ) { idx, track ->
                    val isFirst = idx == 0
                    val isLast = idx == filteredTracks.lastIndex
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(homeFocusBlockShape(isFirst, isLast))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        TrackRowItem(
                            track = track,
                            isCurrentTrack = playbackState.currentTrack?.id == track.id,
                            isPlaying = playbackState.isPlaying,
                            isFavourite = track.contentUri.toString() in favouriteUris,
                            onClick = { onPlayTrack(track, filteredTracks) },
                            onToggleFavourite = { onToggleFavourite(track) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        if (!isLast) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outline,
                                thickness = 0.5.dp,
                                modifier = Modifier.padding(start = 72.dp, end = 16.dp)
                            )
                        }
                    }
                }
            }
        } else {
            // Understated Samsung One UI Library Summary Card
            item(key = "home_overview_card", contentType = "overview_card") {
                LibraryOverviewCard(
                    trackCount = allTracks.size,
                    playlistCount = playlistCount,
                    favouriteCount = favouriteUris.size,
                    equalizerActive = equalizerActive,
                    equalizerPresetLabel = equalizerPresetLabel,
                    onExploreLibrary = onExploreLibrary,
                    onShuffleAll = onShuffleAll,
                    onOpenEqualizer = onOpenEqualizer
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            if (!hasAudioPermission || allTracks.isEmpty()) {
                item(key = "home_empty_prompt", contentType = "empty_prompt") {
                    EmptyLibraryPromptCard(
                        hasAudioPermission = hasAudioPermission,
                        isScanning = isScanning,
                        onRequestPermission = onRequestAudioPermission,
                        onLoadDemoTracks = onLoadDemoTracks,
                        onRescan = onRescan
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            if (recentlyPlayed.isNotEmpty()) {
                item(key = "home_recent_played_header", contentType = "section_header") {
                    SectionHeader(
                        title = stringResource(R.string.recently_played),
                        trailing = "${recentlyPlayed.size}"
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }
                item(key = "home_recent_played_row", contentType = "recent_played_row") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            recentlyPlayed,
                            key = { "recent_played_${it.id}" },
                            contentType = { "recent_card" }
                        ) { track ->
                            RecentlyPlayedCard(
                                track = track,
                                isPlayingThis = playbackState.currentTrack?.id == track.id && playbackState.isPlaying,
                                onClick = { onPlayTrack(track, recentlyPlayed) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            if (recentSlice.isNotEmpty()) {
                item(key = "home_recent_added_header", contentType = "section_header") {
                    SectionHeader(
                        title = stringResource(R.string.recently_added),
                        trailing = "See all",
                        onTrailingClick = onExploreLibrary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }
                itemsIndexed(
                    recentSlice,
                    key = { _, track -> "home_recent_added_${track.id}" },
                    contentType = { _, _ -> "track_row" }
                ) { idx, track ->
                    val isFirst = idx == 0
                    val isLast = idx == recentSlice.lastIndex
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(homeFocusBlockShape(isFirst, isLast))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        TrackRowItem(
                            track = track,
                            isCurrentTrack = playbackState.currentTrack?.id == track.id,
                            isPlaying = playbackState.isPlaying,
                            isFavourite = track.contentUri.toString() in favouriteUris,
                            onClick = { onPlayTrack(track, recentlyAdded) },
                            onToggleFavourite = { onToggleFavourite(track) },
                            onPlayNext = { onPlayNext(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        if (!isLast) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outline,
                                thickness = 0.5.dp,
                                modifier = Modifier.padding(start = 72.dp, end = 16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryOverviewCard(
    trackCount: Int,
    playlistCount: Int,
    favouriteCount: Int,
    equalizerActive: Boolean,
    equalizerPresetLabel: String,
    onExploreLibrary: () -> Unit,
    onShuffleAll: () -> Unit,
    onOpenEqualizer: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HomeFocusSingleShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = "Local Library",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "$trackCount songs  •  $playlistCount playlists  •  $favouriteCount favourites",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OneUiActionTile(
                icon = Icons.Filled.LibraryMusic,
                label = stringResource(R.string.explore_library),
                highlighted = false,
                enabled = true,
                onClick = onExploreLibrary,
                modifier = Modifier
                    .weight(1f)
                    .testTag("explore_library_button")
            )
            OneUiActionTile(
                icon = Icons.Filled.Shuffle,
                label = "Shuffle",
                highlighted = false,
                enabled = trackCount > 0,
                onClick = onShuffleAll,
                modifier = Modifier
                    .weight(1f)
                    .testTag("home_shuffle_button")
            )
            OneUiActionTile(
                icon = Icons.Filled.Equalizer,
                label = if (equalizerActive) equalizerPresetLabel else "EQ",
                highlighted = equalizerActive,
                enabled = true,
                onClick = onOpenEqualizer,
                modifier = Modifier
                    .weight(1f)
                    .testTag("home_equalizer_tile")
            )
        }
    }
}

@Composable
private fun OneUiActionTile(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(HomeActionTileShape)
            .background(
                if (highlighted) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = when {
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                highlighted -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.size(17.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = when {
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                highlighted -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RecentlyPlayedCard(
    track: MusicTrack,
    isPlayingThis: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(136.dp)
            .clip(HomeRecentCardShape)
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp)
    ) {
        Box {
            AlbumArtwork(
                artworkUri = track.artworkUri,
                isPlayingOverlay = isPlayingThis,
                cornerRadius = 12.dp,
                thumbnailSizePx = 256,
                crossfadeEnabled = false,
                albumId = track.albumId,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(0xB30B0B0E)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = stringResource(R.string.cd_play),
                    tint = Color(0xFFF3F4F6),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.titleSmall,
            color = if (isPlayingThis) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = track.artist,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SectionHeader(
    title: String,
    trailing: String,
    onTrailingClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = trailing,
            style = MaterialTheme.typography.labelMedium,
            color = if (onTrailingClick != null) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
            },
            modifier = if (onTrailingClick != null) {
                Modifier
                    .clip(HomeTrailingShape)
                    .clickable(onClick = onTrailingClick)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            } else Modifier
        )
    }
}
