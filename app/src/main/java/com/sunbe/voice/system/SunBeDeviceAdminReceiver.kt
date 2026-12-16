package com.sunbe.voice.system

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent

class SunBeDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) = Unit
    override fun onDisabled(context: Context, intent: Intent) = Unit

    companion object {
        fun componentName(context: Context): ComponentName {
            return ComponentName(context, SunBeDeviceAdminReceiver::class.java)
        }
    }
}
