package com.example

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt

@Immutable
data class EqualizerBandState(
    val index: Int,
    val centerFreqHz: Int,
    val label: String,
    val levelMb: Int,
    val minLevelMb: Int,
    val maxLevelMb: Int
)

@Immutable
data class EqualizerUiState(
    val isEnabled: Boolean = false,
    val isAttached: Boolean = false,
    val isHardwareSupported: Boolean = true,
    val audioSessionId: Int = 0,
    val presets: List<String> = AudioEqualizerManager.DEFAULT_PRESET_NAMES,
    val selectedPreset: String = "Normal",
    val bands: List<EqualizerBandState> = AudioEqualizerManager.defaultBands(),
    val bassBoostStrength: Int = 0, // 0..1000
    val statusMessage: String = "Ready — play a local track to attach audio session"
)

/**
 * Native Android AudioEffect Equalizer & BassBoost controller bound to ExoPlayer's audioSessionId.
 * Strictly offline, persists settings locally in SharedPreferences, and degrades gracefully if an
 * emulator or OEM ROM restricts AudioEffect attachment until playback begins.
 */
object AudioEqualizerManager {

    private const val PREFS_NAME = "acdc_equalizer_prefs"
    private const val KEY_ENABLED = "eq_enabled"
    private const val KEY_PRESET = "eq_preset"
    private const val KEY_BASS_BOOST = "eq_bass_boost"
    private const val KEY_BAND_PREFIX = "eq_band_"

    val DEFAULT_PRESET_NAMES: List<String> = listOf(
        "Normal",
        "Pop",
        "Rock",
        "Jazz",
        "Classic",
        "Bass Boost",
        "Vocal",
        "Custom"
    )

    private val lock = Any()
    private var prefs: SharedPreferences? = null
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var attachedSessionId: Int = 0

    private val _state = MutableStateFlow(EqualizerUiState())
    val state: StateFlow<EqualizerUiState> = _state.asStateFlow()

    fun initialize(context: Context) {
        synchronized(lock) {
            if (prefs != null) return
            val sharedPrefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = sharedPrefs

            val savedEnabled = sharedPrefs.getBoolean(KEY_ENABLED, false)
            val savedPreset = sharedPrefs.getString(KEY_PRESET, "Normal") ?: "Normal"
            val savedBass = sharedPrefs.getInt(KEY_BASS_BOOST, 0).coerceIn(0, 1000)

            val restoredBands = defaultBands().map { band ->
                val level = sharedPrefs.getInt("$KEY_BAND_PREFIX${band.index}", band.levelMb)
                    .coerceIn(band.minLevelMb, band.maxLevelMb)
                band.copy(levelMb = level)
            }

            _state.value = _state.value.copy(
                isEnabled = savedEnabled,
                selectedPreset = savedPreset,
                bassBoostStrength = savedBass,
                bands = restoredBands
            )
        }
    }

    fun attachToAudioSession(context: Context, audioSessionId: Int) {
        initialize(context)
        if (audioSessionId <= 0) return

        synchronized(lock) {
            if (attachedSessionId == audioSessionId && equalizer != null) {
                applyCurrentStateToHardwareLocked()
                return
            }

            releaseHardwareLocked()
            attachedSessionId = audioSessionId

            var eqAttached = false
            var hardwareBands: List<EqualizerBandState>? = null

            runCatching {
                val nativeEq = Equalizer(0, audioSessionId)
                equalizer = nativeEq
                eqAttached = true

                val bandCount = nativeEq.numberOfBands.toInt().coerceAtLeast(1)
                val range = nativeEq.bandLevelRange
                val minMb = range.getOrNull(0)?.toInt() ?: -1500
                val maxMb = range.getOrNull(1)?.toInt() ?: 1500
                val currentLevels = _state.value.bands

                hardwareBands = List(bandCount) { idx ->
                    val freqHz = (nativeEq.getCenterFreq(idx.toShort()) / 1000).coerceAtLeast(20)
                    val savedLevel = currentLevels.getOrNull(idx)?.levelMb
                        ?: prefs?.getInt("$KEY_BAND_PREFIX$idx", 0)
                        ?: 0
                    EqualizerBandState(
                        index = idx,
                        centerFreqHz = freqHz,
                        label = formatFrequencyLabel(freqHz),
                        levelMb = savedLevel.coerceIn(minMb, maxMb),
                        minLevelMb = minMb,
                        maxLevelMb = maxMb
                    )
                }
            }

            runCatching {
                val nativeBass = BassBoost(0, audioSessionId)
                bassBoost = nativeBass
            }

            _state.update { current ->
                current.copy(
                    isAttached = eqAttached,
                    isHardwareSupported = eqAttached,
                    audioSessionId = audioSessionId,
                    bands = hardwareBands ?: current.bands,
                    statusMessage = if (eqAttached) {
                        "Active on audio session #$audioSessionId"
                    } else {
                        "Hardware Equalizer unavailable on this audio output"
                    }
                )
            }

            applyCurrentStateToHardwareLocked()
        }
    }

