package com.sunbe.voice.audio

import com.sunbe.voice.domain.HotwordEngine
import com.sunbe.voice.domain.VoiceTemplate
import com.sunbe.voice.domain.model.MatchResult
import com.sunbe.voice.domain.model.SensitivityLevel
import com.sunbe.voice.domain.model.TriggerSource
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure on-device MFCC + Sakoe-Chiba Banded DTW voice phrase matcher.
 *
 * Designed for custom user-trained natural language phrases in any language (EN, HI, etc.)
 * with zero cloud calls, zero native binary dependencies, and ~2-5ms inference per utterance.
 */
class MfccDtwEngine : HotwordEngine {

    override val engineName: String = "sunBe On-Device MFCC-DTW"

    private val templatesRef = AtomicReference<List<VoiceTemplate>>(emptyList())

    override fun reloadTemplates(templates: List<VoiceTemplate>) {
        templatesRef.set(templates)
    }

    override fun processSpeechSegment(
        pcm16k: ShortArray,
        sensitivity: SensitivityLevel
    ): MatchResult? {
        val templates = templatesRef.get()
        if (templates.isEmpty() || pcm16k.size < MIN_UTTERANCE_SAMPLES) return null

        val startNs = System.nanoTime()
        val queryVectors = extractNormalizedMfcc(pcm16k)
        if (queryVectors.size < MIN_FRAMES) return null

        var bestTemplate: VoiceTemplate? = null
        var bestDistance = Float.MAX_VALUE

        for (template in templates) {
            val refVectors = template.mfccVectors
            if (refVectors.isEmpty()) continue

            val lengthRatio = queryVectors.size.toFloat() / refVectors.size.toFloat()
            if (lengthRatio < 0.55f || lengthRatio > 1.85f) continue

            val dist = bandedDtwDistance(queryVectors, refVectors)
            if (dist < bestDistance) {
                bestDistance = dist
                bestTemplate = template
            }
        }

        val threshold = bestTemplate?.customThreshold ?: sensitivity.dtwMaxCost
        if (bestTemplate != null && bestDistance <= threshold) {
            val latencyMs = (System.nanoTime() - startNs) / 1_000_000L
            val confidence = (1f - (bestDistance / (threshold * 1.4f))).coerceIn(0.5f, 0.99f)
            return MatchResult(
                action = bestTemplate.action,
                source = TriggerSource.VOICE_MFCC,
                matchedPhrase = bestTemplate.phraseText,
                confidence = confidence,
                latencyMs = latencyMs
            )
        }
        return null
    }

