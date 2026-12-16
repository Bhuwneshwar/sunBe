package com.sunbe.voice.domain.model

enum class CommandAction(val titleEn: String, val titleHi: String) {
    LOCK_SCREEN("Lock Screen", "स्क्रीन लॉक"),
    UNLOCK_SCREEN("Unlock Screen", "स्क्रीन अनलॉक"),
    FIND_PHONE("Find My Phone", "फ़ोन खोजें")
}

enum class TriggerSource(val label: String) {
    VOICE_MFCC("On-Device Voice (MFCC)"),
    OFFLINE_ASR("Offline Speech ASR"),
    CLAP_SNAP("Clap / Snap DSP"),
    MANUAL_TEST("Manual Test")
}

enum class SensitivityLevel(val label: String, val clapCrestFactor: Float, val clapMinPeakNorm: Float, val dtwMaxCost: Float) {
    LOW("Low", 4.6f, 0.42f, 0.34f),
    MEDIUM("Medium", 3.8f, 0.30f, 0.44f),
    HIGH("High", 3.1f, 0.20f, 0.54f)
}

enum class LockMethod {
    ACCESSIBILITY_PREFERRED,
    DEVICE_ADMIN_FALLBACK,
    CUSTOM_OVERLAY_ONLY
}

enum class AppLanguage(val tag: String, val displayName: String) {
    ENGLISH("en", "English"),
    HINDI("hi", "हिन्दी (Hindi)")
}

enum class OemBrand(val displayName: String, val requiresExtraAutostart: Boolean) {
    XIAOMI("Xiaomi / Redmi / POCO (MIUI / HyperOS)", true),
    OPPO("OPPO (ColorOS)", true),
    REALME("realme (realme UI)", true),
    VIVO("vivo / iQOO (Funtouch / OriginOS)", true),
    ONEPLUS("OnePlus (OxygenOS / ColorOS)", true),
    SAMSUNG("Samsung (One UI)", true),
    GOOGLE_AOSP("Pixel / Stock Android", false),
    OTHER("Android Device", true)
}

data class ServiceHealthState(
    val isListening: Boolean = false,
    val hasMicPermission: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val isBatteryOptimizationIgnored: Boolean = false,
    val isAccessibilityEnabled: Boolean = false,
    val isDeviceAdminEnabled: Boolean = false,
    val isOverlayPermissionGranted: Boolean = false,
    val isDndAccessGranted: Boolean = false,
    val isFindPhoneActive: Boolean = false,
    val liveAudioLevel: Float = 0f,
    val isSpeechActive: Boolean = false,
    val lastTriggerLabel: String = "",
    val micRevokedError: Boolean = false
)

data class MatchResult(
    val action: CommandAction,
    val source: TriggerSource,
    val matchedPhrase: String,
    val confidence: Float,
    val latencyMs: Long
)
