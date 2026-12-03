package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.example.PlaybackUiState
import com.example.R
import com.example.ServiceDiagnostics
import com.example.data.QaCheckEntity
import com.example.data.QaStatus
import com.example.ui.theme.StatusFailRed
import com.example.ui.theme.StatusPassGreen
import com.example.ui.theme.StatusWarnAmber

private val QaCardShape = RoundedCornerShape(16.dp)
private val TelemetryCardShape = RoundedCornerShape(18.dp)
private val TelemetryPillShape = RoundedCornerShape(12.dp)
private val ProgressTrackShape = RoundedCornerShape(999.dp)
private val ChipButtonShape = RoundedCornerShape(10.dp)

@Composable
fun QaChecklistScreen(
    items: List<QaCheckEntity>,
    playbackState: PlaybackUiState,
    diagnostics: ServiceDiagnostics,
    bottomContentPadding: PaddingValues,
    onOpenDrawer: () -> Unit,
    onCycleStatus: (QaCheckEntity) -> Unit,
    onSetStatus: (String, QaStatus) -> Unit,
    onSaveNotes: (String, String) -> Unit,
    onResetChecklist: () -> Unit,
    onRunRapidSkipTest: () -> Unit
) {
    var editingNoteItem by remember { mutableStateOf<QaCheckEntity?>(null) }

    val (passedCount, failedCount) = remember(items) {
        var passed = 0
        var failed = 0
        for (entry in items) {
            when (entry.status) {
                QaStatus.PASSED.name -> passed++
                QaStatus.FAILED.name -> failed++
            }
        }
        passed to failed
    }
    val progress = if (items.isEmpty()) 0f else passedCount.toFloat() / items.size.toFloat()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("qa_screen")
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
                Column {
                    Text(
                        text = "Phase 1 Stability QA",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Android 12+ Background & Lock-Screen Audit",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            IconButton(
                onClick = onResetChecklist,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("qa_reset_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.RestartAlt,
                    contentDescription = "Reset checklist",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 6.dp,
                bottom = bottomContentPadding.calculateBottomPadding() + 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Live Media3 Engine Telemetry Card
            item(key = "qa_telemetry", contentType = "telemetry") {
                Media3TelemetryCard(
                    playbackState = playbackState,
                    diagnostics = diagnostics,
                    onRunRapidSkipTest = onRunRapidSkipTest
                )
            }

            // Progress Summary
            item(key = "qa_progress", contentType = "progress") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(QaCardShape)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(0.75.dp, MaterialTheme.colorScheme.outline, QaCardShape)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "QA Readiness Progress",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$passedCount/${items.size} Passed" + if (failedCount > 0) " • $failedCount Failed" else "",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (failedCount > 0) StatusFailRed else MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(ProgressTrackShape)
                    )
                }
            }

            // Checklist Items
            items(items, key = { it.id }, contentType = { "qa_item" }) { item ->
                val status = remember(item.status) {
                    runCatching { QaStatus.valueOf(item.status) }.getOrDefault(QaStatus.UNTESTED)
                }
                QaItemCard(
                    item = item,
                    status = status,
                    onCycle = { onCycleStatus(item) },
                    onSetStatus = { next -> onSetStatus(item.id, next) },
                    onEditNotes = { editingNoteItem = item }
                )
            }
        }
    }

    editingNoteItem?.let { item ->
        var draft by remember(item.id) { mutableStateOf(item.notes) }
        AlertDialog(
            onDismissRequest = { editingNoteItem = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("QA Note: ${item.title}") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("Record device behavior, timing, or edge cases…") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSaveNotes(item.id, draft)
                        editingNoteItem = null
                    }
                ) {
                    Text("Save", color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingNoteItem = null }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurface)
                }
            }
        )
    }
}

