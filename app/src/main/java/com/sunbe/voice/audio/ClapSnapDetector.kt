package com.sunbe.voice.audio

import com.sunbe.voice.domain.ClapDetector
import com.sunbe.voice.domain.model.SensitivityLevel
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Real-time DSP clap and finger-snap detector.
 *
 * Uses three orthogonal acoustic checks to reject speech and ambient noise:
 * 1. Amplitude & Crest Factor (peak / RMS): impulses are spiky; speech vowels are sustained.
 * 2. High-Frequency Ratio (first-difference energy / total L1 energy): rejects low thuds.
 * 3. Post-impulse decay + Double-Clap cadence window (160ms..950ms).
 */
class ClapSnapDetector(
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : ClapDetector {

    private var firstClapAtMs: Long = 0L
    private var pendingDecayCheckAtMs: Long = 0L
    private var pendingImpulseRms: Float = 0f
    private var confirmedFirstClapAtMs: Long = 0L
    private var cooldownUntilMs: Long = 0L

    override fun processFrame(
        pcmFrame: ShortArray,
        sampleRate: Int,
        sensitivity: SensitivityLevel
    ): Boolean {
        if (pcmFrame.isEmpty()) return false
        val now = clockMs()
        if (now < cooldownUntilMs) return false

        var sumSq = 0.0
        var peakAbs = 0
        var absSum = 0.0
        var diffSum = 0.0
        var prev = pcmFrame[0].toInt()

        for (i in pcmFrame.indices) {
            val s = pcmFrame[i].toInt()
            val a = abs(s)
            if (a > peakAbs) peakAbs = a
            sumSq += s.toDouble() * s.toDouble()
            absSum += a
            if (i > 0) {
                diffSum += abs(s - prev)
                prev = s
            }
        }

        val rmsNorm = (sqrt(sumSq / pcmFrame.size) / 32768.0).toFloat()
        val peakNorm = peakAbs / 32768f
        val crestFactor = peakNorm / (rmsNorm + 1e-5f)
        val highFreqRatio = if (absSum > 1.0) (diffSum / absSum).toFloat() else 0f

        // Check decay of a prior candidate impulse (rejects sustained loud speech/music)
        if (pendingDecayCheckAtMs > 0L) {
            if (now - pendingDecayCheckAtMs <= 160L) {
                if (rmsNorm < pendingImpulseRms * 0.45f) {
                    // Impulse decayed rapidly -> confirmed genuine transient!
                    pendingDecayCheckAtMs = 0L
                    val elapsedSinceFirst = now - confirmedFirstClapAtMs
                    if (confirmedFirstClapAtMs > 0L && elapsedSinceFirst in 160L..950L) {
                        reset()
                        cooldownUntilMs = now + 1500L
                        return true
                    } else {
                        confirmedFirstClapAtMs = now
                    }
                }
            } else {
                // Did not decay quickly enough -> likely speech or continuous noise
                pendingDecayCheckAtMs = 0L
            }
        }

        // Expire stale first clap
        if (confirmedFirstClapAtMs > 0L && now - confirmedFirstClapAtMs > 950L) {
            confirmedFirstClapAtMs = 0L
        }

        val isSharpImpulse =
            peakNorm >= sensitivity.clapMinPeakNorm &&
                crestFactor >= sensitivity.clapCrestFactor &&
                highFreqRatio >= 0.42f

        if (isSharpImpulse && pendingDecayCheckAtMs == 0L) {
            // Avoid double-counting the same clap tail within 90ms
            if (now - firstClapAtMs > 90L) {
                firstClapAtMs = now
                pendingDecayCheckAtMs = now
                pendingImpulseRms = rmsNorm.coerceAtLeast(0.02f)
            }
        }

        return false
    }

    override fun reset() {
        firstClapAtMs = 0L
        pendingDecayCheckAtMs = 0L
        pendingImpulseRms = 0f
        confirmedFirstClapAtMs = 0L
    }
}
