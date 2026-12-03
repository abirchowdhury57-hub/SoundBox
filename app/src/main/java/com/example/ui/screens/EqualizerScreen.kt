package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.EqualizerBandState
import com.example.EqualizerUiState
import com.example.R
import kotlin.math.roundToInt

private val EqCardShape = RoundedCornerShape(18.dp)
private val EqChipShape = RoundedCornerShape(12.dp)

/**
 * Samsung Music / One UI Sound Quality & Effects inspired Equalizer interface.
 * Backed by native android.media.audiofx.Equalizer and android.media.audiofx.BassBoost.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EqualizerScreen(
    state: EqualizerUiState,
    onBack: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (String) -> Unit,
    onBandLevelChange: (Int, Int) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onResetFlat: () -> Unit
) {
    BackHandler(onBack = onBack)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("equalizer_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
        ) {
            // Minimal One UI Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("equalizer_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Text(
                        text = "Equalizer",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                TextButton(
                    onClick = onResetFlat,
                    modifier = Modifier.testTag("equalizer_reset_button")
                ) {
                    Text(
                        text = "Reset",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Master Equalizer Toggle Card
                item(key = "eq_master", contentType = "eq_toggle") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(EqCardShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (state.isEnabled) "On" else "Off",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = state.statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = state.isEnabled,
                            onCheckedChange = onToggleEnabled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ),
                            modifier = Modifier.testTag("equalizer_master_switch")
                        )
                    }
                }

                // Presets Card (Samsung One UI neutral chip grid)
                item(key = "eq_presets", contentType = "eq_presets") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(EqCardShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Presets",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            state.presets.forEach { preset ->
                                val selected = state.selectedPreset == preset
                                Box(
                                    modifier = Modifier
                                        .clip(EqChipShape)
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceContainerHigh
                                        )
                                        .border(
                                            width = if (selected) 1.dp else 0.5.dp,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                                            },
                                            shape = EqChipShape
                                        )
                                        .clickable { onSelectPreset(preset) }
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                        .testTag("eq_preset_${preset.lowercase().replace(' ', '_')}")
                                ) {
                                    Text(
                                        text = preset,
                                        style = MaterialTheme.typography.labelLarge,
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
                }

                // 5-Band Vertical Equalizer Faders Card
                item(key = "eq_bands", contentType = "eq_bands") {
                    val contentAlpha = if (state.isEnabled) 1f else 0.5f
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(EqCardShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(horizontal = 16.dp, vertical = 18.dp)
                            .alpha(contentAlpha),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Frequency Bands",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = state.selectedPreset,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(228.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Subtle dB reference scale on the left
                            Column(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .padding(top = 24.dp, bottom = 26.dp),
                                verticalArrangement = Arrangement.SpaceBetween,
                                horizontalAlignment = Alignment.End
                            ) {
                                Text(
                                    text = "+15",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "0 dB",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "-15",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            state.bands.forEach { band ->
                                VerticalBandSlider(
                                    band = band,
                                    enabled = state.isEnabled,
                                    onLevelChange = { newMb -> onBandLevelChange(band.index, newMb) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                            }
                        }
                    }
                }

                // Bass Boost Card (native android.media.audiofx.BassBoost)
                item(key = "eq_bass_boost", contentType = "eq_bass") {
                    BassBoostCard(
                        bassBoostStrength = state.bassBoostStrength,
                        isEnabled = state.isEnabled,
                        onBassBoostChange = onBassBoostChange
                    )
                }
            }
        }
    }
}

@Composable
private fun BassBoostCard(
    bassBoostStrength: Int,
    isEnabled: Boolean,
    onBassBoostChange: (Int) -> Unit
) {
    val bassPercent = ((bassBoostStrength / 1000f) * 100f).roundToInt()
    var isDraggingBass by remember { mutableStateOf(false) }
    var bassDraft by remember(bassBoostStrength) {
        mutableFloatStateOf(bassBoostStrength / 1000f)
    }
    val displayPercent = if (isDraggingBass) (bassDraft * 100f).roundToInt() else bassPercent

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(EqCardShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Bass Boost",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Native low-frequency enhancement",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "$displayPercent%",
                style = MaterialTheme.typography.titleSmall,
                color = if (displayPercent > 0 && isEnabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }

        Slider(
            value = if (isDraggingBass) bassDraft else bassBoostStrength / 1000f,
            onValueChange = { fraction ->
                isDraggingBass = true
                bassDraft = fraction
                onBassBoostChange((fraction * 1000f).roundToInt())
            },
            onValueChangeFinished = {
                isDraggingBass = false
            },
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.onSurface,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("equalizer_bass_boost_slider")
        )

        HorizontalDivider(
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
            thickness = 0.5.dp
        )

        Text(
            text = "Adjustments apply directly to local playback via Android AudioEffect and persist offline.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun VerticalBandSlider(
    band: EqualizerBandState,
    enabled: Boolean,
    onLevelChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val dbValue = (band.levelMb / 100f).roundToInt()
    val dbText = when {
        dbValue > 0 -> "+$dbValue"
        else -> "$dbValue"
    }

    val range = (band.maxLevelMb - band.minLevelMb).coerceAtLeast(1)
    val normalized = ((band.levelMb - band.minLevelMb).toFloat() / range.toFloat()).coerceIn(0f, 1f)

    var trackHeightPx by remember { mutableFloatStateOf(1f) }
    val activeTrackColor = MaterialTheme.colorScheme.primary
    val inactiveTrackColor = MaterialTheme.colorScheme.outline
    val centerLineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
    val thumbHaloColor = MaterialTheme.colorScheme.surfaceContainer
    val thumbColor = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = dbText,
            style = MaterialTheme.typography.labelSmall,
            color = if (dbValue != 0 && enabled) activeTrackColor else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .onSizeChanged { size ->
                    trackHeightPx = size.height.toFloat().coerceAtLeast(1f)
                }
                .pointerInput(band.index, band.minLevelMb, band.maxLevelMb) {
                    detectTapGestures { offset ->
                        val frac = (1f - (offset.y / trackHeightPx)).coerceIn(0f, 1f)
                        val levelMb = (band.minLevelMb + frac * range).roundToInt()
                        onLevelChange(levelMb)
                    }
                }
                .pointerInput(band.index, band.minLevelMb, band.maxLevelMb) {
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                        val frac = (1f - (change.position.y / trackHeightPx)).coerceIn(0f, 1f)
                        val levelMb = (band.minLevelMb + frac * range).roundToInt()
                        onLevelChange(levelMb)
                    }
                }
                .testTag("eq_band_${band.index}"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerX = size.width / 2f
                val padY = 12.dp.toPx()
                val usableHeight = (size.height - padY * 2f).coerceAtLeast(1f)
                val zeroY = padY + usableHeight * 0.5f
                val thumbY = padY + usableHeight * (1f - normalized)

                // Subtle 0 dB hairline reference
                drawLine(
                    color = centerLineColor,
                    start = Offset(centerX - 12.dp.toPx(), zeroY),
                    end = Offset(centerX + 12.dp.toPx(), zeroY),
                    strokeWidth = 1.dp.toPx()
                )

                // Full background rail
                drawLine(
                    color = inactiveTrackColor,
                    start = Offset(centerX, padY),
                    end = Offset(centerX, size.height - padY),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Active segment from 0 dB center to thumb
                drawLine(
                    color = if (enabled) activeTrackColor else inactiveTrackColor,
                    start = Offset(centerX, zeroY),
                    end = Offset(centerX, thumbY),
                    strokeWidth = 3.5.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Minimalist matte circular thumb
                drawCircle(
                    color = thumbHaloColor,
                    radius = 9.dp.toPx(),
                    center = Offset(centerX, thumbY)
                )
                drawCircle(
                    color = thumbColor,
                    radius = 7.dp.toPx(),
                    center = Offset(centerX, thumbY)
                )
            }
        }

        Text(
            text = band.label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
