package com.sunbe.voice.system

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.sunbe.voice.data.local.AppSettingsEntity
import com.sunbe.voice.ui.FindPhoneAlertActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Triggers loud alarm-stream audio (works in silent/vibrate & DND when alarm channel allows),
 * strong waveform vibration, blinking camera torch, and a high-contrast strobe activity.
 */
class FindPhoneController(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val _isAlertActive = MutableStateFlow(false)
    val isAlertActive: StateFlow<Boolean> = _isAlertActive.asStateFlow()

    private var mediaPlayer: MediaPlayer? = null
    private var torchJob: Job? = null
    private var autoStopJob: Job? = null
    private var previousAlarmVolume: Int? = null

    fun trigger(settings: AppSettingsEntity) {
        if (_isAlertActive.value) return
        _isAlertActive.value = true

        if (settings.findPhoneMaxVolume) {
            boostAlarmVolume()
        }
        startAlarmAudio(settings.findPhoneRingtoneUri)
        if (settings.findPhoneVibrate) {
            startVibration()
        }
        if (settings.findPhoneFlashlight) {
            startTorchBlink()
        }
        if (settings.findPhoneScreenStrobe) {
            val intent = Intent(context, FindPhoneAlertActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            context.startActivity(intent)
        }

        // Safety auto-stop after 45 seconds so battery isn't drained if unattended
        autoStopJob?.cancel()
        autoStopJob = scope.launch {
            delay(45_000L)
            stop()
        }
    }

    fun stop() {
        _isAlertActive.value = false
        autoStopJob?.cancel()
        autoStopJob = null

        torchJob?.cancel()
        torchJob = null
        setTorchSafe(false)

        stopVibration()
        stopAlarmAudio()
        restoreAlarmVolume()
        FindPhoneAlertActivity.requestClose()
    }

    private fun boostAlarmVolume() {
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            previousAlarmVolume = am.getStreamVolume(AudioManager.STREAM_ALARM)
            val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            am.setStreamVolume(AudioManager.STREAM_ALARM, maxVol, 0)
        } catch (_: Exception) {
        }
    }

    private fun restoreAlarmVolume() {
        val prev = previousAlarmVolume ?: return
        previousAlarmVolume = null
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.setStreamVolume(AudioManager.STREAM_ALARM, prev, 0)
        } catch (_: Exception) {
        }
    }

    private fun startAlarmAudio(customUri: String) {
        val uri: Uri = if (customUri.isNotBlank()) {
            Uri.parse(customUri)
        } else {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        }

        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(context, uri)
                isLooping = true
                prepare()
                start()
            }
            mediaPlayer = player
        } catch (_: Exception) {
            // Fallback to default alarm if custom URI became invalid
            if (customUri.isNotBlank()) {
                startAlarmAudio("")
            }
        }
    }

    private fun stopAlarmAudio() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
    }

    private fun startVibration() {
        val pattern = longArrayOf(0, 500, 200, 500, 200, 800, 300)
        val effect = VibrationEffect.createWaveform(pattern, 0)
        val vibrator = getVibrator() ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_ALARM)
                .build()
            vibrator.vibrate(effect, attrs)
        } else {
            @Suppress("DEPRECATION")
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .build()
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, attrs)
        }
    }

    private fun stopVibration() {
        try {
            getVibrator()?.cancel()
        } catch (_: Exception) {
        }
    }

    private fun getVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private fun startTorchBlink() {
        torchJob?.cancel()
        torchJob = scope.launch(Dispatchers.Default) {
            var on = false
            while (isActive) {
                on = !on
                setTorchSafe(on)
                delay(240L)
            }
        }
    }

    private fun setTorchSafe(enabled: Boolean) {
        try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return
            cm.setTorchMode(cameraId, enabled)
        } catch (_: Exception) {
        }
    }
}
