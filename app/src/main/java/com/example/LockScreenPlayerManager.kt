package com.example

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.example.data.PlaybackSettingsBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Lifecycle-safe coordinator that listens for ACTION_SCREEN_OFF strictly while
 * MusicPlaybackService is alive and the "TTPod Lock Screen Player" setting is enabled.
 * Holds only applicationContext and always unregisters its receiver on disable or service destroy.
 */
object LockScreenPlayerManager {
    private val lock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var appContext: Context? = null
    private var isPlayingProvider: (() -> Boolean)? = null
    private var settingsObserverJob: Job? = null
    private var screenOffReceiver: BroadcastReceiver? = null
    private var lastLaunchElapsedMs: Long = 0L

    fun attach(context: Context, isPlaying: () -> Boolean) {
        val applicationContext = context.applicationContext
        synchronized(lock) {
            appContext = applicationContext
            isPlayingProvider = isPlaying
            PlaybackSettingsBridge.initialize(applicationContext)

            if (PlaybackSettingsBridge.settings.value.ttPodLockScreenEnabled) {
                registerReceiverLocked(applicationContext)
            } else {
                unregisterReceiverLocked()
            }

            if (settingsObserverJob?.isActive != true) {
                settingsObserverJob = scope.launch {
                    PlaybackSettingsBridge.settings
                        .map { it.ttPodLockScreenEnabled }
                        .distinctUntilChanged()
                        .collect { enabled ->
                            synchronized(lock) {
                                val ctx = appContext ?: return@collect
                                if (enabled) {
                                    registerReceiverLocked(ctx)
                                } else {
                                    unregisterReceiverLocked()
                                }
                            }
                        }
                }
            }
        }
    }

    fun detach() {
        synchronized(lock) {
            settingsObserverJob?.cancel()
            settingsObserverJob = null
            unregisterReceiverLocked()
            isPlayingProvider = null
            appContext = null
        }
    }

    private fun registerReceiverLocked(context: Context) {
        if (screenOffReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != Intent.ACTION_SCREEN_OFF) return
                val enabled = PlaybackSettingsBridge.settings.value.ttPodLockScreenEnabled
                val playing = isPlayingProvider?.invoke() == true
                if (!enabled || !playing) return

                val now = SystemClock.elapsedRealtime()
                if (now - lastLaunchElapsedMs < LAUNCH_DEBOUNCE_MS) return
                lastLaunchElapsedMs = now

                val targetCtx = appContext ?: ctx?.applicationContext ?: return
                LockScreenPlayerActivity.launchOverLockScreen(targetCtx)
            }
        }
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        runCatching {
            ContextCompat.registerReceiver(
                context,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            screenOffReceiver = receiver
        }
    }

    private fun unregisterReceiverLocked() {
        val receiver = screenOffReceiver ?: return
        val ctx = appContext
        screenOffReceiver = null
        if (ctx != null) {
            runCatching { ctx.unregisterReceiver(receiver) }
        }
    }

    private const val LAUNCH_DEBOUNCE_MS = 600L
}