@Composable
private fun Media3TelemetryCard(
    playbackState: PlaybackUiState,
    diagnostics: ServiceDiagnostics,
    onRunRapidSkipTest: () -> Unit
) {
    val stateLabel = when (playbackState.playbackState) {
        Player.STATE_READY -> if (playbackState.isPlaying) "PLAYING" else "READY (PAUSED)"
        Player.STATE_BUFFERING -> "BUFFERING"
        Player.STATE_ENDED -> "ENDED"
        else -> "IDLE"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TelemetryCardShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), TelemetryCardShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Live Media3 Service Telemetry",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TelemetryPill(
                label = "Controller",
                value = if (playbackState.isConnected) "CONNECTED" else "BINDING",
                ok = playbackState.isConnected,
                modifier = Modifier.weight(1f)
            )
            TelemetryPill(
                label = "Service",
                value = if (diagnostics.isServiceRunning) "ACTIVE" else "STANDBY",
                ok = diagnostics.isServiceRunning,
                modifier = Modifier.weight(1f)
            )
            TelemetryPill(
                label = "Engine",
                value = stateLabel,
                ok = playbackState.isPlaying,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TelemetryPill(
                label = "Wake Lock",
                value = "LOCAL",
                ok = diagnostics.wakeModeLocalEnabled,
                modifier = Modifier.weight(1f)
            )
            TelemetryPill(
                label = "AudioFocus",
                value = "AUTO+NOISY",
                ok = diagnostics.audioFocusManaged && diagnostics.handleAudioBecomingNoisy,
                modifier = Modifier.weight(1f)
            )
            TelemetryPill(
                label = "Queue / Skips",
                value = "${playbackState.queue.size} / ${playbackState.skipEventCount}",
                ok = true,
                modifier = Modifier.weight(1f)
            )
        }

        diagnostics.lastPlaybackError?.let { err ->
            Text(
                text = "Last engine alert: $err",
                style = MaterialTheme.typography.bodySmall,
                color = StatusFailRed
            )
        }

        Button(
            onClick = onRunRapidSkipTest,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            shape = TelemetryPillShape,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("run_rapid_skip_test_button")
        ) {
            Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Run Rapid Previous/Next Stress Test")
        }
    }
}

@Composable
private fun TelemetryPill(
    label: String,
    value: String,
    ok: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(TelemetryPillShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = if (ok) MaterialTheme.colorScheme.primary else StatusWarnAmber
        )
    }
}

@Composable
private fun QaItemCard(
    item: QaCheckEntity,
    status: QaStatus,
    onCycle: () -> Unit,
    onSetStatus: (QaStatus) -> Unit,
    onEditNotes: () -> Unit
) {
    val accent = when (status) {
        QaStatus.PASSED -> StatusPassGreen
        QaStatus.FAILED -> StatusFailRed
        QaStatus.UNTESTED -> MaterialTheme.colorScheme.outline
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(QaCardShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(0.9.dp, accent.copy(alpha = 0.65f), QaCardShape)
            .clickable(onClick = onCycle)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = when (status) {
                    QaStatus.PASSED -> Icons.Filled.CheckCircle
                    QaStatus.FAILED -> Icons.Filled.Cancel
                    QaStatus.UNTESTED -> Icons.Filled.RadioButtonUnchecked
                },
                contentDescription = status.label,
                tint = accent,
                modifier = Modifier.padding(top = 2.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.category.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onEditNotes,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Filled.EditNote,
                    contentDescription = "Edit QA note",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (item.notes.isNotBlank()) {
            Text(
                text = "Note: ${item.notes}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            StatusChipButton(
                label = "Pass",
                selected = status == QaStatus.PASSED,
                activeColor = StatusPassGreen,
                onClick = { onSetStatus(QaStatus.PASSED) },
                modifier = Modifier.weight(1f)
            )
            StatusChipButton(
                label = "Fail",
                selected = status == QaStatus.FAILED,
                activeColor = StatusFailRed,
                onClick = { onSetStatus(QaStatus.FAILED) },
                modifier = Modifier.weight(1f)
            )
            StatusChipButton(
                label = "Untested",
                selected = status == QaStatus.UNTESTED,
                activeColor = MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = { onSetStatus(QaStatus.UNTESTED) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun StatusChipButton(
    label: String,
    selected: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        shape = ChipButtonShape,
        contentPadding = PaddingValues(vertical = 6.dp, horizontal = 8.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) activeColor.copy(alpha = 0.18f) else Color.Transparent,
            contentColor = if (selected) activeColor else MaterialTheme.colorScheme.onSurfaceVariant
        ),
        modifier = modifier
    ) {
        Text(text = label, style = MaterialTheme.typography.labelMedium)
    }
}
