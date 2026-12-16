package com.sunbe.voice.system

import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import com.sunbe.voice.data.local.AppSettingsEntity
import com.sunbe.voice.domain.LockController
import com.sunbe.voice.domain.LockResult
import com.sunbe.voice.domain.model.LockMethod
import com.sunbe.voice.ui.LockOverlayActivity
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class LockManager(private val context: Context) : LockController {

    private val _dismissOverlayEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val dismissOverlayEvents: SharedFlow<Unit> = _dismissOverlayEvents.asSharedFlow()

    @Volatile
    var currentSettings: AppSettingsEntity = AppSettingsEntity()

    override fun lockScreen(): LockResult {
        val settings = currentSettings

        if (settings.overlayLockEnabled) {
            launchLockOverlay()
        }

        if (settings.lockMethod == LockMethod.CUSTOM_OVERLAY_ONLY) {
            return if (settings.overlayLockEnabled) {
                LockResult.Success("sunBe Voice+PIN Overlay")
            } else {
                launchLockOverlay()
                LockResult.Success("sunBe Voice+PIN Overlay")
            }
        }

        // Prefer Accessibility on Android 9+ so fingerprint & face unlock remain usable
        if (settings.lockMethod == LockMethod.ACCESSIBILITY_PREFERRED &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
        ) {
            val accService = SunBeLockAccessibilityService.instance
            if (accService != null && accService.performLockScreen()) {
                return LockResult.Success("Accessibility Global Lock")
            }
        }

        // Fallback to Device Admin lockNow()
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admin = SunBeDeviceAdminReceiver.componentName(context)
        if (dpm.isAdminActive(admin)) {
            dpm.lockNow()
            return LockResult.Success("Device Admin Lock")
        }

        // Last resort if user enabled overlay lock
        if (settings.overlayLockEnabled) {
            return LockResult.Success("sunBe Overlay Lock")
        }

        return LockResult.PermissionMissing(
            "Enable sunBe Smart Screen Lock in Accessibility (or Device Admin) to lock screen."
        )
    }

    override fun unlockOrWakeScreen(useOverlayLock: Boolean) {
        wakeDisplay()
        _dismissOverlayEvents.tryEmit(Unit)

        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (!km.isKeyguardSecure) {
            // Non-secure keyguard can be dismissed cleanly when user opens/wakes
            LockOverlayActivity.requestDismiss()
        } else {
            // Hardware secure keyguard cannot be bypassed by third-party apps;
            // waking screen + dismissing sunBe overlay prepares biometric/PIN immediately.
            LockOverlayActivity.requestDismiss()
        }
    }

    fun launchLockOverlay() {
        val intent = Intent(context, LockOverlayActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        context.startActivity(intent)
    }

    @Suppress("DEPRECATION")
    fun wakeDisplay() {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = pm.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "sunBe:VoiceWakeLock"
        )
        try {
            wakeLock.acquire(3500L)
        } catch (_: Exception) {
        } finally {
            try {
                if (wakeLock.isHeld) wakeLock.release()
            } catch (_: Exception) {
            }
        }
    }

    fun isDeviceAdminActive(): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return dpm.isAdminActive(SunBeDeviceAdminReceiver.componentName(context))
    }
}
