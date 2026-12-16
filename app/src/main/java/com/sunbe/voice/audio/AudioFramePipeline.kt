package com.sunbe.voice.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.sunbe.voice.domain.ClapDetector
import com.sunbe.voice.domain.HotwordEngine
import com.sunbe.voice.domain.model.MatchResult
import com.sunbe.voice.domain.model.SensitivityLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Low-power continuous AudioRecord pipeline:
 * - Reads 20ms frames (320 samples @ 16kHz).
 * - Runs adaptive noise-floor VAD so MFCC/DTW only fires on actual speech utterances.
 * - Runs ClapSnapDetector inline with near-zero allocation.
 * - Handles mic preemption / permission revocation gracefully.
 */
class AudioFramePipeline(
    private val context: Context,
    private val hotwordEngine: HotwordEngine,
    private val clapDetector: ClapDetector,
    private val scope: CoroutineScope,
    private val onAudioTelemetry: (levelNorm: Float, isSpeech: Boolean) -> Unit,
    private val onVoiceMatched: (MatchResult) -> Unit,
    private val onDoubleClapDetected: () -> Unit,
    private val onMicError: (permRevoked: Boolean) -> Unit
) {

    @Volatile var clapEnabled: Boolean = true
    @Volatile var clapSensitivity: SensitivityLevel = SensitivityLevel.MEDIUM
    @Volatile var voiceSensitivity: SensitivityLevel = SensitivityLevel.MEDIUM
    @Volatile var pausedForRecording: Boolean = false

    private var listenJob: Job? = null

    fun start() {
        if (listenJob?.isActive == true) return
        listenJob = scope.launch(Dispatchers.Default) {
            runLoop()
        }
    }

    fun stop() {
        listenJob?.cancel()
        listenJob = null
        clapDetector.reset()
        onAudioTelemetry(0f, false)
    }

    private suspend fun runLoop() {
        val sampleRate = MfccDtwEngine.SAMPLE_RATE
        val frameSize = 320 // 20ms @ 16kHz
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(frameSize * 8)

        while (currentCoroutineContext().isActive) {
            if (pausedForRecording) {
                delay(150)
                continue
            }

            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED
            ) {
                onMicError(true)
                delay(2000)
                continue
            }

            var recorder: AudioRecord? = null
            try {
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    recorder.release()
                    onMicError(false)
                    delay(2000)
                    continue
                }

                recorder.startRecording()
                onMicError(false)

                val frame = ShortArray(frameSize)
                val maxSpeechSamples = sampleRate * 3 // 3.0s cap
                val speechBuffer = ShortArray(maxSpeechSamples)
                val preRoll = ShortArray(frameSize * 5) // 100ms pre-roll
                var preRollWrite = 0
                var speechLen = 0
                var inSpeech = false
                var silenceFrames = 0
                var noiseFloor = 0.008f
                var lastTelemetryMs = 0L

                while (currentCoroutineContext().isActive && !pausedForRecording) {
                    val read = recorder.read(frame, 0, frameSize)
                    if (read <= 0) {
                        if (read == AudioRecord.ERROR_INVALID_OPERATION || read == AudioRecord.ERROR_DEAD_OBJECT) {
                            break
                        }
                        delay(20)
                        continue
                    }

                    // 1. Clap / Snap DSP check
                    if (clapEnabled && clapDetector.processFrame(frame, sampleRate, clapSensitivity)) {
                        onDoubleClapDetected()
                    }

                    // 2. Compute frame RMS & adaptive VAD
                    val rms = computeRmsNorm(frame, read)
                    if (!inSpeech) {
                        noiseFloor = (noiseFloor * 0.97f + rms * 0.03f).coerceIn(0.004f, 0.06f)
                        // Write into pre-roll ring
                        System.arraycopy(frame, 0, preRoll, preRollWrite, read)
                        preRollWrite = (preRollWrite + read) % preRoll.size
                    }

                    val speechThreshold = (noiseFloor * 3.1f).coerceAtLeast(0.022f)
                    val now = System.currentTimeMillis()
                    if (now - lastTelemetryMs >= 80L) {
                        lastTelemetryMs = now
                        onAudioTelemetry((rms * 4.5f).coerceIn(0f, 1f), inSpeech)
                    }

                    if (rms > speechThreshold) {
                        if (!inSpeech) {
                            inSpeech = true
                            silenceFrames = 0
                            // Copy pre-roll into speechBuffer
                            val firstPart = preRoll.size - preRollWrite
                            System.arraycopy(preRoll, preRollWrite, speechBuffer, 0, firstPart)
                            System.arraycopy(preRoll, 0, speechBuffer, firstPart, preRollWrite)
                            speechLen = preRoll.size
                        }
                        if (speechLen + read <= maxSpeechSamples) {
                            System.arraycopy(frame, 0, speechBuffer, speechLen, read)
                            speechLen += read
                        } else {
                            // Segment hit max 3s -> evaluate immediately
                            val segment = speechBuffer.copyOf(speechLen)
                            inSpeech = false
                            speechLen = 0
                            hotwordEngine.processSpeechSegment(segment, voiceSensitivity)?.let(onVoiceMatched)
                        }
                        silenceFrames = 0
                    } else if (inSpeech) {
                        if (speechLen + read <= maxSpeechSamples) {
                            System.arraycopy(frame, 0, speechBuffer, speechLen, read)
                            speechLen += read
                        }
                        silenceFrames++
                        // 360ms hangover (18 frames * 20ms)
                        if (silenceFrames >= 18) {
                            val segment = speechBuffer.copyOf(speechLen)
                            inSpeech = false
                            speechLen = 0
                            silenceFrames = 0
                            hotwordEngine.processSpeechSegment(segment, voiceSensitivity)?.let(onVoiceMatched)
                        }
                    }
                }
            } catch (_: SecurityException) {
                onMicError(true)
                delay(2000)
            } catch (_: Exception) {
                delay(1500)
            } finally {
                try {
                    recorder?.stop()
                } catch (_: Exception) {
                }
                try {
                    recorder?.release()
                } catch (_: Exception) {
                }
            }
        }
    }

    companion object {
        fun computeRmsNorm(samples: ShortArray, count: Int = samples.size): Float {
            if (count <= 0) return 0f
            var sumSq = 0.0
            for (i in 0 until count) {
                val s = samples[i].toDouble()
                sumSq += s * s
            }
            return (sqrt(sumSq / count) / 32768.0).toFloat()
        }
    }
}
