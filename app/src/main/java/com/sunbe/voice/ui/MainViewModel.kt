package com.sunbe.voice.ui

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.provider.Settings
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sunbe.voice.SunBeApp
import com.sunbe.voice.audio.AudioFramePipeline
import com.sunbe.voice.audio.MfccDtwEngine
import com.sunbe.voice.data.local.AppSettingsEntity
import com.sunbe.voice.data.local.CommandLogEntity
import com.sunbe.voice.data.local.VoicePhraseEntity
import com.sunbe.voice.data.local.VoiceProfileEntity
import com.sunbe.voice.domain.LockResult
import com.sunbe.voice.domain.model.AppLanguage
import com.sunbe.voice.domain.model.CommandAction
import com.sunbe.voice.domain.model.LockMethod
import com.sunbe.voice.domain.model.SensitivityLevel
import com.sunbe.voice.domain.model.ServiceHealthState
import com.sunbe.voice.domain.model.TriggerSource
import com.sunbe.voice.system.OemCompatibilityManager
import com.sunbe.voice.system.ServiceWatchdogWorker
import com.sunbe.voice.system.SunBeLockAccessibilityService
import com.sunbe.voice.system.VoiceMonitorService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class TrainingUiState(
    val phrase: VoicePhraseEntity? = null,
    val isRecording: Boolean = false,
    val liveLevel: Float = 0f,
    val recordedSamples: List<List<FloatArray>> = emptyList(),
    val statusMessage: String = ""
)

