package com.sunbe.voice.system

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.sunbe.voice.domain.model.OemBrand

object OemCompatibilityManager {

    fun detectOem(): OemBrand {
        val mfg = Build.MANUFACTURER.lowercase()
        val brand = Build.BRAND.lowercase()
        return when {
            mfg.contains("xiaomi") || mfg.contains("redmi") || mfg.contains("poco") || brand.contains("poco") -> OemBrand.XIAOMI
            mfg.contains("oppo") -> OemBrand.OPPO
            mfg.contains("realme") -> OemBrand.REALME
            mfg.contains("vivo") || mfg.contains("iqoo") -> OemBrand.VIVO
            mfg.contains("oneplus") -> OemBrand.ONEPLUS
            mfg.contains("samsung") -> OemBrand.SAMSUNG
            mfg.contains("google") -> OemBrand.GOOGLE_AOSP
            else -> OemBrand.OTHER
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun batteryOptimizationIntent(context: Context): Intent {
        return Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }

    fun appDetailsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }

    fun openOemAutoStartSettings(context: Context): Boolean {
        val candidates = when (detectOem()) {
            OemBrand.XIAOMI -> listOf(
                ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
                ComponentName("com.miui.securitycenter", "com.miui.powercenter.PowerSettings")
            )
            OemBrand.OPPO, OemBrand.REALME, OemBrand.ONEPLUS -> listOf(
                ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
                ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
                ComponentName("com.oplus.battery", "com.oplus.powermanager.fuelgaue.PowerUsageModelActivity"),
                ComponentName("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity")
            )
            OemBrand.VIVO -> listOf(
                ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
                ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")
            )
            OemBrand.SAMSUNG -> listOf(
                ComponentName("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"),
                ComponentName("com.samsung.android.sm", "com.samsung.android.sm.battery.ui.BatteryActivity")
            )
            else -> emptyList()
        }

        val pm = context.packageManager
        for (component in candidates) {
            val intent = Intent().setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(pm) != null) {
                return try {
                    context.startActivity(intent)
                    true
                } catch (_: Exception) {
                    false
                }
            }
        }

        // Fallback to App Info screen
        return try {
            context.startActivity(appDetailsIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            false
        } catch (_: Exception) {
            false
        }
    }

    fun checklistForOem(brand: OemBrand, isHindi: Boolean): List<String> {
        if (isHindi) {
            return when (brand) {
                OemBrand.XIAOMI -> listOf(
                    "बैटरी सेवर को 'No restrictions' पर सेट करें।",
                    "Permissions में 'Autostart' और 'Display pop-up windows while running in background' चालू करें।",
                    "रीसेंट ऐप्स में sunBe कार्ड को लॉक करें ताकि क्लियर-ऑल से बंद न हो।"
                )
                OemBrand.OPPO, OemBrand.REALME, OemBrand.ONEPLUS -> listOf(
                    "Battery -> App Battery Management में 'Allow background activity' और 'Allow auto-launch' चालू करें।",
                    "Recent tasks में sunBe को लॉक करें।"
                )
                OemBrand.VIVO -> listOf(
                    "Battery में 'High background power consumption' अनुमति दें।",
                    "iManager -> App manager -> Autostart में sunBe चालू करें।"
                )
                OemBrand.SAMSUNG -> listOf(
                    "Battery में sunBe को 'Unrestricted' पर सेट करें।",
                    "Device Care -> Background usage limits -> 'Never auto sleeping apps' में sunBe जोड़ें।"
                )
                else -> listOf(
                    "बैटरी ऑप्टिमाइज़ेशन को 'Unrestricted' पर सेट करें।"
                )
            }
        }

        return when (brand) {
            OemBrand.XIAOMI -> listOf(
                "App Info -> Battery saver: set to 'No restrictions'.",
                "Enable 'Autostart' and 'Display pop-up windows while running in background' (needed for Voice Unlock / Find Phone).",
                "Pin/Lock sunBe in Recents so Memory Cleaner does not kill the listener."
            )
            OemBrand.OPPO, OemBrand.REALME, OemBrand.ONEPLUS -> listOf(
                "App Info -> Battery usage: enable 'Allow background activity' and 'Allow auto-launch'.",
                "Disable 'Pause app activity if unused' and lock sunBe in Recents."
            )
            OemBrand.VIVO -> listOf(
                "Settings -> Battery -> Background power consumption: select 'High background power usage'.",
                "iManager -> App Manager -> Autostart: enable sunBe."
            )
            OemBrand.SAMSUNG -> listOf(
                "App Info -> Battery: select 'Unrestricted'.",
                "Device Care -> Battery -> Background usage limits -> add sunBe to 'Never auto sleeping apps'."
            )
            else -> listOf(
                "Set Battery usage to 'Unrestricted' so Android Doze does not suspend microphone monitoring."
            )
        }
    }
}
