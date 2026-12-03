package com.example

import com.example.data.MusicRepository
import com.example.data.QaStatus
import com.example.data.formatDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun durationFormattingHandlesSecondsMinutesHoursAndNegativeValues() {
        assertEquals("0:00", formatDuration(-500L))
        assertEquals("0:00", formatDuration(0L))
        assertEquals("0:09", formatDuration(9_000L))
        assertEquals("3:05", formatDuration(185_000L))
        assertEquals("1:01:05", formatDuration(3_665_000L))
    }

    @Test
    fun defaultPhase1QaChecklistContainsExpectedItems() {
        val items = MusicRepository.defaultPhase1QaItems()
        assertEquals(10, items.size)
        assertTrue(items.all { it.status == QaStatus.UNTESTED.name })
        assertTrue(items.any { it.id == "qa_lock_screen_5min" })
        assertTrue(items.any { it.id == "qa_rapid_skip" })
    }

    @Test
    fun equalizerFrequencyLabelsFormatHzAndKilohertzCleanly() {
        assertEquals("60 Hz", AudioEqualizerManager.formatFrequencyLabel(60))
        assertEquals("230 Hz", AudioEqualizerManager.formatFrequencyLabel(230))
        assertEquals("910 Hz", AudioEqualizerManager.formatFrequencyLabel(910))
        assertEquals("3.6 kHz", AudioEqualizerManager.formatFrequencyLabel(3600))
        assertEquals("14 kHz", AudioEqualizerManager.formatFrequencyLabel(14000))
    }

    @Test
    fun equalizerDefaultBandsProvideFiveBalancedFlatBands() {
        val bands = AudioEqualizerManager.defaultBands()
        assertEquals(5, bands.size)
        assertTrue(bands.all { it.levelMb == 0 })
        assertEquals("60 Hz", bands.first().label)
        assertEquals("14 kHz", bands.last().label)
    }

    @Test
    fun equalizerPresetsApplyBassBoostAndRockCurves() {
        AudioEqualizerManager.selectPreset("Bass Boost")
        val bassState = AudioEqualizerManager.state.value
        assertEquals("Bass Boost", bassState.selectedPreset)
        assertTrue(bassState.isEnabled)
        assertTrue(bassState.bands.first().levelMb > 0)
        assertTrue(bassState.bassBoostStrength >= 500)

        AudioEqualizerManager.selectPreset("Rock")
        val rockState = AudioEqualizerManager.state.value
        assertEquals("Rock", rockState.selectedPreset)
        assertTrue(rockState.bands.first().levelMb > 0)
        assertTrue(rockState.bands.last().levelMb > 0)

        AudioEqualizerManager.resetToFlat()
        val flatState = AudioEqualizerManager.state.value
        assertEquals("Normal", flatState.selectedPreset)
        assertTrue(flatState.bands.all { it.levelMb == 0 })
        assertEquals(0, flatState.bassBoostStrength)
    }
}
