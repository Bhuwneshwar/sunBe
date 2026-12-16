package com.sunbe.voice.audio

import com.sunbe.voice.domain.VoiceTemplate
import com.sunbe.voice.domain.model.CommandAction
import com.sunbe.voice.domain.model.SensitivityLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class MfccDtwEngineTest {

    private fun synthChirpPhrase(freqStart: Double, freqEnd: Double, durationSec: Double): ShortArray {
        val sampleRate = 16000
        val count = (sampleRate * durationSec).toInt()
        return ShortArray(count) { i ->
            val t = i.toDouble() / sampleRate
            val frac = i.toDouble() / count
            val f = freqStart + (freqEnd - freqStart) * frac
            val env = sin(PI * frac) // smooth speech-like envelope
            (sin(2.0 * PI * f * t) * 14000.0 * env).toInt().toShort()
        }
    }

    @Test
    fun `matches trained phrase with slightly different speed and rejects distinct phrase`() {
        val engine = MfccDtwEngine()
        val phraseSignal = synthChirpPhrase(300.0, 1400.0, 0.9)
        val templateMfcc = MfccDtwEngine.extractNormalizedMfcc(phraseSignal)
        assertTrue("Expected non-empty MFCC frames", templateMfcc.size >= 15)

        engine.reloadTemplates(
            listOf(
                VoiceTemplate(
                    phraseId = 1L,
                    action = CommandAction.LOCK_SCREEN,
                    phraseText = "Lock my phone",
                    mfccVectors = templateMfcc
                )
            )
        )

        // Same contour spoken ~10% slower should still match
        val queryMatch = synthChirpPhrase(310.0, 1380.0, 1.0)
        val matchResult = engine.processSpeechSegment(queryMatch, SensitivityLevel.MEDIUM)
        assertNotNull("Expected similar phrase contour to match", matchResult)
        assertEquals(CommandAction.LOCK_SCREEN, matchResult?.action)

        // Completely inverted/distinct frequency contour should not match
        val unrelated = synthChirpPhrase(3200.0, 500.0, 0.9)
        val mismatchResult = engine.processSpeechSegment(unrelated, SensitivityLevel.LOW)
        assertNull("Expected distinct contour not to match under LOW sensitivity", mismatchResult)
    }
}
