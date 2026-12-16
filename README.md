# sunBe — Privacy-First Voice Screen Lock & Find Phone

`sunBe` is an offline-first Android application built with Kotlin, Jetpack Compose (Material 3 / Material You), Room, WorkManager, and on-device audio DSP.

## Key Features
- **100% On-Device Audio Processing**: No `android.permission.INTERNET` declared; zero cloud audio uploads.
- **Custom Natural-Language Voice Commands**: Train 1–3 voice samples per phrase for **Lock Screen**, **Unlock Screen**, and **Find My Phone** using on-device 13-band CMVN MFCC + Sakoe-Chiba banded DTW (`MfccDtwEngine`), plus optional on-device `SpeechRecognizer` assist (`OfflineSpeechMatcher`).
- **Double-Clap / Snap Detection**: Real-time transient crest-factor + high-frequency ratio + decay DSP (`ClapSnapDetector`) with Low/Medium/High sensitivity.
- **Find Phone Alert**: Alarm-stream loud ringtone, custom ringtone picker, waveform vibration, blinking camera torch, and full-screen strobe (`FindPhoneController`, `FindPhoneAlertActivity`).
- **Smart Lock & Unlock**: Prefers `AccessibilityService` (`GLOBAL_ACTION_LOCK_SCREEN` on Android 9+) to preserve biometric unlock, with `DeviceAdmin` fallback and an optional Voice + salted SHA-256 PIN overlay (`LockOverlayActivity`).
- **OEM & Battery Resilience**: Foreground service (`microphone`), `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` receiver, `WorkManager` watchdog, Quick Settings tile, Home screen widget, and OEM AutoStart deep links (Xiaomi/HyperOS, OPPO, realme, vivo, OnePlus, Samsung).
- **Bilingual UI**: English & Hindi (`values-hi`).

## Download APK
- Pre-built debug APK: [`releases/sunBe-debug.apk`](releases/sunBe-debug.apk) (or check **GitHub Releases**)

## Build
```bash
./build.sh assembleDebug
./build.sh testDebugUnitTest
```