    companion object {
        const val SAMPLE_RATE = 16000
        private const val FFT_SIZE = 512
        private const val FRAME_LEN = 400 // 25ms
        private const val FRAME_STEP = 320 // 20ms (keeps DTW compact & fast)
        private const val NUM_MEL_FILTERS = 26
        private const val NUM_MFCC = 13
        private const val MIN_UTTERANCE_SAMPLES = 4000 // 250ms
        private const val MIN_FRAMES = 10

        private val hammingWindow = FloatArray(FRAME_LEN) { i ->
            (0.54 - 0.46 * cos(2.0 * PI * i / (FRAME_LEN - 1))).toFloat()
        }

        private val melFilterBank: Array<FloatArray> by lazy { buildMelFilterBank() }
        private val dctMatrix: Array<FloatArray> by lazy { buildDctMatrix() }
        private val cosTable: FloatArray by lazy {
            FloatArray(FFT_SIZE / 2) { i -> cos(2.0 * PI * i / FFT_SIZE).toFloat() }
        }
        private val sinTable: FloatArray by lazy {
            FloatArray(FFT_SIZE / 2) { i -> sin(2.0 * PI * i / FFT_SIZE).toFloat() }
        }

        fun trimSilence(pcm: ShortArray): ShortArray {
            if (pcm.isEmpty()) return pcm
            var maxAmp = 0
            for (s in pcm) {
                val a = abs(s.toInt())
                if (a > maxAmp) maxAmp = a
            }
            if (maxAmp < 350) return ShortArray(0)
            val gate = (maxAmp * 0.10f).toInt().coerceAtLeast(220)
            var start = 0
            while (start < pcm.size && abs(pcm[start].toInt()) < gate) start++
            var end = pcm.size - 1
            while (end > start && abs(pcm[end].toInt()) < gate) end--
            val pad = 800 // 50ms context
            val safeStart = (start - pad).coerceAtLeast(0)
            val safeEnd = (end + pad).coerceAtMost(pcm.size - 1)
            return if (safeEnd <= safeStart) ShortArray(0) else pcm.copyOfRange(safeStart, safeEnd + 1)
        }

        fun extractNormalizedMfcc(rawPcm: ShortArray): List<FloatArray> {
            val pcm = trimSilence(rawPcm)
            if (pcm.size < FRAME_LEN) return emptyList()

            // Pre-emphasis filter: y[n] = x[n] - 0.97 * x[n-1]
            val emphasized = FloatArray(pcm.size)
            emphasized[0] = pcm[0] / 32768f
            for (i in 1 until pcm.size) {
                emphasized[i] = (pcm[i] - 0.97f * pcm[i - 1]) / 32768f
            }

            val frames = ArrayList<FloatArray>((emphasized.size / FRAME_STEP) + 1)
            val re = FloatArray(FFT_SIZE)
            val im = FloatArray(FFT_SIZE)
            val powerSpec = FloatArray(FFT_SIZE / 2 + 1)
            val melEnergies = FloatArray(NUM_MEL_FILTERS)

            var offset = 0
            while (offset + FRAME_LEN <= emphasized.size && frames.size < 160) {
                re.fill(0f)
                im.fill(0f)
                for (i in 0 until FRAME_LEN) {
                    re[i] = emphasized[offset + i] * hammingWindow[i]
                }

                fftRadix2(re, im)

                for (k in 0..FFT_SIZE / 2) {
                    powerSpec[k] = (re[k] * re[k] + im[k] * im[k]) / FFT_SIZE
                }

                for (m in 0 until NUM_MEL_FILTERS) {
                    var sum = 1e-10f
                    val filter = melFilterBank[m]
                    for (k in filter.indices) {
                        sum += powerSpec[k] * filter[k]
                    }
                    melEnergies[m] = ln(sum)
                }

                val mfcc = FloatArray(NUM_MFCC)
                for (c in 0 until NUM_MFCC) {
                    var sum = 0f
                    val row = dctMatrix[c]
                    for (m in 0 until NUM_MEL_FILTERS) {
                        sum += melEnergies[m] * row[m]
                    }
                    mfcc[c] = sum
                }
                frames.add(mfcc)
                offset += FRAME_STEP
            }

            if (frames.isEmpty()) return emptyList()

            // Cepstral Mean & Variance Normalization (CMVN) for channel/volume invariance
            val mean = FloatArray(NUM_MFCC)
            val std = FloatArray(NUM_MFCC)
            for (f in frames) {
                for (c in 0 until NUM_MFCC) mean[c] += f[c]
            }
            for (c in 0 until NUM_MFCC) mean[c] /= frames.size

            for (f in frames) {
                for (c in 0 until NUM_MFCC) {
                    val d = f[c] - mean[c]
                    std[c] += d * d
                }
            }
            for (c in 0 until NUM_MFCC) {
                std[c] = sqrt(std[c] / frames.size).coerceAtLeast(1e-4f)
            }

            for (f in frames) {
                for (c in 0 until NUM_MFCC) {
                    f[c] = (f[c] - mean[c]) / std[c]
                }
            }
            return frames
        }

        /**
         * Combines multiple recordings of the same phrase into a single centroid template
         * by picking the medoid recording (closest to all others) for high reliability.
         */
        fun selectBestTemplate(recordings: List<List<FloatArray>>): List<FloatArray> {
            val valid = recordings.filter { it.size >= MIN_FRAMES }
            if (valid.isEmpty()) return emptyList()
            if (valid.size == 1) return valid.first()

            var bestIdx = 0
            var bestTotalDist = Float.MAX_VALUE
            for (i in valid.indices) {
                var sum = 0f
                for (j in valid.indices) {
                    if (i != j) sum += bandedDtwDistance(valid[i], valid[j])
                }
                if (sum < bestTotalDist) {
                    bestTotalDist = sum
                    bestIdx = i
                }
            }
            return valid[bestIdx]
        }

        fun bandedDtwDistance(seqA: List<FloatArray>, seqB: List<FloatArray>): Float {
            val n = seqA.size
            val m = seqB.size
            if (n == 0 || m == 0) return Float.MAX_VALUE

            val band = max(abs(n - m), max(n, m) / 3) + 2
            var prev = FloatArray(m + 1) { Float.POSITIVE_INFINITY }
            var curr = FloatArray(m + 1) { Float.POSITIVE_INFINITY }
            prev[0] = 0f

            for (i in 1..n) {
                curr.fill(Float.POSITIVE_INFINITY)
                val center = (i * m) / n
                val jStart = max(1, center - band)
                val jEnd = min(m, center + band)
                val vecA = seqA[i - 1]

                for (j in jStart..jEnd) {
                    val cost = cosineDistance(vecA, seqB[j - 1])
                    val minPrev = min(prev[j], min(curr[j - 1], prev[j - 1]))
                    if (minPrev < Float.POSITIVE_INFINITY) {
                        curr[j] = cost + minPrev
                    }
                }
                val tmp = prev
                prev = curr
                curr = tmp
            }

            val total = prev[m]
            return if (total.isInfinite()) Float.MAX_VALUE else total / (n + m)
        }

        private fun cosineDistance(a: FloatArray, b: FloatArray): Float {
            var dot = 0f
            var normA = 0f
            var normB = 0f
            val len = min(a.size, b.size)
            for (i in 0 until len) {
                dot += a[i] * b[i]
                normA += a[i] * a[i]
                normB += b[i] * b[i]
            }
            val denom = sqrt(normA) * sqrt(normB)
            return if (denom < 1e-6f) 1f else (1f - (dot / denom)).coerceIn(0f, 2f)
        }

        private fun fftRadix2(re: FloatArray, im: FloatArray) {
            val n = re.size
            var j = 0
            for (i in 1 until n) {
                var bit = n shr 1
                while (j and bit != 0) {
                    j = j xor bit
                    bit = bit shr 1
                }
                j = j xor bit
                if (i < j) {
                    val tr = re[i]; re[i] = re[j]; re[j] = tr
                    val ti = im[i]; im[i] = im[j]; im[j] = ti
                }
            }

            var len = 2
            while (len <= n) {
                val half = len shr 1
                val step = n / len
                var i = 0
                while (i < n) {
                    var tableIdx = 0
                    for (k in 0 until half) {
                        val c = cosTable[tableIdx]
                        val s = -sinTable[tableIdx]
                        val idx = i + k + half
                        val tRe = re[idx] * c - im[idx] * s
                        val tIm = re[idx] * s + im[idx] * c
                        re[idx] = re[i + k] - tRe
                        im[idx] = im[i + k] - tIm
                        re[i + k] += tRe
                        im[i + k] += tIm
                        tableIdx += step
                    }
                    i += len
                }
                len = len shl 1
            }
        }

        private fun hzToMel(hz: Double): Double = 2595.0 * log10(1.0 + hz / 700.0)
        private fun melToHz(mel: Double): Double = 700.0 * (10.0.pow(mel / 2595.0) - 1.0)

        private fun buildMelFilterBank(): Array<FloatArray> {
            val lowMel = hzToMel(100.0)
            val highMel = hzToMel(7600.0)
            val melPoints = DoubleArray(NUM_MEL_FILTERS + 2) { i ->
                lowMel + i * (highMel - lowMel) / (NUM_MEL_FILTERS + 1)
            }
            val bins = IntArray(NUM_MEL_FILTERS + 2) { i ->
                ((FFT_SIZE + 1) * melToHz(melPoints[i]) / SAMPLE_RATE).toInt().coerceIn(0, FFT_SIZE / 2)
            }
            return Array(NUM_MEL_FILTERS) { m ->
                val filter = FloatArray(FFT_SIZE / 2 + 1)
                val left = bins[m]
                val center = bins[m + 1]
                val right = bins[m + 2]
                if (center > left) {
                    for (k in left until center) {
                        filter[k] = (k - left).toFloat() / (center - left)
                    }
                }
                if (right > center) {
                    for (k in center..right) {
                        filter[k] = (right - k).toFloat() / (right - center)
                    }
                }
                filter
            }
        }

        private fun buildDctMatrix(): Array<FloatArray> {
            val scale = sqrt(2.0 / NUM_MEL_FILTERS).toFloat()
            return Array(NUM_MFCC) { c ->
                val coeffIndex = c + 1 // skip c0
                FloatArray(NUM_MEL_FILTERS) { m ->
                    scale * cos(PI * coeffIndex * (m + 0.5) / NUM_MEL_FILTERS).toFloat()
                }
            }
        }
    }
}