data class MainUiState(
    val settings: AppSettingsEntity = AppSettingsEntity(),
    val profiles: List<VoiceProfileEntity> = emptyList(),
    val activeProfile: VoiceProfileEntity? = null,
    val phrases: List<VoicePhraseEntity> = emptyList(),
    val logs: List<CommandLogEntity> = emptyList(),
    val health: ServiceHealthState = ServiceHealthState(),
    val training: TrainingUiState = TrainingUiState(),
    val snackbarMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SunBeApp
    private val container = app.container
    private val repo = container.repository

    private val systemHealthBase = MutableStateFlow(ServiceHealthState())
    private val trainingState = MutableStateFlow(TrainingUiState())
    private val snackbarState = MutableStateFlow<String?>(null)

    private var trainingJob: Job? = null

    private val coreDataFlow = combine(
        repo.settingsFlow,
        repo.profilesFlow,
        repo.activeProfileFlow,
        repo.activePhrasesFlow,
        repo.logsFlow
    ) { settings, profiles, activeProfile, phrases, logs ->
        CoreDataBundle(settings, profiles, activeProfile, phrases, logs)
    }

    private val liveStatusFlow = combine(
        systemHealthBase,
        container.isServiceRunning,
        container.audioTelemetry,
        container.micRevoked,
        container.findPhoneController.isAlertActive
    ) { base, running, telemetry, micRevoked, alertActive ->
        base.copy(
            isListening = running,
            liveAudioLevel = telemetry.first,
            isSpeechActive = telemetry.second,
            micRevokedError = micRevoked,
            isFindPhoneActive = alertActive
        )
    }

    val uiState: StateFlow<MainUiState> = combine(
        coreDataFlow,
        liveStatusFlow,
        container.lastTriggerSummary,
        trainingState,
        snackbarState
    ) { core, health, lastTrigger, training, snack ->
        MainUiState(
            settings = core.settings,
            profiles = core.profiles,
            activeProfile = core.activeProfile,
            phrases = core.phrases,
            logs = core.logs,
            health = health.copy(lastTriggerLabel = lastTrigger),
            training = training,
            snackbarMessage = snack
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState()
    )

    init {
        refreshSystemHealth()
    }

    fun refreshSystemHealth() {
        val ctx = app.applicationContext
        val hasMic = ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val hasNotif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else true
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        systemHealthBase.value = ServiceHealthState(
            hasMicPermission = hasMic,
            hasNotificationPermission = hasNotif,
            isBatteryOptimizationIgnored = OemCompatibilityManager.isIgnoringBatteryOptimizations(ctx),
            isAccessibilityEnabled = SunBeLockAccessibilityService.isConnected(),
            isDeviceAdminEnabled = container.lockManager.isDeviceAdminActive(),
            isOverlayPermissionGranted = Settings.canDrawOverlays(ctx),
            isDndAccessGranted = nm.isNotificationPolicyAccessGranted
        )
    }

    fun consumeSnackbar() {
        snackbarState.value = null
    }

    fun showMessage(msg: String) {
        snackbarState.value = msg
    }

    fun toggleListening(enable: Boolean) {
        viewModelScope.launch {
            if (enable && !systemHealthBase.value.hasMicPermission) {
                snackbarState.value = "Grant Microphone permission first to start sunBe guard."
                return@launch
            }
            repo.updateSettings { it.copy(listeningEnabled = enable) }
            if (enable) {
                ServiceWatchdogWorker.schedule(app)
                VoiceMonitorService.start(app)
            } else {
                ServiceWatchdogWorker.cancel(app)
                VoiceMonitorService.stop(app)
            }
            refreshSystemHealth()
        }
    }

    fun updateSettings(transform: (AppSettingsEntity) -> AppSettingsEntity) {
        viewModelScope.launch {
            val updated = repo.updateSettings(transform)
            container.lockManager.currentSettings = updated
        }
    }

    fun setAppLanguage(lang: AppLanguage) {
        updateSettings { it.copy(appLanguage = lang) }
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(lang.tag))
    }

    fun setLockMethod(method: LockMethod) {
        updateSettings { it.copy(lockMethod = method) }
    }

    fun setClapSensitivity(level: SensitivityLevel) {
        updateSettings { it.copy(clapSensitivity = level) }
    }

    fun setVoiceSensitivity(level: SensitivityLevel) {
        updateSettings { it.copy(voiceSensitivity = level) }
    }

    fun saveOverlayPin(pin: String) {
        if (pin.length < 4) {
            snackbarState.value = "PIN must be at least 4 digits."
            return
        }
        viewModelScope.launch {
            repo.setOverlayPin(pin)
            snackbarState.value = "Voice + PIN Overlay saved locally."
        }
    }

    fun addCustomPhrase(action: CommandAction, text: String) {
        val clean = text.trim()
        if (clean.length < 2) {
            snackbarState.value = "Enter a phrase with at least 2 characters."
            return
        }
        viewModelScope.launch {
            repo.addPhrase(action, clean)
            snackbarState.value = "Phrase added. Tap Train to record your voice!"
        }
    }

    fun setPhraseEnabled(phraseId: Long, enabled: Boolean) {
        viewModelScope.launch {
            repo.setPhraseEnabled(phraseId, enabled)
        }
    }

    fun deletePhrase(phrase: VoicePhraseEntity) {
        viewModelScope.launch {
            repo.deletePhrase(phrase)
        }
    }

    fun createProfile(name: String, languageTag: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            val id = repo.createProfile(clean, languageTag)
            repo.switchActiveProfile(id)
            snackbarState.value = "Switched to voice profile: $clean"
        }
    }

    fun switchProfile(profileId: Long) {
        viewModelScope.launch {
            repo.switchActiveProfile(profileId)
        }
    }

    fun deleteProfile(profile: VoiceProfileEntity) {
        viewModelScope.launch {
            repo.deleteProfile(profile)
        }
    }

    fun testAction(action: CommandAction) {
        viewModelScope.launch {
            val settings = repo.getSettings()
            var succeeded = true
            var note = "Manual dashboard test"
            when (action) {
                CommandAction.LOCK_SCREEN -> {
                    when (val res = container.lockManager.lockScreen()) {
                        is LockResult.Success -> note = res.methodUsed
                        is LockResult.PermissionMissing -> {
                            succeeded = false
                            note = res.reason
                            snackbarState.value = res.reason
                        }
                    }
                }
                CommandAction.UNLOCK_SCREEN -> {
                    container.lockManager.launchLockOverlay()
                    note = "Opened Voice+PIN Unlock preview"
                }
                CommandAction.FIND_PHONE -> {
                    if (container.findPhoneController.isAlertActive.value) {
                        container.findPhoneController.stop()
                        note = "Stopped Find Phone alert"
                    } else {
                        container.findPhoneController.trigger(settings)
                        note = "Triggered Find Phone alert"
                    }
                }
            }
            repo.logCommand(
                action = action,
                source = TriggerSource.MANUAL_TEST,
                matchedPhrase = action.titleEn,
                confidence = 1f,
                latencyMs = 0L,
                succeeded = succeeded,
                note = note
            )
        }
    }

    fun stopFindPhoneAlert() {
        container.findPhoneController.stop()
    }

    fun clearLogs() {
        viewModelScope.launch {
            repo.clearLogs()
        }
    }

    // --- Phrase Training State Machine ---

    fun openTrainer(phrase: VoicePhraseEntity) {
        trainingState.value = TrainingUiState(
            phrase = phrase,
            statusMessage = "Tap Record and speak \"${phrase.phraseText}\" clearly (1–3 samples recommended)."
        )
    }

    fun closeTrainer() {
        trainingJob?.cancel()
        trainingJob = null
        VoiceMonitorService.setRecordingPause(app, false)
        trainingState.value = TrainingUiState()
    }

    fun recordTrainingSample() {
        val target = trainingState.value.phrase ?: return
        if (trainingState.value.isRecording) return
        if (!systemHealthBase.value.hasMicPermission) {
            snackbarState.value = "Microphone permission required to train phrases."
            return
        }

        trainingJob?.cancel()
        trainingJob = viewModelScope.launch(Dispatchers.Default) {
            VoiceMonitorService.setRecordingPause(app, true)
            trainingState.value = trainingState.value.copy(
                isRecording = true,
                liveLevel = 0f,
                statusMessage = "Listening... speak \"${target.phraseText}\" now!"
            )

            val sampleRate = MfccDtwEngine.SAMPLE_RATE
            val durationSamples = (sampleRate * 2.5f).toInt()
            val captured = ShortArray(durationSamples)
            val chunk = ShortArray(320)
            var written = 0
            var recorder: AudioRecord? = null

            try {
                val minBuf = AudioRecord.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(1024)

                recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    trainingState.value = trainingState.value.copy(
                        isRecording = false,
                        statusMessage = "Microphone busy. Close other audio apps and retry."
                    )
                    return@launch
                }

                recorder.startRecording()
                while (isActive && written < durationSamples) {
                    val toRead = minOf(chunk.size, durationSamples - written)
                    val read = recorder.read(chunk, 0, toRead)
                    if (read > 0) {
                        System.arraycopy(chunk, 0, captured, written, read)
                        written += read
                        val lvl = (AudioFramePipeline.computeRmsNorm(chunk, read) * 5f).coerceIn(0f, 1f)
                        trainingState.value = trainingState.value.copy(liveLevel = lvl)
                    }
                }
            } catch (_: SecurityException) {
                trainingState.value = trainingState.value.copy(
                    isRecording = false,
                    statusMessage = "Microphone permission denied."
                )
                return@launch
            } finally {
                try {
                    recorder?.stop()
                } catch (_: Exception) {
                }
                try {
                    recorder?.release()
                } catch (_: Exception) {
                }
                VoiceMonitorService.setRecordingPause(app, false)
            }

            val mfcc = MfccDtwEngine.extractNormalizedMfcc(captured.copyOf(written))
            if (mfcc.size < 10) {
                trainingState.value = trainingState.value.copy(
                    isRecording = false,
                    liveLevel = 0f,
                    statusMessage = "Too quiet or short. Speak clearly closer to the mic and try again."
                )
            } else {
                val updatedList = trainingState.value.recordedSamples + listOf(mfcc)
                trainingState.value = trainingState.value.copy(
                    isRecording = false,
                    liveLevel = 0f,
                    recordedSamples = updatedList,
                    statusMessage = "Sample #${updatedList.size} captured (${mfcc.size} frames). Add another or Save!"
                )
            }
        }
    }

    fun saveTrainingSamples() {
        val current = trainingState.value
        val phrase = current.phrase ?: return
        if (current.recordedSamples.isEmpty()) return

        viewModelScope.launch {
            val bestTemplate = MfccDtwEngine.selectBestTemplate(current.recordedSamples)
            repo.saveTrainedTemplate(
                phraseId = phrase.id,
                vectors = bestTemplate,
                sampleCount = current.recordedSamples.size
            )
            snackbarState.value = "Saved voice model for \"${phrase.phraseText}\""
            closeTrainer()
        }
    }

    private data class CoreDataBundle(
        val settings: AppSettingsEntity,
        val profiles: List<VoiceProfileEntity>,
        val activeProfile: VoiceProfileEntity?,
        val phrases: List<VoicePhraseEntity>,
        val logs: List<CommandLogEntity>
    )
}
