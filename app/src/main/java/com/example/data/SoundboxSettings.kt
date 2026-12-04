package com.example.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class SoundboxSettings(
    val crossfadeEnabled: Boolean = false,
    val crossfadeDurationSec: Int = 5,
    val skipSilenceEnabled: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val lockScreenControlsEnabled: Boolean = true,
    val ttPodLockScreenEnabled: Boolean = true,
    val dontAllowDuplicateSongs: Boolean = true,
    val hiddenTabs: Set<String> = emptySet(),
    val minDurationFilterSec: Int = 0,
    val excludedFolders: Set<String> = emptySet()
) {
    val effectiveCrossfadeSec: Int
        get() = if (crossfadeEnabled) crossfadeDurationSec.coerceIn(0, 12) else 0

    val hasActiveSongFilter: Boolean
        get() = minDurationFilterSec > 0 || excludedFolders.isNotEmpty()
}

/**
 * Shared local SharedPreferences-backed settings bridge so MusicViewModel, MusicController,
 * and MusicPlaybackService stay synchronized strictly offline.
 */
object PlaybackSettingsBridge {
    private const val PREFS_NAME = "soundbox_settings_prefs"
    private const val KEY_CROSSFADE_ENABLED = "crossfade_enabled"
    private const val KEY_CROSSFADE_SEC = "crossfade_duration_sec"
    private const val KEY_SKIP_SILENCE = "skip_silence_enabled"
    private const val KEY_PLAYBACK_SPEED = "playback_speed"
    private const val KEY_LOCK_SCREEN_CONTROLS = "lock_screen_controls"
    private const val KEY_TTPOD_LOCK_SCREEN = "ttpod_lock_screen_enabled"
    private const val KEY_NO_DUPLICATES = "dont_allow_duplicate_songs"
    private const val KEY_HIDDEN_TABS = "hidden_tabs"
    private const val KEY_MIN_DURATION_FILTER_SEC = "min_duration_filter_sec"
    private const val KEY_EXCLUDED_FOLDERS = "excluded_folders"

    @Volatile
    private var initialized = false

    private val _settings = MutableStateFlow(SoundboxSettings())
    val settings: StateFlow<SoundboxSettings> = _settings.asStateFlow()

    fun initialize(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = prefs(context)
            _settings.value = readFromPrefs(prefs)
            initialized = true
        }
    }

    fun update(context: Context, transform: (SoundboxSettings) -> SoundboxSettings): SoundboxSettings {
        initialize(context)
        val updated = transform(_settings.value).let { raw ->
            raw.copy(
                crossfadeDurationSec = raw.crossfadeDurationSec.coerceIn(0, 12),
                playbackSpeed = raw.playbackSpeed.coerceIn(0.5f, 2.0f),
                minDurationFilterSec = raw.minDurationFilterSec.coerceIn(0, 300)
            )
        }
        _settings.value = updated
        writeToPrefs(prefs(context), updated)
        return updated
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun readFromPrefs(prefs: SharedPreferences): SoundboxSettings {
        val hidden = prefs.getStringSet(KEY_HIDDEN_TABS, emptySet())?.toSet().orEmpty()
        val excluded = prefs.getStringSet(KEY_EXCLUDED_FOLDERS, emptySet())?.toSet().orEmpty()
        return SoundboxSettings(
            crossfadeEnabled = prefs.getBoolean(KEY_CROSSFADE_ENABLED, false),
            crossfadeDurationSec = prefs.getInt(KEY_CROSSFADE_SEC, 5).coerceIn(0, 12),
            skipSilenceEnabled = prefs.getBoolean(KEY_SKIP_SILENCE, false),
            playbackSpeed = prefs.getFloat(KEY_PLAYBACK_SPEED, 1.0f).coerceIn(0.5f, 2.0f),
            lockScreenControlsEnabled = prefs.getBoolean(KEY_LOCK_SCREEN_CONTROLS, true),
            ttPodLockScreenEnabled = prefs.getBoolean(KEY_TTPOD_LOCK_SCREEN, true),
            dontAllowDuplicateSongs = prefs.getBoolean(KEY_NO_DUPLICATES, true),
            hiddenTabs = hidden,
            minDurationFilterSec = prefs.getInt(KEY_MIN_DURATION_FILTER_SEC, 0).coerceIn(0, 300),
            excludedFolders = excluded
        )
    }

    private fun writeToPrefs(prefs: SharedPreferences, settings: SoundboxSettings) {
        prefs.edit()
            .putBoolean(KEY_CROSSFADE_ENABLED, settings.crossfadeEnabled)
            .putInt(KEY_CROSSFADE_SEC, settings.crossfadeDurationSec)
            .putBoolean(KEY_SKIP_SILENCE, settings.skipSilenceEnabled)
            .putFloat(KEY_PLAYBACK_SPEED, settings.playbackSpeed)
            .putBoolean(KEY_LOCK_SCREEN_CONTROLS, settings.lockScreenControlsEnabled)
            .putBoolean(KEY_TTPOD_LOCK_SCREEN, settings.ttPodLockScreenEnabled)
            .putBoolean(KEY_NO_DUPLICATES, settings.dontAllowDuplicateSongs)
            .putStringSet(KEY_HIDDEN_TABS, settings.hiddenTabs.toSet())
            .putInt(KEY_MIN_DURATION_FILTER_SEC, settings.minDurationFilterSec)
            .putStringSet(KEY_EXCLUDED_FOLDERS, settings.excludedFolders.toSet())
            .apply()
    }
}
