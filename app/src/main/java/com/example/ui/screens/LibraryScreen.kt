package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ARTWORK_THUMBNAIL_LIST_PX
import com.example.AlbumArtwork
import com.example.R
import com.example.data.AlbumGroup
import com.example.data.ArtistGroup
import com.example.data.FolderGroup
import com.example.data.GenreGroup
import com.example.data.LibrarySortOrder
import com.example.data.LibraryTab
import com.example.data.MusicTrack
import com.example.viewmodel.LibraryDetailFilter

private val TabPillShape = RoundedCornerShape(999.dp)
private val GroupCardShape = RoundedCornerShape(14.dp)
private val GroupIconShape = RoundedCornerShape(10.dp)
private val ActionButtonShape = RoundedCornerShape(12.dp)
private val FocusBlockSingleShape = RoundedCornerShape(24.dp)
private val FocusBlockTopShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
private val FocusBlockBottomShape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)

private fun libraryFocusBlockShape(isFirst: Boolean, isLast: Boolean): Shape = when {
    isFirst && isLast -> FocusBlockSingleShape
    isFirst -> FocusBlockTopShape
    isLast -> FocusBlockBottomShape
    else -> RectangleShape
}

@Composable
fun LibraryScreen(
    selectedTab: LibraryTab,
    searchQuery: String,
    sortOrder: LibrarySortOrder,
    songs: List<MusicTrack>,
    favouriteTracks: List<MusicTrack>,
    albums: List<AlbumGroup>,
    artists: List<ArtistGroup>,
    genres: List<GenreGroup>,
    folders: List<FolderGroup>,
    favouriteUris: Set<String>,
    activeDetail: LibraryDetailFilter?,
    currentTrackId: String?,
    isPlaying: Boolean,
    hasAudioPermission: Boolean,
    isScanning: Boolean,
    bottomContentPadding: PaddingValues,
    onOpenDrawer: () -> Unit,
    onSelectTab: (LibraryTab) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSortOrderChange: (LibrarySortOrder) -> Unit,
    onOpenDetail: (String, String, List<MusicTrack>) -> Unit,
    onCloseDetail: () -> Unit,
    onRequestPermission: () -> Unit,
    onLoadDemoTracks: () -> Unit,
    onRescan: () -> Unit,
    onPlayTrack: (MusicTrack, List<MusicTrack>) -> Unit,
    onPlayList: (List<MusicTrack>, Boolean) -> Unit,
    onToggleFavourite: (MusicTrack) -> Unit,
    onPlayNext: (MusicTrack) -> Unit,
    onAddToPlaylist: (MusicTrack) -> Unit
) {
    if (activeDetail != null) {
        BackHandler(onBack = onCloseDetail)
        LibraryDetailView(
            detail = activeDetail,
            favouriteUris = favouriteUris,
            currentTrackId = currentTrackId,
            isPlaying = isPlaying,
            bottomContentPadding = bottomContentPadding,
            onBack = onCloseDetail,
            onPlayTrack = onPlayTrack,
            onPlayAll = { onPlayList(activeDetail.tracks, false) },
            onShuffle = { onPlayList(activeDetail.tracks, true) },
            onToggleFavourite = onToggleFavourite,
            onPlayNext = onPlayNext,
            onAddToPlaylist = onAddToPlaylist
        )
        return
    }

    var sortMenuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("library_screen")
    ) {
        // Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Filled.Menu,
                        contentDescription = stringResource(R.string.cd_open_drawer),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Text(
                    text = "Music Library",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            Box {
                IconButton(
                    onClick = { sortMenuExpanded = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("library_sort_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Sort,
                        contentDescription = stringResource(R.string.cd_sort),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (sortMenuExpanded) {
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
        }

        // Offline Search Bar
        SearchFieldBar(
            query = searchQuery,
            onQueryChange = onSearchQueryChange,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Category Tabs (Songs, Albums, Artists, Genres, Folders, Favourites)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(LibraryTab.entries, key = { it.name }, contentType = { "tab" }) { tab ->
                val isSelected = tab == selectedTab
                Box(
                    modifier = Modifier
                        .clip(TabPillShape)
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.background
                        )
                        .clickable { onSelectTab(tab) }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                        .testTag("library_tab_${tab.name.lowercase()}")
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Tab Body
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = bottomContentPadding.calculateBottomPadding() + 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            if (!hasAudioPermission || (songs.isEmpty() && searchQuery.isBlank())) {
                item(key = "library_empty_prompt", contentType = "empty_prompt") {
                    EmptyLibraryPromptCard(
                        hasAudioPermission = hasAudioPermission,
                        isScanning = isScanning,
                        onRequestPermission = onRequestPermission,
                        onLoadDemoTracks = onLoadDemoTracks,
                        onRescan = onRescan
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }

            when (selectedTab) {
                LibraryTab.SONGS -> {
                    if (songs.isNotEmpty()) {
                        item(key = "songs_header", contentType = "header") {
                            QuickPlayActionRow(
                                countLabel = "${songs.size} songs • ${sortOrder.label}",
                                onPlayAll = { onPlayList(songs, false) },
                                onShuffle = { onPlayList(songs, true) }
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                        itemsIndexed(songs, key = { _, it -> "song_${it.id}" }, contentType = { _, _ -> "track_row" }) { idx, track ->
                            val isFirst = idx == 0
                            val isLast = idx == songs.lastIndex
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(libraryFocusBlockShape(isFirst, isLast))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                            ) {
                                val isCurrent = currentTrackId == track.id
                                TrackRowItem(
                                    track = track,
                                    isCurrentTrack = isCurrent,
                                    isPlaying = isCurrent && isPlaying,
                                    isFavourite = track.id in favouriteUris,
                                    onClick = { onPlayTrack(track, songs) },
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

                LibraryTab.ALBUMS -> {
                    if (albums.isEmpty()) {
                        item(key = "albums_empty", contentType = "empty") {
                            EmptyTabHint("No albums found in your offline library.")
                        }
                    } else {
                        itemsIndexed(albums, key = { _, it -> "album_${it.albumName}" }, contentType = { _, _ -> "group_row" }) { idx, album ->
                            FocusBlockRowContainer(isFirst = idx == 0, isLast = idx == albums.lastIndex) {
                                GroupRowCard(
                                    title = album.albumName,
                                    subtitle = album.dotSubtitle,
                                    artworkUri = album.artworkUri,
                                    albumId = album.firstAlbumId,
                                    fallbackIcon = Icons.Filled.Album,
                                    onClick = {
                                        onOpenDetail(album.albumName, album.artistName, album.tracks)
                                    }
                                )
                            }
                        }
                    }
                }

                LibraryTab.ARTISTS -> {
                    if (artists.isEmpty()) {
                        item(key = "artists_empty", contentType = "empty") {
                            EmptyTabHint("No artists found in your offline library.")
                        }
                    } else {
                        itemsIndexed(artists, key = { _, it -> "artist_${it.artistName}" }, contentType = { _, _ -> "group_row" }) { idx, artist ->
                            FocusBlockRowContainer(isFirst = idx == 0, isLast = idx == artists.lastIndex) {
                                GroupRowCard(
                                    title = artist.artistName,
                                    subtitle = artist.dotSubtitle,
                                    artworkUri = artist.artworkUri,
                                    albumId = artist.firstAlbumId,
                                    fallbackIcon = Icons.Filled.Person,
                                    onClick = {
                                        onOpenDetail(
                                            artist.artistName,
                                            artist.trackCountLabel,
                                            artist.tracks
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                LibraryTab.GENRES -> {
                    if (genres.isEmpty()) {
                        item(key = "genres_empty", contentType = "empty") {
                            EmptyTabHint("No genres found in your offline library.")
                        }
                    } else {
                        itemsIndexed(genres, key = { _, it -> "genre_${it.genreName}" }, contentType = { _, _ -> "group_row" }) { idx, genre ->
                            FocusBlockRowContainer(isFirst = idx == 0, isLast = idx == genres.lastIndex) {
                                GroupRowCard(
                                    title = genre.genreName,
                                    subtitle = genre.songCountLabel,
                                    artworkUri = null,
                                    fallbackIcon = Icons.Filled.GraphicEq,
                                    onClick = {
                                        onOpenDetail(
                                            genre.genreName,
                                            genre.trackCountLabel,
                                            genre.tracks
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                LibraryTab.FOLDERS -> {
                    if (folders.isEmpty()) {
                        item(key = "folders_empty", contentType = "empty") {
                            EmptyTabHint("No local music folders found.")
                        }
                    } else {
                        itemsIndexed(folders, key = { _, it -> "folder_${it.folderPath}" }, contentType = { _, _ -> "group_row" }) { idx, folder ->
                            FocusBlockRowContainer(isFirst = idx == 0, isLast = idx == folders.lastIndex) {
                                GroupRowCard(
                                    title = folder.folderName,
                                    subtitle = folder.dotSubtitle,
                                    artworkUri = null,
                                    fallbackIcon = Icons.Filled.Folder,
                                    onClick = {
                                        onOpenDetail(folder.folderName, folder.folderPath, folder.tracks)
                                    }
                                )
                            }
                        }
                    }
                }

                LibraryTab.FAVOURITES -> {
                    if (favouriteTracks.isEmpty()) {
                        item(key = "favs_empty", contentType = "empty") {
                            EmptyTabHint("Tap the heart icon on any track or in the Full Player to save favourites locally.")
                        }
                    } else {
                        item(key = "favs_header", contentType = "header") {
                            QuickPlayActionRow(
                                countLabel = "${favouriteTracks.size} favourite track${if (favouriteTracks.size == 1) "" else "s"}",
                                onPlayAll = { onPlayList(favouriteTracks, false) },
                                onShuffle = { onPlayList(favouriteTracks, true) }
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                        itemsIndexed(favouriteTracks, key = { _, it -> "fav_${it.id}" }, contentType = { _, _ -> "track_row" }) { idx, track ->
                            FocusBlockRowContainer(isFirst = idx == 0, isLast = idx == favouriteTracks.lastIndex) {
                                val isCurrent = currentTrackId == track.id
                                TrackRowItem(
                                    track = track,
                                    isCurrentTrack = isCurrent,
                                    isPlaying = isCurrent && isPlaying,
                                    isFavourite = true,
                                    onClick = { onPlayTrack(track, favouriteTracks) },
                                    onToggleFavourite = { onToggleFavourite(track) },
                                    onPlayNext = { onPlayNext(track) },
                                    onAddToPlaylist = { onAddToPlaylist(track) },
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryDetailView(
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
    onAddToPlaylist: (MusicTrack) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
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
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = bottomContentPadding.calculateBottomPadding() + 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            item(key = "detail_header", contentType = "header") {
                QuickPlayActionRow(
                    countLabel = "${detail.tracks.size} track${if (detail.tracks.size == 1) "" else "s"}",
                    onPlayAll = onPlayAll,
                    onShuffle = onShuffle
                )
                Spacer(modifier = Modifier.height(10.dp))
            }
            itemsIndexed(detail.tracks, key = { _, it -> "detail_${it.id}" }, contentType = { _, _ -> "track_row" }) { idx, track ->
                FocusBlockRowContainer(isFirst = idx == 0, isLast = idx == detail.tracks.lastIndex) {
                    val isCurrent = currentTrackId == track.id
                    TrackRowItem(
                        track = track,
                        isCurrentTrack = isCurrent,
                        isPlaying = isCurrent && isPlaying,
                        isFavourite = track.id in favouriteUris,
                        onClick = { onPlayTrack(track, detail.tracks) },
                        onToggleFavourite = { onToggleFavourite(track) },
                        onPlayNext = { onPlayNext(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FocusBlockRowContainer(
    isFirst: Boolean,
    isLast: Boolean,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(libraryFocusBlockShape(isFirst, isLast))
            .background(MaterialTheme.colorScheme.surfaceContainer)
    ) {
        content()
        if (!isLast) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outline,
                thickness = 0.5.dp,
                modifier = Modifier.padding(start = 72.dp, end = 16.dp)
            )
        }
    }
}

@Composable
private fun QuickPlayActionRow(
    countLabel: String,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = countLabel,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onPlayAll,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                shape = ActionButtonShape,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Play All")
            }
            OutlinedButton(
                onClick = onShuffle,
                shape = ActionButtonShape,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    Icons.Filled.Shuffle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Shuffle", color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun GroupRowCard(
    title: String,
    subtitle: String,
    artworkUri: android.net.Uri?,
    fallbackIcon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    albumId: Long = -1L
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(GroupCardShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (artworkUri != null) {
            AlbumArtwork(
                artworkUri = artworkUri,
                cornerRadius = 8.dp,
                thumbnailSizePx = ARTWORK_THUMBNAIL_LIST_PX,
                crossfadeEnabled = false,
                albumId = albumId,
                modifier = Modifier.size(48.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(GroupIconShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = fallbackIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EmptyTabHint(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(FocusBlockSingleShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