    fun setEnabled(enabled: Boolean) {
        synchronized(lock) {
            _state.update { it.copy(isEnabled = enabled) }
            prefs?.edit()?.putBoolean(KEY_ENABLED, enabled)?.apply()
            applyCurrentStateToHardwareLocked()
        }
    }

    fun selectPreset(presetName: String) {
        synchronized(lock) {
            val currentBands = _state.value.bands
            val curve = presetCurveFractions(presetName)
            val targetBass = presetBassStrength(presetName)

            val updatedBands = if (curve != null) {
                currentBands.mapIndexed { idx, band ->
                    val fraction = sampleCurve(curve, idx, currentBands.size)
                    val levelMb = if (fraction >= 0f) {
                        (fraction * band.maxLevelMb).roundToInt()
                    } else {
                        (fraction * -band.minLevelMb).roundToInt()
                    }.coerceIn(band.minLevelMb, band.maxLevelMb)
                    band.copy(levelMb = levelMb)
                }
            } else {
                currentBands
            }

            val nextBass = targetBass ?: _state.value.bassBoostStrength
            val shouldEnable = presetName != "Normal" || _state.value.isEnabled

            _state.update {
                it.copy(
                    isEnabled = shouldEnable,
                    selectedPreset = presetName,
                    bands = updatedBands,
                    bassBoostStrength = nextBass
                )
            }
            persistStateLocked()
            applyCurrentStateToHardwareLocked()
        }
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        synchronized(lock) {
            val updated = _state.value.bands.map { band ->
                if (band.index == bandIndex) {
                    band.copy(levelMb = levelMb.coerceIn(band.minLevelMb, band.maxLevelMb))
                } else band
            }
            _state.update {
                it.copy(
                    isEnabled = true,
                    selectedPreset = "Custom",
                    bands = updated
                )
            }
            persistStateLocked()
            applyCurrentStateToHardwareLocked()
        }
    }

    fun setBassBoostStrength(strength: Int) {
        synchronized(lock) {
            val clamped = strength.coerceIn(0, 1000)
            _state.update {
                it.copy(
                    isEnabled = true,
                    bassBoostStrength = clamped,
                    selectedPreset = if (it.selectedPreset == "Normal" && clamped > 0) "Custom" else it.selectedPreset
                )
            }
            persistStateLocked()
            applyCurrentStateToHardwareLocked()
        }
    }

    fun resetToFlat() {
        synchronized(lock) {
            val flatBands = _state.value.bands.map { it.copy(levelMb = 0) }
            _state.update {
                it.copy(
                    selectedPreset = "Normal",
                    bands = flatBands,
                    bassBoostStrength = 0
                )
            }
            persistStateLocked()
            applyCurrentStateToHardwareLocked()
        }
    }

    fun detach() {
        synchronized(lock) {
            releaseHardwareLocked()
            attachedSessionId = 0
            _state.update {
                it.copy(
                    isAttached = false,
                    audioSessionId = 0,
                    statusMessage = "Ready — play a local track to attach audio session"
                )
            }
        }
    }

