package com.sunbe.voice.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.sunbe.voice.data.local.AppSettingsEntity
import com.sunbe.voice.domain.model.AppLanguage
import com.sunbe.voice.domain.model.LockMethod
import com.sunbe.voice.domain.model.SensitivityLevel
import com.sunbe.voice.ui.MainUiState
import com.sunbe.voice.ui.components.SectionCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProtectionScreen(
    state: MainUiState,
    onUpdateSettings: ((AppSettingsEntity) -> AppSettingsEntity) -> Unit,
    onSetLockMethod: (LockMethod) -> Unit,
    onSetClapSensitivity: (SensitivityLevel) -> Unit,
    onSetVoiceSensitivity: (SensitivityLevel) -> Unit,
    onSavePin: (String) -> Unit,
    onOpenAccessibility: () -> Unit,
    onRequestDeviceAdmin: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestDndAccess: () -> Unit,
    onPickRingtone: () -> Unit,
    onPreviewLockOverlay: () -> Unit
) {
    val s = state.settings
    val h = state.health
    val isHindi = s.appLanguage == AppLanguage.HINDI
    var showPinDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionCard(
            title = if (isHindi) "लॉक और अनलॉक रणनीति" else "Lock & Unlock Strategy",
            subtitle = if (isHindi) "Android पर विश्वसनीय लॉक और बायोमेट्रिक सुरक्षा" else "Android 9+ Accessibility Lock preserves Fingerprint & Face Unlock"
        ) {
            LockMethodOption(
                selected = s.lockMethod == LockMethod.ACCESSIBILITY_PREFERRED,
                title = if (isHindi) "Accessibility स्मार्ट लॉक (सुझावित)" else "Accessibility Smart Lock (Recommended)",
                desc = if (isHindi) "बायोमेट्रिक्स बिना तोड़े स्क्रीन लॉक करता है" else "Locks screen cleanly while keeping biometric unlock working",
                onClick = { onSetLockMethod(LockMethod.ACCESSIBILITY_PREFERRED) }
            )
            LockMethodOption(
                selected = s.lockMethod == LockMethod.DEVICE_ADMIN_FALLBACK,
                title = if (isHindi) "Device Admin फ़ॉलबैक" else "Device Admin Fallback",
                desc = if (isHindi) "सिस्टम स्तर लॉक (अधिकांश डिवाइस पर बाद में PIN मांग सकता है)" else "Hardware policy lock (may require PIN after lock on some OEMs)",
                onClick = { onSetLockMethod(LockMethod.DEVICE_ADMIN_FALLBACK) }
            )
            LockMethodOption(
                selected = s.lockMethod == LockMethod.CUSTOM_OVERLAY_ONLY,
                title = if (isHindi) "केवल sunBe वॉइस+PIN ओवरले" else "sunBe Voice + PIN Overlay Only",
                desc = if (isHindi) "कस्टम ओवरले लॉक स्क्रीन ताकि वॉइस से तुरंत अनलॉक हो" else "Shows sunBe lock screen so voice unlock dismisses immediately",
                onClick = { onSetLockMethod(LockMethod.CUSTOM_OVERLAY_ONLY) }
            )

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onOpenAccessibility, modifier = Modifier.weight(1f)) {
                    Text(if (h.isAccessibilityEnabled) "Accessibility ✓" else "Accessibility")
                }
                OutlinedButton(onClick = onRequestDeviceAdmin, modifier = Modifier.weight(1f)) {
                    Text(if (h.isDeviceAdminEnabled) "Admin ✓" else "Device Admin")
                }
            }

            Spacer(Modifier.height(10.dp))
            SettingSwitchRow(
                title = if (isHindi) "वॉइस+PIN ओवरले लॉक स्क्रीन" else "Voice + PIN Overlay Lock Screen",
                subtitle = if (isHindi) "आपातकालीन अनलॉक के लिए स्थानीय SHA-256 PIN" else "Local salted SHA-256 fallback PIN for reliable unlock",
                checked = s.overlayLockEnabled,
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(overlayLockEnabled = enabled) } }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { showPinDialog = true }, modifier = Modifier.weight(1f)) {
                    Text(if (s.overlayPinHash.isBlank()) "Set Fallback PIN" else "Change PIN")
                }
                OutlinedButton(onClick = onPreviewLockOverlay, modifier = Modifier.weight(1f)) {
                    Text(if (isHindi) "ओवरले देखें" else "Preview Lock")
                }
            }
            if (!h.isOverlayPermissionGranted) {
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = onRequestOverlayPermission, modifier = Modifier.fillMaxWidth()) {
                    Text(if (isHindi) "ओवरले अनुमति (Display over other apps) दें" else "Grant Display Over Other Apps")
                }
            }
        }

        SectionCard(
            title = if (isHindi) "ताली और वॉइस संवेदनशीलता" else "Clap / Snap & Voice Sensitivity"
        ) {
            SettingSwitchRow(
                title = if (isHindi) "डबल ताली / चुटकी पहचान" else "Double Clap / Snap Detection",
                subtitle = if (isHindi) "दो बार ताली बजाकर फ़ोन खोजें अलार्म चालू करें" else "Clap twice within 1 second to trigger Find Phone",
                checked = s.clapDetectionEnabled,
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(clapDetectionEnabled = enabled) } }
            )
            Text(
                if (isHindi) "ताली संवेदनशीलता" else "Clap Sensitivity",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SensitivityLevel.entries.forEach { lvl ->
                    FilterChip(
                        selected = s.clapSensitivity == lvl,
                        onClick = { onSetClapSensitivity(lvl) },
                        label = { Text(lvl.label) }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                if (isHindi) "वॉइस मिलान संवेदनशीलता (MFCC-DTW)" else "Voice Match Sensitivity (MFCC-DTW)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SensitivityLevel.entries.forEach { lvl ->
                    FilterChip(
                        selected = s.voiceSensitivity == lvl,
                        onClick = { onSetVoiceSensitivity(lvl) },
                        label = { Text(lvl.label) }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            SettingSwitchRow(
                title = if (isHindi) "ऑफ़लाइन स्पीच असिस्ट (Lock Overlay)" else "Offline ASR Assist (Unlock Overlay)",
                subtitle = if (isHindi) "Android के ऑन-डिवाइस SpeechRecognizer का उपयोग करें" else "Uses Android on-device SpeechRecognizer for natural phrases on lock screen",
                checked = s.offlineAsrAssistEnabled,
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(offlineAsrAssistEnabled = enabled) } }
            )
        }

        SectionCard(
            title = if (isHindi) "फ़ोन खोजें अलर्ट विकल्प" else "Find My Phone Alert Behavior"
        ) {
            SettingSwitchRow(
                title = if (isHindi) "अधिकतम अलार्म वॉल्यूम" else "Force Max Alarm Volume",
                subtitle = if (isHindi) "साइलेंट मोड में भी तेज़ घंटी बजाता है" else "Uses ALARM audio stream even in silent/vibrate mode",
                checked = s.findPhoneMaxVolume,
                onCheckedChange = { v -> onUpdateSettings { it.copy(findPhoneMaxVolume = v) } }
            )
            SettingSwitchRow(
                title = if (isHindi) "कैमरा टॉर्च ब्लिंक" else "Flashlight Strobe Blink",
                subtitle = if (isHindi) "अंधेरे में फ़ोन खोजने के लिए टॉर्च चमकाएं" else "Blinks rear camera torch during alert",
                checked = s.findPhoneFlashlight,
                onCheckedChange = { v -> onUpdateSettings { it.copy(findPhoneFlashlight = v) } }
            )
            SettingSwitchRow(
                title = if (isHindi) "स्क्रीन फ्लैश" else "Full-Screen Flash Alert",
                subtitle = if (isHindi) "स्क्रीन को तेज़ रंग में चमकाएं" else "Opens high-contrast strobe screen with large Stop button",
                checked = s.findPhoneScreenStrobe,
                onCheckedChange = { v -> onUpdateSettings { it.copy(findPhoneScreenStrobe = v) } }
            )
            SettingSwitchRow(
                title = if (isHindi) "तेज़ वाइब्रेशन" else "Strong Vibration Waveform",
                subtitle = if (isHindi) "अलार्म प्राथमिकता वाला कंपन पैटर्न" else "Alarm-priority vibration pattern",
                checked = s.findPhoneVibrate,
                onCheckedChange = { v -> onUpdateSettings { it.copy(findPhoneVibrate = v) } }
            )

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onPickRingtone, modifier = Modifier.weight(1f)) {
                    Text(if (s.findPhoneRingtoneUri.isBlank()) "Custom Ringtone" else "Ringtone Set ✓")
                }
                if (!h.isDndAccessGranted) {
                    OutlinedButton(onClick = onRequestDndAccess, modifier = Modifier.weight(1f)) {
                        Text("DND Access")
                    }
                }
            }
        }
    }

    if (showPinDialog) {
        var pinInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text(if (isHindi) "फ़ॉलबैक PIN सेट करें" else "Set Fallback Overlay PIN") },
            text = {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pinInput = it },
                    label = { Text("4–6 digits") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSavePin(pinInput)
                        showPinDialog = false
                    },
                    enabled = pinInput.length >= 4
                ) { Text(if (isHindi) "सहेजें" else "Save PIN") }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun LockMethodOption(
    selected: Boolean,
    title: String,
    desc: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
