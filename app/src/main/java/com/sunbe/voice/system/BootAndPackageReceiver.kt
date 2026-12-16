package com.sunbe.voice.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sunbe.voice.SunBeApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootAndPackageReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_LOCKED_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != "android.intent.action.QUICKBOOT_POWERON" &&
            action != "com.htc.intent.action.QUICKBOOT_POWERON"
        ) {
            return
        }

        val pendingResult = goAsync()
        val app = context.applicationContext as SunBeApp
        app.container.appScope.launch(Dispatchers.IO) {
            try {
                val settings = app.container.repository.getSettings()
                if (settings.listeningEnabled && settings.autoStartOnBoot) {
                    ServiceWatchdogWorker.schedule(context)
                    try {
                        VoiceMonitorService.start(context)
                    } catch (_: Exception) {
                        // Android 15+ may restrict microphone FGS from BOOT_COMPLETED without exemption;
                        // ServiceWatchdogWorker will handle recovery/notification.
                        ServiceWatchdogWorker.enqueueImmediateCheck(context)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
