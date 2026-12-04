package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MusicTrack
import com.example.data.formatDuration
import com.example.ui.theme.AppThemeMode
import com.example.viewmodel.SleepTimerState

@Composable
fun SleepTimerDialog(
    state: SleepTimerState,
    onDismiss: () -> Unit,
    onSelectMinutes: (Int) -> Unit,
    onSelectEndOfTrack: () -> Unit,
    onTurnOff: () -> Unit
) {
    val options = listOf(15, 30, 45, 60)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column {
                Text(
                    text = stringResource(R.string.sleep_timer),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val statusSubtitle = when {
                    state.stopAfterCurrentTrack -> "Active: stops after current track"
                    state.remainingMs != null -> "Time remaining: ${formatDuration(state.remainingMs)}"
                    else -> "Pause local playback automatically"
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = statusSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OneUiDialogOptionRow(
                    label = "Off",
                    selected = !state.isActive,
                    onClick = {
                        onTurnOff()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("sleep_timer_off")
                )
                options.forEach { minutes ->
                    OneUiDialogOptionRow(
                        label = if (minutes == 60) "1 hour" else "$minutes minutes",
                        selected = false,
                        onClick = {
                            onSelectMinutes(minutes)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("sleep_timer_$minutes")
                    )
                }
                OneUiDialogOptionRow(
                    label = "End of current track",
                    selected = state.stopAfterCurrentTrack,
                    onClick = {
                        onSelectEndOfTrack()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("sleep_timer_end_track")
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = MaterialTheme.colorScheme.onSurface)
            }
        }
    )
}

@Composable
fun PlaybackSpeedDialog(
    currentSpeed: Float,
    onDismiss: () -> Unit,
    onSelectSpeed: (Float) -> Unit
) {
    val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(R.string.playback_speed),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                speeds.forEach { speed ->
                    val isSelected = kotlin.math.abs(currentSpeed - speed) < 0.05f
                    val label = when (speed) {
                        1.0f -> "1.0x (Normal)"
                        2.0f -> "2.0x"
                        else -> "${speed}x"
                    }
                    OneUiDialogOptionRow(
                        label = label,
                        selected = isSelected,
                        onClick = {
                            onSelectSpeed(speed)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("speed_option_${(speed * 100).toInt()}")
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = MaterialTheme.colorScheme.onSurface)
            }
        }
    )
}

@Composable
fun TrackDetailsDialog(
    track: MusicTrack,
    hasCustomCover: Boolean = false,
    onChangeCoverImage: (() -> Unit)? = null,
    onResetCoverImage: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var fileDetails by androidx.compose.runtime.remember(track.id) {
        androidx.compose.runtime.mutableStateOf<com.example.data.TrackFileDetails?>(null)
    }

    androidx.compose.runtime.LaunchedEffect(track.id) {
        fileDetails = com.example.data.TrackMetadataHelper.loadTrackFileDetails(context, track)
    }

    val formatText = fileDetails?.let { d ->
        if (d.bitrateLabel != null) "${d.format} • ${d.bitrateLabel}" else d.format
    } ?: "Loading…"

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                com.example.AlbumArtwork(
                    artworkUri = track.artworkUri,
                    cornerRadius = 12.dp,
                    thumbnailSizePx = 160,
                    crossfadeEnabled = false,
                    albumId = track.albumId,
                    modifier = Modifier.size(48.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.track_details),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(androidx.compose.foundation.rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val resolvedGenre = fileDetails?.genre
                    ?: com.example.data.GenreNormalizer.normalize(track.genre)
                    ?: com.example.data.GenreNormalizer.UNKNOWN_GENRE
                DetailRow("Title", track.title)
                DetailRow("Artist", track.artist)
                DetailRow("Album", track.album)
                DetailRow("Genre", resolvedGenre)
                DetailRow("Duration", formatDuration(track.durationMs))
                DetailRow("Format", formatText)
                DetailRow("File size", fileDetails?.fileSizeLabel ?: "Loading…")
                DetailRow("File path", fileDetails?.filePath ?: track.folderPath)

                if (onChangeCoverImage != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        androidx.compose.material3.OutlinedButton(
                            onClick = {
                                onDismiss()
                                onChangeCoverImage()
                            },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("track_details_change_cover")
                        ) {
                            Text(
                                text = stringResource(R.string.change_cover_image),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (hasCustomCover && onResetCoverImage != null) {
                            TextButton(
                                onClick = {
                                    onResetCoverImage()
                                    onDismiss()
                                },
                                modifier = Modifier.testTag("track_details_reset_cover")
                            ) {
                                Text("Reset", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("OK", color = MaterialTheme.colorScheme.primary)
            }
        }
    )
}

@Composable
fun SetAsDialog(
    track: MusicTrack,
    onApplySetAs: (com.example.data.SetAsType, (com.example.data.SetAsResult) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var statusMessage by androidx.compose.runtime.remember(track.id) {
        androidx.compose.runtime.mutableStateOf<String?>(null)
    }
    var needsWriteSettings by androidx.compose.runtime.remember(track.id) {
        androidx.compose.runtime.mutableStateOf(false)
    }
    var showSoundSettingsFallback by androidx.compose.runtime.remember(track.id) {
        androidx.compose.runtime.mutableStateOf(false)
    }
    var isWorking by androidx.compose.runtime.remember(track.id) {
        androidx.compose.runtime.mutableStateOf(false)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column {
                Text(
                    text = stringResource(R.string.set_as),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                com.example.data.SetAsType.entries.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable(enabled = !isWorking) {
                                isWorking = true
                                statusMessage = null
                                needsWriteSettings = false
                                showSoundSettingsFallback = false
                                onApplySetAs(option) { result ->
                                    isWorking = false
                                    when (result) {
                                        is com.example.data.SetAsResult.Success -> {
                                            onDismiss()
                                        }
                                        com.example.data.SetAsResult.NeedsWriteSettingsPermission -> {
                                            needsWriteSettings = true
                                            statusMessage = "Allow \"Modify system settings\" for Soundbox so Android lets this app set ringtones or alarms offline."
                                        }
                                        is com.example.data.SetAsResult.FallbackRequired -> {
                                            showSoundSettingsFallback = true
                                            statusMessage = result.message
                                        }
                                    }
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("set_as_${option.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = option.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                statusMessage?.let { msg ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (needsWriteSettings) {
                    androidx.compose.material3.Button(
                        onClick = {
                            val intent = android.content.Intent(
                                android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                android.net.Uri.parse("package:${context.packageName}")
                            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            val launched = runCatching { context.startActivity(intent) }.isSuccess
                            if (!launched) {
                                runCatching {
                                    context.startActivity(
                                        android.content.Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)
                                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                        },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary
                        ),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("set_as_grant_write_settings")
                    ) {
                        Text("Open Modify System Settings")
                    }
                } else if (showSoundSettingsFallback) {
                    androidx.compose.material3.OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    android.content.Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)
                                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("set_as_open_sound_settings")
                    ) {
                        Text("Open Android Sound Settings", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = MaterialTheme.colorScheme.onSurface)
            }
        }
    )
}

@Composable
fun ThemeModeDialog(
    currentMode: AppThemeMode,
    onDismiss: () -> Unit,
    onSelectMode: (AppThemeMode) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column {
                Text(
                    text = stringResource(R.string.theme_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Choose appearance for Soundbox",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AppThemeMode.entries.forEach { mode ->
                    OneUiDialogOptionRow(
                        label = mode.label,
                        selected = mode == currentMode,
                        onClick = {
                            onSelectMode(mode)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("theme_option_${mode.name.lowercase()}")
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = MaterialTheme.colorScheme.onSurface)
            }
        }
    )
}

@Composable
private fun OneUiDialogOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.surfaceContainerHigh
                else MaterialTheme.colorScheme.surfaceContainer
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
        if (selected) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
            thickness = 0.5.dp
        )
    }
}
