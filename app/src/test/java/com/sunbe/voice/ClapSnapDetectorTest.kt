package com.sunbe.voice.audio

import com.sunbe.voice.domain.model.SensitivityLevel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class ClapSnapDetectorTest {

    private fun makeClapFrame(): ShortArray {
        // Sharp high-frequency transient spike in first 60 samples, then quiet tail
        return ShortArray(320) { i ->
            when {
                i in 10..24 -> if (i % 2 == 0) 24000 else -22000
                i in 25..45 -> if (i % 2 == 0) 8000 else -7000
                else -> 50
            }
        }
    }

    private fun makeQuietFrame(): ShortArray = ShortArray(320) { 40 }

    private fun makeSustainedSpeechVowelFrame(): ShortArray {
        // Smooth 220Hz vowel wave -> low crest factor, low high-freq ratio
        return ShortArray(320) { i ->
            (sin(2.0 * PI * 220.0 * i / 16000.0) * 14000.0).toInt().toShort()
        }
    }

    @Test
    fun `detects double clap with rapid decay and rejects sustained speech`() {
        var fakeTimeMs = 1000L
        val detector = ClapSnapDetector(clockMs = { fakeTimeMs })

        // First clap at t=1000ms followed by decay at t=1040ms
        assertFalse(detector.processFrame(makeClapFrame(), 16000, SensitivityLevel.MEDIUM))
        fakeTimeMs = 1040L
        assertFalse(detector.processFrame(makeQuietFrame(), 16000, SensitivityLevel.MEDIUM))

        // Second clap at t=1400ms (400ms later) followed by decay at t=1440ms -> triggers!
        fakeTimeMs = 1400L
        assertFalse(detector.processFrame(makeClapFrame(), 16000, SensitivityLevel.MEDIUM))
        fakeTimeMs = 1440L
        assertTrue(detector.processFrame(makeQuietFrame(), 16000, SensitivityLevel.MEDIUM))

        // Sustained vowel speech after cooldown should never trigger
        fakeTimeMs = 4000L
        repeat(20) {
            fakeTimeMs += 20L
            assertFalse(detector.processFrame(makeSustainedSpeechVowelFrame(), 16000, SensitivityLevel.HIGH))
        }
    }
}