    private fun applyCurrentStateToHardwareLocked() {
        val snapshot = _state.value
        equalizer?.let { eq ->
            runCatching {
                eq.enabled = snapshot.isEnabled
                if (snapshot.isEnabled) {
                    val nativeBands = eq.numberOfBands.toInt()
                    snapshot.bands.forEach { band ->
                        if (band.index in 0 until nativeBands) {
                            eq.setBandLevel(band.index.toShort(), band.levelMb.toShort())
                        }
                    }
                }
            }
        }
        bassBoost?.let { boost ->
            runCatching {
                val active = snapshot.isEnabled && snapshot.bassBoostStrength > 0
                boost.enabled = active
                if (boost.strengthSupported) {
                    boost.setStrength(if (active) snapshot.bassBoostStrength.toShort() else 0)
                }
            }
        }
    }

    private fun persistStateLocked() {
        val editor = prefs?.edit() ?: return
        val snapshot = _state.value
        editor.putBoolean(KEY_ENABLED, snapshot.isEnabled)
        editor.putString(KEY_PRESET, snapshot.selectedPreset)
        editor.putInt(KEY_BASS_BOOST, snapshot.bassBoostStrength)
        snapshot.bands.forEach { band ->
            editor.putInt("$KEY_BAND_PREFIX${band.index}", band.levelMb)
        }
        editor.apply()
    }

    private fun releaseHardwareLocked() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
    }

    private fun presetCurveFractions(presetName: String): List<Float>? = when (presetName) {
        "Normal" -> listOf(0f, 0f, 0f, 0f, 0f)
        "Pop" -> listOf(-0.08f, 0.18f, 0.30f, 0.16f, -0.06f)
        "Rock" -> listOf(0.38f, 0.22f, -0.08f, 0.24f, 0.36f)
        "Jazz" -> listOf(0.24f, 0.14f, -0.10f, 0.16f, 0.26f)
        "Classic" -> listOf(0.28f, 0.16f, -0.04f, 0.14f, 0.24f)
        "Bass Boost" -> listOf(0.55f, 0.36f, 0.04f, -0.04f, 0.06f)
        "Vocal" -> listOf(-0.18f, 0.08f, 0.36f, 0.28f, 0.04f)
        else -> null
    }

    private fun presetBassStrength(presetName: String): Int? = when (presetName) {
        "Normal" -> 0
        "Pop" -> 180
        "Rock" -> 350
        "Jazz" -> 200
        "Classic" -> 150
        "Bass Boost" -> 700
        "Vocal" -> 0
        else -> null
    }

    private fun sampleCurve(curve: List<Float>, bandIndex: Int, totalBands: Int): Float {
        if (totalBands <= 1) return curve.firstOrNull() ?: 0f
        val pos = bandIndex.toFloat() / (totalBands - 1).toFloat() * (curve.size - 1)
        val low = pos.toInt().coerceIn(0, curve.lastIndex)
        val high = (low + 1).coerceIn(0, curve.lastIndex)
        val frac = pos - low
        return curve[low] + (curve[high] - curve[low]) * frac
    }

    fun formatFrequencyLabel(freqHz: Int): String {
        return if (freqHz >= 1000) {
            val khz = freqHz / 1000f
            if (khz % 1f == 0f) "${khz.toInt()} kHz" else String.format(java.util.Locale.US, "%.1f kHz", khz)
        } else {
            "$freqHz Hz"
        }
    }

    fun defaultBands(): List<EqualizerBandState> = listOf(
        EqualizerBandState(0, 60, "60 Hz", 0, -1500, 1500),
        EqualizerBandState(1, 230, "230 Hz", 0, -1500, 1500),
        EqualizerBandState(2, 910, "910 Hz", 0, -1500, 1500),
        EqualizerBandState(3, 3600, "3.6 kHz", 0, -1500, 1500),
        EqualizerBandState(4, 14000, "14 kHz", 0, -1500, 1500)
    )
}
