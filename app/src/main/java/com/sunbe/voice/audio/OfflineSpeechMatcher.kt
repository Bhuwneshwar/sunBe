package com.sunbe.voice.audio

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.sunbe.voice.data.local.VoicePhraseEntity
import com.sunbe.voice.domain.model.MatchResult
import com.sunbe.voice.domain.model.TriggerSource
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Optional on-device Android SpeechRecognizer matcher for natural-language unlock/command verification.
 * Strictly requests on-device / offline recognition (EXTRA_PREFER_OFFLINE).
 */
class OfflineSpeechMatcher(private val context: Context) {

    fun isOnDeviceSupported(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        } else {
            SpeechRecognizer.isRecognitionAvailable(context)
        }
    }

    fun listenOnce(
        languageTag: String,
        phrases: List<VoicePhraseEntity>,
        onResult: (MatchResult?) -> Unit,
        onError: (String) -> Unit
    ): SpeechRecognizer? {
        val recognizer = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
            ) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
        } catch (e: Exception) {
            onError(e.message ?: "SpeechRecognizer unavailable")
            return null
        }

        val startMs = System.currentTimeMillis()
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}

            override fun onError(error: Int) {
                onError("Offline ASR code $error")
                recognizer.destroy()
            }

            override fun onResults(results: Bundle?) {
                val candidates = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val match = matchTranscripts(candidates, phrases, System.currentTimeMillis() - startMs)
                onResult(match)
                recognizer.destroy()
            }
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (languageTag == "hi") "hi-IN" else Locale.getDefault().toLanguageTag())
        }

        try {
            recognizer.startListening(intent)
        } catch (e: Exception) {
            onError(e.message ?: "Failed to start recognizer")
            recognizer.destroy()
            return null
        }
        return recognizer
    }

    companion object {
        fun matchTranscripts(
            transcripts: List<String>,
            phrases: List<VoicePhraseEntity>,
            latencyMs: Long
        ): MatchResult? {
            if (transcripts.isEmpty() || phrases.isEmpty()) return null
            var bestPhrase: VoicePhraseEntity? = null
            var bestScore = 0f

            for (raw in transcripts) {
                val normalized = normalize(raw)
                if (normalized.isBlank()) continue
                for (phrase in phrases) {
                    if (!phrase.isEnabled) continue
                    val target = normalize(phrase.phraseText)
                    if (target.isBlank()) continue
                    val score = when {
                        normalized == target -> 1f
                        normalized.contains(target) || target.contains(normalized) -> 0.9f
                        else -> similarity(normalized, target)
                    }
                    if (score > bestScore) {
                        bestScore = score
                        bestPhrase = phrase
                    }
                }
            }

            return if (bestPhrase != null && bestScore >= 0.70f) {
                MatchResult(
                    action = bestPhrase.action,
                    source = TriggerSource.OFFLINE_ASR,
                    matchedPhrase = bestPhrase.phraseText,
                    confidence = bestScore,
                    latencyMs = latencyMs
                )
            } else {
                null
            }
        }

        private fun normalize(text: String): String {
            return text.lowercase()
                .replace(Regex("[^\\p{L}\\p{N}\\s]"), "")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        private fun similarity(a: String, b: String): Float {
            val maxLen = max(a.length, b.length)
            if (maxLen == 0) return 1f
            val dist = levenshtein(a, b)
            return 1f - (dist.toFloat() / maxLen)
        }

        private fun levenshtein(a: String, b: String): Int {
            val dp = IntArray(b.length + 1) { it }
            for (i in 1..a.length) {
                var prev = dp[0]
                dp[0] = i
                for (j in 1..b.length) {
                    val temp = dp[j]
                    val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                    dp[j] = min(min(dp[j] + 1, dp[j - 1] + 1), prev + cost)
                    prev = temp
                }
            }
            return dp[b.length]
        }
    }
}
