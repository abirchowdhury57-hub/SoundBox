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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ARTWORK_THUMBNAIL_LIST_PX
import com.example.AlbumArtwork
import com.example.R
import com.example.data.MusicTrack
import com.example.data.PlaylistUiModel
import com.example.data.formatDuration

private val PlaylistPillShape = RoundedCornerShape(999.dp)
private val PlaylistSheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
private val PlaylistFocusSingleShape = RoundedCornerShape(24.dp)
private val PlaylistFocusTopShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
private val PlaylistFocusBottomShape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
private val PickTrackRowShape = RoundedCornerShape(10.dp)

private fun playlistFocusBlockShape(isFirst: Boolean, isLast: Boolean): Shape = when {
    isFirst && isLast -> PlaylistFocusSingleShape
    isFirst -> PlaylistFocusTopShape
    isLast -> PlaylistFocusBottomShape
    else -> RectangleShape
}

@Composable
fun PlaylistsScreen(
    playlists: List<PlaylistUiModel>,
    allTracks: List<MusicTrack>,
    selectedPlaylistId: Long?,
    currentTrackId: String?,
    isPlaying: Boolean,
    bottomContentPadding: PaddingValues,
    onOpenDrawer: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onClosePlaylist: () -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onAddTrackToPlaylist: (Long, String, MusicTrack) -> Unit,
    onRemoveTrackFromPlaylist: (Long, MusicTrack) -> Unit,
    onMoveTrackInPlaylist: (Long, Int, Int) -> Unit,
    onPlayPlaylist: (List<MusicTrack>, Int, Boolean) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var playlistToRename by remember { mutableStateOf<PlaylistUiModel?>(null) }
    var playlistToDelete by remember { mutableStateOf<PlaylistUiModel?>(null) }

    val selectedPlaylist = remember(playlists, selectedPlaylistId) {
        playlists.firstOrNull { it.id == selectedPlaylistId }
    }

    if (selectedPlaylist != null) {
        BackHandler(onBack = onClosePlaylist)
        PlaylistDetailScreen(
            playlist = selectedPlaylist,
            allTracks = allTracks,
            currentTrackId = currentTrackId,
            isPlaying = isPlaying,
            bottomContentPadding = bottomContentPadding,
            onBack = onClosePlaylist,
            onRenameRequest = { playlistToRename = selectedPlaylist },
            onDeleteRequest = { playlistToDelete = selectedPlaylist },
            onAddTrack = { track ->
                onAddTrackToPlaylist(selectedPlaylist.id, selectedPlaylist.name, track)
            },
            onRemoveTrack = { track ->
                onRemoveTrackFromPlaylist(selectedPlaylist.id, track)
            },
            onMoveTrack = { fromIdx, toIdx ->
                onMoveTrackInPlaylist(selectedPlaylist.id, fromIdx, toIdx)
            },
            onPlayTracks = onPlayPlaylist
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .testTag("playlists_screen")
        ) {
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
                        text = "Playlists",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                Button(
                    onClick = { showCreateDialog = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    shape = PlaylistPillShape,
                    modifier = Modifier.testTag("create_playlist_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New")
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 12.dp,
                    end = 12.dp,
                    top = 8.dp,
                    bottom = bottomContentPadding.calculateBottomPadding() + 20.dp
                ),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                if (playlists.isEmpty()) {
                    item(key = "playlists_empty", contentType = "empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(PlaylistFocusSingleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "No playlists yet",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Create a playlist to organize and reorder songs on your device.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = { showCreateDialog = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.primary
                                ),
                                shape = PlaylistPillShape,
                                modifier = Modifier.testTag("empty_create_playlist_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.create_playlist))
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        playlists,
                        key = { _, it -> it.id },
                        contentType = { _, _ -> "playlist_row" }
                    ) { idx, playlist ->
                        val isFirst = idx == 0
                        val isLast = idx == playlists.lastIndex
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(playlistFocusBlockShape(isFirst, isLast))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                        ) {
                            PlaylistSummaryCard(
                                playlist = playlist,
                                onOpen = { onOpenPlaylist(playlist.id) },
                                onPlay = {
                                    if (playlist.tracks.isNotEmpty()) {
                                        onPlayPlaylist(playlist.tracks, 0, false)
                                    }
                                },
                                onRename = { playlistToRename = playlist },
                                onDelete = { playlistToDelete = playlist }
                            )
                            if (!isLast) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outline,
                                    thickness = 0.5.dp,
                                    modifier = Modifier.padding(start = 78.dp, end = 16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        PlaylistNameDialog(
            title = stringResource(R.string.create_playlist),
            initialValue = "",
            confirmLabel = "Create",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                onCreatePlaylist(name)
                showCreateDialog = false
            }
        )
    }

    playlistToRename?.let { target ->
        PlaylistNameDialog(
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
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Delete \"${target.name}\"?") },
            text = {
                Text(
                    text = "This removes the playlist from local storage. Your audio files on the device remain untouched.",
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
private fun PlaylistSummaryCard(
    playlist: PlaylistUiModel,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArtwork(
            artworkUri = playlist.firstArtworkUri,
            cornerRadius = 10.dp,
            thumbnailSizePx = ARTWORK_THUMBNAIL_LIST_PX,
            crossfadeEnabled = false,
            albumId = playlist.firstAlbumId,
            modifier = Modifier.size(50.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = playlist.trackCountLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(
            onClick = onPlay,
            enabled = playlist.tracks.isNotEmpty(),
            modifier = Modifier.minimumInteractiveComponentSize()
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = stringResource(R.string.cd_play),
                tint = if (playlist.tracks.isNotEmpty()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
            )
        }
        IconButton(
            onClick = onRename,
            modifier = Modifier.minimumInteractiveComponentSize()
        ) {
            Icon(
                imageVector = Icons.Filled.Edit,
                contentDescription = stringResource(R.string.rename_playlist),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(
            onClick = onDelete,
            modifier = Modifier.minimumInteractiveComponentSize()
        ) {
            Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = stringResource(R.string.delete_playlist),
                tint = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun PlaylistDetailScreen(
    playlist: PlaylistUiModel,
    allTracks: List<MusicTrack>,
    currentTrackId: String?,
    isPlaying: Boolean,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onRenameRequest: () -> Unit,
    onDeleteRequest: () -> Unit,
    onAddTrack: (MusicTrack) -> Unit,
    onRemoveTrack: (MusicTrack) -> Unit,
    onMoveTrack: (Int, Int) -> Unit,
    onPlayTracks: (List<MusicTrack>, Int, Boolean) -> Unit
) {
    var showAddTracksDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("playlist_detail_screen")
    ) {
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
                    .testTag("playlist_detail_back")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = playlist.trackCountLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onRenameRequest,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = stringResource(R.string.rename_playlist),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onDeleteRequest,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = stringResource(R.string.delete_playlist),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Play / Shuffle / Add Songs bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onPlayTracks(playlist.tracks, 0, false) },
                enabled = playlist.tracks.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary
                ),
                shape = PlaylistPillShape,
                modifier = Modifier
                    .weight(1f)
                    .testTag("play_playlist_button")
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Play")
            }

            OutlinedButton(
                onClick = { onPlayTracks(playlist.tracks, 0, true) },
                enabled = playlist.tracks.isNotEmpty(),
                shape = PlaylistPillShape,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    Icons.Filled.Shuffle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Shuffle", color = MaterialTheme.colorScheme.onSurface)
            }

            OutlinedButton(
                onClick = { showAddTracksDialog = true },
                shape = PlaylistPillShape,
                modifier = Modifier.testTag("playlist_add_tracks_button")
            ) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add", color = MaterialTheme.colorScheme.onSurface)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Main 28.dp top-corner rounded Samsung Music sheet
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(PlaylistSheetShape)
                .background(MaterialTheme.colorScheme.surfaceContainer)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = 12.dp,
                    bottom = bottomContentPadding.calculateBottomPadding() + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                if (playlist.tracks.isEmpty()) {
                    item(key = "playlist_detail_empty", contentType = "empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "This playlist has no tracks yet. Tap \"Add\" above to pick songs from your library.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        playlist.tracks,
                        key = { _, track -> "${playlist.id}_${track.id}" },
                        contentType = { _, _ -> "playlist_track_row" }
                    ) { index, track ->
                        val isLast = index == playlist.tracks.lastIndex
                        val isCurrent = currentTrackId == track.id
                        val subtitle = remember(track.artist, track.durationMs) {
                            "${track.artist} • ${formatDuration(track.durationMs)}"
                        }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                        else Color.Transparent
                                    )
                                    .clickable { onPlayTracks(playlist.tracks, index, false) }
                                    .padding(start = 18.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AlbumArtwork(
                                    artworkUri = track.artworkUri,
                                    isPlayingOverlay = isCurrent && isPlaying,
                                    cornerRadius = 12.dp,
                                    thumbnailSizePx = ARTWORK_THUMBNAIL_LIST_PX,
                                    crossfadeEnabled = false,
                                    albumId = track.albumId,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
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
                                IconButton(
                                    onClick = { onMoveTrack(index, index - 1) },
                                    enabled = index > 0,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowUp,
                                        contentDescription = stringResource(R.string.cd_move_up),
                                        tint = if (index > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
                                    )
                                }
                                IconButton(
                                    onClick = { onMoveTrack(index, index + 1) },
                                    enabled = index < playlist.tracks.lastIndex,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowDown,
                                        contentDescription = stringResource(R.string.cd_move_down),
                                        tint = if (index < playlist.tracks.lastIndex) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveTrack(track) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.RemoveCircleOutline,
                                        contentDescription = stringResource(R.string.cd_remove_track),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            if (!isLast) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outline,
                                    thickness = 0.5.dp,
                                    modifier = Modifier.padding(start = 80.dp, end = 18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddTracksDialog) {
        val existingIds = remember(playlist.tracks) { playlist.tracks.mapTo(HashSet()) { it.id } }
        AlertDialog(
            onDismissRequest = { showAddTracksDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Add Songs to ${playlist.name}") },
            text = {
                if (allTracks.isEmpty()) {
                    Text(
                        text = "No local songs found on this device yet. Add audio files to your device storage and rescan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.height(320.dp)
                    ) {
                        items(allTracks, key = { "pick_${it.id}" }, contentType = { "pick_track_row" }) { track ->
                            val inPlaylist = track.id in existingIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(PickTrackRowShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .clickable {
                                        if (inPlaylist) onRemoveTrack(track) else onAddTrack(track)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (inPlaylist) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (inPlaylist) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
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
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddTracksDialog = false }) {
                    Text("Done", color = MaterialTheme.colorScheme.primary)
                }
            }
        )
    }
}

@Composable
private fun PlaylistNameDialog(
    title: String,
    initialValue: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember(initialValue) { mutableStateOf(initialValue) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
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
