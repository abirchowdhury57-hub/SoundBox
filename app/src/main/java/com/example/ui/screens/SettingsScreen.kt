package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.LockScreenPlayerActivity
import com.example.R
import com.example.data.SoundboxSettings
import com.example.data.formatDuration
import com.example.ui.theme.AppThemeMode
import com.example.viewmodel.FolderFilterOption
import com.example.viewmodel.SamsungMusicTab
import com.example.viewmodel.SleepTimerState
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val SettingsCardShape = RoundedCornerShape(24.dp)

/**
 * Samsung Music One UI-style Settings screen for Soundbox.
 * Strictly offline, persisted locally via PlaybackSettingsBridge, with warm gold accents.
 */
@Composable
fun SettingsScreen(
    settings: SoundboxSettings,
    availableFolders: List<FolderFilterOption>,
    sleepTimerStateFlow: StateFlow<SleepTimerState>,
    equalizerActive: Boolean,
    themeMode: AppThemeMode,
    onBack: () -> Unit,
    onCrossfadeEnabledChange: (Boolean) -> Unit,
    onCrossfadeDurationChange: (Int) -> Unit,
    onSkipSilenceChange: (Boolean) -> Unit,
    onPlaybackSpeedChange: (Float) -> Unit,
    onLockScreenControlsChange: (Boolean) -> Unit,
    onTtPodLockScreenChange: (Boolean) -> Unit,
    onPreviewLockScreenPlayer: () -> Unit,
    onDontAllowDuplicatesChange: (Boolean) -> Unit,
    onMinDurationFilterChange: (Int) -> Unit,
    onFolderExcludedChange: (String, Boolean) -> Unit,
    onResetSongFilter: () -> Unit,
    onTabVisibilityChange: (SamsungMusicTab, Boolean) -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenThemePicker: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var canShowOverLockScreen by remember {
        mutableStateOf(LockScreenPlayerActivity.canLaunchOverLockScreenReliably(context))
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canShowOverLockScreen = LockScreenPlayerActivity.canLaunchOverLockScreenReliably(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var manageTabsExpanded by remember { mutableStateOf(false) }
    var songFilterExpanded by remember { mutableStateOf(false) }

    val visibleTabCount = remember(settings.hiddenTabs) {
        SamsungMusicTab.entries.count { it.name !in settings.hiddenTabs }
    }
    val songFilterSummary = remember(settings.minDurationFilterSec, settings.excludedFolders) {
        val parts = buildList {
            if (settings.minDurationFilterSec > 0) {
                val durLabel = if (settings.minDurationFilterSec >= 120 && settings.minDurationFilterSec % 60 == 0) {
                    "Min ${settings.minDurationFilterSec / 60} min"
                } else {
                    "Min ${settings.minDurationFilterSec}s"
                }
                add(durLabel)
            }
            val hiddenCount = settings.excludedFolders.size
            if (hiddenCount > 0) {
                add("$hiddenCount folder${if (hiddenCount == 1) "" else "s"} hidden")
            }
        }
        if (parts.isEmpty()) "Off • Showing all local tracks" else parts.joinToString(" • ")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("settings_screen")
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("settings_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = stringResource(R.string.settings_title),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Section 1: Playback
            item(key = "section_playback", contentType = "settings_section") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsSectionHeader("Playback")
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(SettingsCardShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        // Crossfade between tracks toggle + duration slider (0-12s)
                        SettingsSwitchRow(
                            title = stringResource(R.string.setting_crossfade),
                            subtitle = if (settings.effectiveCrossfadeSec > 0) {
                                "Smoothly fade tracks over ${settings.effectiveCrossfadeSec}s"
                            } else {
                                "Off"
                            },
                            checked = settings.crossfadeEnabled && settings.crossfadeDurationSec > 0,
                            onCheckedChange = { enabled ->
                                if (enabled && settings.crossfadeDurationSec == 0) {
                                    onCrossfadeDurationChange(5)
                                }
                                onCrossfadeEnabledChange(enabled)
                            },
                            switchTestTag = "settings_crossfade_switch"
                        )
                        AnimatedVisibility(visible = settings.crossfadeEnabled) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 18.dp, end = 18.dp, bottom = 12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Fade duration",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (settings.crossfadeDurationSec == 0) "Off" else "${settings.crossfadeDurationSec} s",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Slider(
                                    value = settings.crossfadeDurationSec.toFloat(),
                                    onValueChange = { raw ->
                                        onCrossfadeDurationChange(raw.roundToInt())
                                    },
                                    valueRange = 0f..12f,
                                    steps = 11,
                                    colors = SliderDefaults.colors(
                                        thumbColor = MaterialTheme.colorScheme.primary,
                                        activeTrackColor = MaterialTheme.colorScheme.primary,
                                        inactiveTrackColor = MaterialTheme.colorScheme.outline
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_crossfade_slider")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("0s", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("6s", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("12s", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        SettingsDivider()

                        // Skip silence between tracks
                        SettingsSwitchRow(
                            title = stringResource(R.string.setting_skip_silence),
                            subtitle = "Automatically skip silent gaps in audio tracks",
                            checked = settings.skipSilenceEnabled,
                            onCheckedChange = onSkipSilenceChange,
                            switchTestTag = "settings_skip_silence_switch"
                        )

                        SettingsDivider()

                        // Play speed slider (isolated so slider drags don't recompose other settings sections)
                        PlaySpeedSettingRow(
                            savedSpeed = settings.playbackSpeed,
                            onPlaybackSpeedChange = onPlaybackSpeedChange
                        )

                        SettingsDivider()

                        // Sleep timer (isolated so 1-second ticks only recompose this row)
                        SleepTimerSettingsRow(
                            sleepTimerStateFlow = sleepTimerStateFlow,
                            onOpenSleepTimer = onOpenSleepTimer
                        )

                        SettingsDivider()

                        // Sound quality and effects
                        SettingsNavigationRow(
                            title = stringResource(R.string.sound_quality_effects),
                            value = if (equalizerActive) "Equalizer active" else "Normal",
                            highlightValue = equalizerActive,
                            onClick = onOpenEqualizer,
                            modifier = Modifier.testTag("settings_equalizer_row")
                        )
                    }
                }
            }

            // Section 2: Queue & Lock screen
            item(key = "section_queue_lockscreen", contentType = "settings_section") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsSectionHeader("Queue & Lock screen")
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(SettingsCardShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        SettingsSwitchRow(
                            title = stringResource(R.string.setting_lock_screen),
                            subtitle = "Allow playback controls from lock screen and media shade",
                            checked = settings.lockScreenControlsEnabled,
                            onCheckedChange = onLockScreenControlsChange,
                            switchTestTag = "settings_lock_screen_switch"
                        )
                        SettingsDivider()
                        SettingsSwitchRow(
                            title = stringResource(R.string.setting_ttpod_lock_screen),
                            subtitle = "Gold 4-way circular control ring on lock screen while playing",
                            checked = settings.ttPodLockScreenEnabled,
                            onCheckedChange = onTtPodLockScreenChange,
                            switchTestTag = "settings_ttpod_lock_screen_switch"
                        )
                        AnimatedVisibility(visible = settings.ttPodLockScreenEnabled) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                SettingsDivider()
                                SettingsNavigationRow(
                                    title = stringResource(R.string.setting_ttpod_lock_screen_preview),
                                    value = "Test 4-way circular lock screen hub now",
                                    highlightValue = true,
                                    onClick = onPreviewLockScreenPlayer,
                                    modifier = Modifier.testTag("settings_ttpod_lock_screen_preview")
                                )
                                SettingsDivider()
                                SettingsNavigationRow(
                                    title = stringResource(R.string.setting_ttpod_overlay_permission),
                                    value = if (canShowOverLockScreen) {
                                        "Allowed • Opens every time screen wakes"
                                    } else {
                                        "Tap to allow 'Display over other apps' on Android 10+"
                                    },
                                    highlightValue = !canShowOverLockScreen,
                                    onClick = { LockScreenPlayerActivity.openOverlayPermissionSettings(context) },
                                    modifier = Modifier.testTag("settings_ttpod_overlay_permission")
                                )
                                SettingsDivider()
                                SettingsNavigationRow(
                                    title = stringResource(R.string.setting_ttpod_oem_lock_permission),
                                    value = "Allow 'Show on lock screen' & background pop-ups",
                                    highlightValue = false,
                                    onClick = { LockScreenPlayerActivity.openLockScreenPermissionSettings(context) },
                                    modifier = Modifier.testTag("settings_ttpod_oem_lock_permission")
                                )
                            }
                        }
                        SettingsDivider()
                        SettingsSwitchRow(
                            title = stringResource(R.string.setting_no_duplicates),
                            subtitle = "Avoid duplicate songs in the playback queue and playlists",
                            checked = settings.dontAllowDuplicateSongs,
                            onCheckedChange = onDontAllowDuplicatesChange,
                            switchTestTag = "settings_no_duplicates_switch"
                        )
                    }
                }
            }

            // Section 3: Library, Song Filter & Display
            item(key = "section_general", contentType = "settings_section") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsSectionHeader("Library & Display")
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(SettingsCardShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        // Song filter expandable block (min duration & folder visibility)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { songFilterExpanded = !songFilterExpanded }
                                .padding(horizontal = 18.dp, vertical = 16.dp)
                                .testTag("settings_song_filter_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.setting_song_filter),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = songFilterSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (settings.hasActiveSongFilter) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            Icon(
                                imageVector = if (songFilterExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        AnimatedVisibility(visible = songFilterExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                            ) {
                                SettingsDivider()
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp, vertical = 12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = stringResource(R.string.song_filter_min_duration),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (settings.hasActiveSongFilter) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                                    .clickable(onClick = onResetSongFilter)
                                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                                    .testTag("settings_song_filter_reset")
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.song_filter_reset),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    val durationOptions = remember {
                                        listOf(0 to "Off", 30 to "30s", 60 to "60s", 120 to "2 min")
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        durationOptions.forEach { (sec, label) ->
                                            val selected = settings.minDurationFilterSec == sec
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(
                                                        if (selected) {
                                                            MaterialTheme.colorScheme.primaryContainer
                                                        } else {
                                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                                        }
                                                    )
                                                    .border(
                                                        BorderStroke(
                                                            width = if (selected) 1.dp else 0.5.dp,
                                                            color = if (selected) {
                                                                MaterialTheme.colorScheme.primary
                                                            } else {
                                                                MaterialTheme.colorScheme.outline
                                                            }
                                                        ),
                                                        shape = RoundedCornerShape(14.dp)
                                                    )
                                                    .clickable { onMinDurationFilterChange(sec) }
                                                    .testTag("song_filter_duration_$sec"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                    color = if (selected) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                if (availableFolders.isNotEmpty()) {
                                    SettingsDivider()
                                    Text(
                                        text = "Included folders",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 4.dp)
                                    )
                                    availableFolders.forEach { folder ->
                                        val isIncluded = folder.folderPath !in settings.excludedFolders
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onFolderExcludedChange(folder.folderPath, isIncluded) }
                                                .padding(start = 24.dp, end = 18.dp, top = 8.dp, bottom = 8.dp)
                                                .testTag("song_filter_folder_${folder.folderName.lowercase()}"),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = folder.folderName,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = if (isIncluded) {
                                                        MaterialTheme.colorScheme.onSurface
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${folder.trackCount} track${if (folder.trackCount == 1) "" else "s"} • ${folder.folderPath}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Switch(
                                                checked = isIncluded,
                                                onCheckedChange = { include ->
                                                    onFolderExcludedChange(folder.folderPath, !include)
                                                },
                                                colors = oneUiSwitchColors()
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        SettingsDivider()

                        // Manage tabs expandable block
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { manageTabsExpanded = !manageTabsExpanded }
                                .padding(horizontal = 18.dp, vertical = 16.dp)
                                .testTag("settings_manage_tabs_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.setting_manage_tabs),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "$visibleTabCount of ${SamsungMusicTab.entries.size} tabs visible",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Icon(
                                imageVector = if (manageTabsExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        AnimatedVisibility(visible = manageTabsExpanded) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                SamsungMusicTab.entries.forEach { tab ->
                                    SettingsDivider()
                                    val isVisible = tab.name !in settings.hiddenTabs
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onTabVisibilityChange(tab, !isVisible) }
                                            .padding(start = 28.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = tab.label,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Switch(
                                            checked = isVisible,
                                            onCheckedChange = { onTabVisibilityChange(tab, it) },
                                            colors = oneUiSwitchColors(),
                                            modifier = Modifier.testTag("manage_tab_switch_${tab.name.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }

                        SettingsDivider()

                        SettingsNavigationRow(
                            title = stringResource(R.string.theme_title),
                            value = themeMode.label,
                            highlightValue = false,
                            onClick = onOpenThemePicker,
                            modifier = Modifier.testTag("settings_theme_row")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaySpeedSettingRow(
    savedSpeed: Float,
    onPlaybackSpeedChange: (Float) -> Unit
) {
    var speedSliderValue by remember(savedSpeed) { mutableFloatStateOf(savedSpeed) }
    val formattedSpeed = remember(speedSliderValue) {
        String.format(Locale.US, "%.2fx", speedSliderValue)
            .removeSuffix("0")
            .replace(".x", ".0x")
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Play speed",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = formattedSpeed,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (abs(speedSliderValue - 1.0f) > 0.02f) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .clickable {
                            speedSliderValue = 1.0f
                            onPlaybackSpeedChange(1.0f)
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("settings_speed_reset")
                ) {
                    Text(
                        text = "Reset 1.0x",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Slider(
            value = speedSliderValue,
            onValueChange = { raw ->
                val snapped = ((raw * 20f).roundToInt() / 20f).coerceIn(0.5f, 2.0f)
                speedSliderValue = snapped
            },
            onValueChangeFinished = {
                onPlaybackSpeedChange(speedSliderValue)
            },
            valueRange = 0.5f..2.0f,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_play_speed_slider")
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("0.5x", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("1.0x", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("2.0x", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SleepTimerSettingsRow(
    sleepTimerStateFlow: StateFlow<SleepTimerState>,
    onOpenSleepTimer: () -> Unit
) {
    val sleepTimerState by sleepTimerStateFlow.collectAsStateWithLifecycle()
    val remaining = sleepTimerState.remainingMs
    val sleepTimerLabel = when {
        sleepTimerState.stopAfterCurrentTrack -> "End of current track"
        remaining != null -> "Active (${formatDuration(remaining)})"
        else -> "Off"
    }
    SettingsNavigationRow(
        title = stringResource(R.string.sleep_timer),
        value = sleepTimerLabel,
        highlightValue = sleepTimerState.isActive,
        onClick = onOpenSleepTimer,
        modifier = Modifier.testTag("settings_sleep_timer_row")
    )
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 12.dp)
    )
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outline,
        thickness = 0.5.dp,
        modifier = Modifier.padding(horizontal = 18.dp)
    )
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTestTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = oneUiSwitchColors(),
            modifier = Modifier.testTag(switchTestTag)
        )
    }
}

@Composable
private fun SettingsNavigationRow(
    title: String,
    value: String,
    highlightValue: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = if (highlightValue) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun oneUiSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
    checkedTrackColor = MaterialTheme.colorScheme.primary,
    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    uncheckedBorderColor = MaterialTheme.colorScheme.outline
)
