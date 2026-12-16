package com.sunbe.voice.system

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sunbe.voice.R
import com.sunbe.voice.SunBeApp
import com.sunbe.voice.ui.MainActivity
import java.util.concurrent.TimeUnit

class ServiceWatchdogWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as SunBeApp
        val settings = app.container.repository.getSettings()
        if (!settings.listeningEnabled) return Result.success()

        if (!app.container.isServiceRunning.value) {
            val hasMic = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

            if (hasMic) {
                try {
                    VoiceMonitorService.start(applicationContext)
                } catch (_: Exception) {
                    postTapToResumeNotification()
                }
            } else {
                postTapToResumeNotification()
            }
        }
        return Result.success()
    }

    private fun postTapToResumeNotification() {
        val openIntent = PendingIntent.getActivity(
            applicationContext,
            22,
            Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = NotificationCompat.Builder(applicationContext, SunBeApp.CHANNEL_MONITOR)
            .setSmallIcon(R.drawable.ic_sunbe_tile)
            .setContentTitle("sunBe guard paused by system")
            .setContentText("Tap to resume always-on voice & clap protection")
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .build()
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(1009, notif)
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "sunbe_service_watchdog"
        private const val IMMEDIATE_WORK_NAME = "sunbe_service_watchdog_now"

        fun schedule(context: Context) {
            val req = PeriodicWorkRequestBuilder<ServiceWatchdogWorker>(15, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        }

        fun enqueueImmediateCheck(context: Context) {
            val req = OneTimeWorkRequestBuilder<ServiceWatchdogWorker>().build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                req
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK_NAME)
        }
    }
}
