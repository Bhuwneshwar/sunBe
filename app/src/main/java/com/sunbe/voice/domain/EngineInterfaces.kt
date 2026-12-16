package com.sunbe.voice.domain

import com.sunbe.voice.domain.model.CommandAction
import com.sunbe.voice.domain.model.MatchResult
import com.sunbe.voice.domain.model.SensitivityLevel

/**
 * Pluggable hotword/wake-phrase engine contract.
 * Default implementation uses on-device MFCC + Sakoe-Chiba DTW (zero network, zero proprietary keys).
 * Can also wrap Picovoice Porcupine or Sherpa-ONNX in enterprise builds.
 */
interface HotwordEngine {
    val engineName: String
    fun processSpeechSegment(pcm16k: ShortArray, sensitivity: SensitivityLevel): MatchResult?
    fun reloadTemplates(templates: List<VoiceTemplate>)
}

data class VoiceTemplate(
    val phraseId: Long,
    val action: CommandAction,
    val phraseText: String,
    val mfccVectors: List<FloatArray>,
    val customThreshold: Float? = null
)

interface ClapDetector {
    fun processFrame(pcmFrame: ShortArray, sampleRate: Int, sensitivity: SensitivityLevel): Boolean
    fun reset()
}

interface LockController {
    fun lockScreen(): LockResult
    fun unlockOrWakeScreen(useOverlayLock: Boolean)
}

sealed interface LockResult {
    data class Success(val methodUsed: String) : LockResult
    data class PermissionMissing(val reason: String) : LockResult
}
