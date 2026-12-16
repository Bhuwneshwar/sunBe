package com.sunbe.voice.system

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.sunbe.voice.R
import com.sunbe.voice.SunBeApp
import com.sunbe.voice.audio.AudioFramePipeline
import com.sunbe.voice.domain.LockResult
import com.sunbe.voice.domain.model.CommandAction
import com.sunbe.voice.domain.model.MatchResult
import com.sunbe.voice.domain.model.TriggerSource
import com.sunbe.voice.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class VoiceMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var pipeline: AudioFramePipeline
    private var lastCommandAtMs: Long = 0L

    private val container
        get() = (application as SunBeApp).container

    override fun onCreate() {
        super.onCreate()
        pipeline = AudioFramePipeline(
            context = applicationContext,
            hotwordEngine = container.hotwordEngine,
            clapDetector = container.clapDetector,
            scope = serviceScope,
            onAudioTelemetry = { level, isSpeech ->
                container.updateAudioTelemetry(level, isSpeech)
            },
            onVoiceMatched = { match ->
                handleVoiceMatch(match)
            },
            onDoubleClapDetected = {
                handleDoubleClap()
            },
            onMicError = { revoked ->
                container.setMicRevoked(revoked)
                updateNotification(micRevoked = revoked)
            }
        )

        serviceScope.launch {
            container.repository.settingsFlow.collectLatest { settings ->
                container.lockManager.currentSettings = settings
                pipeline.clapEnabled = settings.clapDetectionEnabled
                pipeline.clapSensitivity = settings.clapSensitivity
                pipeline.voiceSensitivity = settings.voiceSensitivity
            }
        }

        serviceScope.launch {
            container.repository.activePhrasesFlow.collectLatest {
                val templates = container.repository.getActiveTemplates()
                container.hotwordEngine.reloadTemplates(templates)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> {
                serviceScope.launch {
                    container.repository.updateSettings { it.copy(listeningEnabled = false) }
                    ServiceWatchdogWorker.cancel(this@VoiceMonitorService)
                    SunBeWidgetProvider.updateAll(this@VoiceMonitorService)
                    SunBeTileService.requestRefresh(this@VoiceMonitorService)
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_STOP_ALERT -> {
                container.findPhoneController.stop()
                return START_STICKY
            }
            ACTION_PAUSE_FOR_RECORDING -> {
                pipeline.pausedForRecording = true
                return START_STICKY
            }
            ACTION_RESUME_FROM_RECORDING -> {
                pipeline.pausedForRecording = false
                return START_STICKY
            }
        }

        val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val notification = buildNotification(micRevoked = !hasMic)

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)

        container.setServiceRunning(true)
        container.setMicRevoked(!hasMic)

        if (hasMic) {
            pipeline.start()
        }

        SunBeWidgetProvider.updateAll(this)
        SunBeTileService.requestRefresh(this)
        return START_STICKY
    }

    private fun handleVoiceMatch(match: MatchResult) {
        val now = System.currentTimeMillis()
        if (now - lastCommandAtMs < 1500L) return
        lastCommandAtMs = now

        serviceScope.launch(Dispatchers.Main) {
            val settings = container.repository.getSettings()
            var succeeded = true
            var note = ""

            when (match.action) {
                CommandAction.LOCK_SCREEN -> {
                    when (val res = container.lockManager.lockScreen()) {
                        is LockResult.Success -> note = res.methodUsed
                        is LockResult.PermissionMissing -> {
                            succeeded = false
                            note = res.reason
                        }
                    }
                }
                CommandAction.UNLOCK_SCREEN -> {
                    container.lockManager.unlockOrWakeScreen(settings.overlayLockEnabled)
                    note = "Screen woken / sunBe overlay unlocked"
                }
                CommandAction.FIND_PHONE -> {
                    container.findPhoneController.trigger(settings)
                    note = "Find Phone alarm triggered"
                }
            }

            container.setLastTrigger("${match.action.titleEn} • \"${match.matchedPhrase}\"")
            container.repository.logCommand(
                action = match.action,
                source = match.source,
                matchedPhrase = match.matchedPhrase,
                confidence = match.confidence,
                latencyMs = match.latencyMs,
                succeeded = succeeded,
                note = note
            )
        }
    }

    private fun handleDoubleClap() {
        val now = System.currentTimeMillis()
        if (now - lastCommandAtMs < 1800L) return
        lastCommandAtMs = now

        serviceScope.launch(Dispatchers.Main) {
            val settings = container.repository.getSettings()
            container.findPhoneController.trigger(settings)
            container.setLastTrigger("Find My Phone • Double Clap")
            container.repository.logCommand(
                action = CommandAction.FIND_PHONE,
                source = TriggerSource.CLAP_SNAP,
                matchedPhrase = "Double Clap / Snap",
                confidence = 0.92f,
                latencyMs = 20L,
                succeeded = true,
                note = "Clap DSP trigger"
            )
        }
    }

    private fun updateNotification(micRevoked: Boolean) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(micRevoked))
    }

    private fun buildNotification(micRevoked: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val pauseIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, VoiceMonitorService::class.java).apply { action = ACTION_PAUSE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val title = if (micRevoked) getString(R.string.notif_mic_revoked_title) else getString(R.string.notif_listening_title)
        val body = if (micRevoked) getString(R.string.notif_mic_revoked_body) else getString(R.string.notif_listening_body)

        return NotificationCompat.Builder(this, SunBeApp.CHANNEL_MONITOR)
            .setSmallIcon(R.drawable.ic_sunbe_tile)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, getString(R.string.notif_action_pause), pauseIntent)
            .build()
    }

    override fun onDestroy() {
        pipeline.stop()
        container.setServiceRunning(false)
        container.updateAudioTelemetry(0f, false)
        SunBeWidgetProvider.updateAll(this)
        SunBeTileService.requestRefresh(this)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "com.sunbe.voice.ACTION_START"
        const val ACTION_PAUSE = "com.sunbe.voice.ACTION_PAUSE"
        const val ACTION_STOP_ALERT = "com.sunbe.voice.ACTION_STOP_ALERT"
        const val ACTION_PAUSE_FOR_RECORDING = "com.sunbe.voice.ACTION_PAUSE_FOR_RECORDING"
        const val ACTION_RESUME_FROM_RECORDING = "com.sunbe.voice.ACTION_RESUME_FROM_RECORDING"

        fun start(context: Context) {
            val intent = Intent(context, VoiceMonitorService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, VoiceMonitorService::class.java))
        }

        fun setRecordingPause(context: Context, paused: Boolean) {
            val action = if (paused) ACTION_PAUSE_FOR_RECORDING else ACTION_RESUME_FROM_RECORDING
            val intent = Intent(context, VoiceMonitorService::class.java).apply {
                this.action = action
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }
    }
}
