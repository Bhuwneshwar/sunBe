package com.sunbe.voice

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.sunbe.voice.audio.ClapSnapDetector
import com.sunbe.voice.audio.MfccDtwEngine
import com.sunbe.voice.data.local.SunBeDatabase
import com.sunbe.voice.data.repository.SunBeRepository
import com.sunbe.voice.system.FindPhoneController
import com.sunbe.voice.system.LockManager
import com.sunbe.voice.system.ServiceWatchdogWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SunBeApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        container = AppContainer(this)
        container.appScope.launch(Dispatchers.IO) {
            container.repository.ensureDefaultsSeeded()
            val settings = container.repository.getSettings()
            container.lockManager.currentSettings = settings
            if (settings.listeningEnabled) {
                ServiceWatchdogWorker.schedule(this@SunBeApp)
            }
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val monitorChannel = NotificationChannel(
                CHANNEL_MONITOR,
                getString(R.string.notif_channel_monitor_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_monitor_desc)
                setShowBadge(false)
            }
            val alertChannel = NotificationChannel(
                CHANNEL_ALERT,
                getString(R.string.notif_channel_alert_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.notif_channel_alert_desc)
                enableVibration(true)
            }
            nm.createNotificationChannel(monitorChannel)
            nm.createNotificationChannel(alertChannel)
        }
    }

    companion object {
        const val CHANNEL_MONITOR = "sunbe_monitor_channel"
        const val CHANNEL_ALERT = "sunbe_alert_channel"
    }
}

class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val database = SunBeDatabase.build(context)
    val repository = SunBeRepository(database)
    val hotwordEngine = MfccDtwEngine()
    val clapDetector = ClapSnapDetector()
    val lockManager = LockManager(context)
    val findPhoneController = FindPhoneController(context, appScope)

    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    private val _audioTelemetry = MutableStateFlow(Pair(0f, false))
    val audioTelemetry: StateFlow<Pair<Float, Boolean>> = _audioTelemetry.asStateFlow()

    private val _micRevoked = MutableStateFlow(false)
    val micRevoked: StateFlow<Boolean> = _micRevoked.asStateFlow()

    private val _lastTriggerSummary = MutableStateFlow("")
    val lastTriggerSummary: StateFlow<String> = _lastTriggerSummary.asStateFlow()

    @Volatile
    var isTrainingRecordingActive: Boolean = false

    fun setServiceRunning(running: Boolean) {
        _isServiceRunning.value = running
    }

    fun updateAudioTelemetry(level: Float, isSpeech: Boolean) {
        _audioTelemetry.value = level to isSpeech
    }

    fun setMicRevoked(revoked: Boolean) {
        _micRevoked.value = revoked
    }

    fun setLastTrigger(summary: String) {
        _lastTriggerSummary.value = summary
    }
}
