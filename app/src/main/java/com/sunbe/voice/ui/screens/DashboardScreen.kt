package com.sunbe.voice.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sunbe.voice.R
import com.sunbe.voice.domain.model.AppLanguage
import com.sunbe.voice.domain.model.CommandAction
import com.sunbe.voice.system.OemCompatibilityManager
import com.sunbe.voice.ui.MainUiState
import com.sunbe.voice.ui.components.AudioVisualizerBar
import com.sunbe.voice.ui.components.HealthStatusRow
import com.sunbe.voice.ui.components.SectionCard
import com.sunbe.voice.ui.components.StatusPill
import com.sunbe.voice.ui.theme.CoralAlert
import com.sunbe.voice.ui.theme.EmeraldGuard
import com.sunbe.voice.ui.theme.SolarAmber

@Composable
fun DashboardScreen(
    state: MainUiState,
    onToggleListening: (Boolean) -> Unit,
    onRequestMicPermission: () -> Unit,
    onRequestBatteryOptimization: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenOemAutoStart: () -> Unit,
    onTestAction: (CommandAction) -> Unit,
    onStopFindPhone: () -> Unit
) {
    val isHindi = state.settings.appLanguage == AppLanguage.HINDI
    val health = state.health
    val trainedCount = state.phrases.count { it.isVoiceTrained && it.isEnabled }
    val oem = OemCompatibilityManager.detectOem()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Active Find Phone Alert Banner
        if (health.isFindPhoneActive) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = CoralAlert.copy(alpha = 0.18f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Notifications, null, tint = CoralAlert, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (isHindi) "फ़ोन खोजें अलर्ट सक्रिय है!" else "Find My Phone Alert Active!",
                            fontWeight = FontWeight.Bold,
                            color = CoralAlert
                        )
                        Text(
                            if (isHindi) "अलार्म और फ्लैश बंद करने के लिए दबाएं" else "Tap Stop to silence alarm & torch",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Button(
                        onClick = onStopFindPhone,
                        colors = ButtonDefaults.buttonColors(containerColor = CoralAlert)
                    ) {
                        Icon(painterResource(R.drawable.ic_stop_circle), null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isHindi) "रोकें" else "Stop")
                    }
                }
            }
        }

        // Graceful degradation alert if mic permission is missing/revoked
        if (health.micRevokedError || !health.hasMicPermission) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SolarAmber.copy(alpha = 0.16f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(painterResource(R.drawable.ic_mic_off), null, tint = SolarAmber)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (isHindi) "माइक्रोफ़ोन अनुमति आवश्यक है" else "Microphone permission required",
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (isHindi) "sunBe पूरी तरह ऑफ़लाइन सुनने के लिए माइक का उपयोग करता है।"
                            else "sunBe processes all audio locally on-device with zero network access.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    FilledTonalButton(onClick = onRequestMicPermission) {
                        Text(if (isHindi) "अनुमति दें" else "Grant")
                    }
                }
            }
        }

        // Hero Guard Card
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (health.isListening) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                else MaterialTheme.colorScheme.surface
            )
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(if (health.isListening) R.drawable.ic_mic else R.drawable.ic_mic_off),
                        contentDescription = null,
                        tint = if (health.isListening) EmeraldGuard else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(30.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (health.isListening) {
                                if (isHindi) "sunBe गार्ड सक्रिय" else "sunBe Guard Active"
                            } else {
                                if (isHindi) "sunBe गार्ड रुका हुआ है" else "sunBe Guard Paused"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${state.activeProfile?.name ?: "Primary Voice"} • $trainedCount ${if (isHindi) "प्रशिक्षित वाक्यांश" else "trained phrases"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.settings.listeningEnabled,
                        onCheckedChange = onToggleListening
                    )
                }

                Spacer(Modifier.height(14.dp))
                AudioVisualizerBar(
                    level = health.liveAudioLevel,
                    isListening = health.isListening,
                    isSpeechActive = health.isSpeechActive
                )
                Spacer(Modifier.height(12.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    StatusPill(
                        label = if (isHindi) "100% ऑफ़लाइन" else "100% On-Device",
                        active = true
                    )
                    StatusPill(
                        label = if (state.settings.clapDetectionEnabled) {
                            if (isHindi) "ताली: चालू" else "Clap: ON"
                        } else {
                            if (isHindi) "ताली: बंद" else "Clap: OFF"
                        },
                        active = state.settings.clapDetectionEnabled,
                        activeColor = SolarAmber
                    )
                    if (health.isSpeechActive) {
                        StatusPill(
                            label = if (isHindi) "आवाज़ मिली" else "Voice VAD",
                            active = true,
                            activeColor = SolarAmber
                        )
                    }
                }

                if (health.lastTriggerLabel.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "${if (isHindi) "अंतिम ट्रिगर" else "Last trigger"}: ${health.lastTriggerLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Quick Test Controls
        SectionCard(
            title = if (isHindi) "त्वरित परीक्षण" else "Quick Actions & Test",
            subtitle = if (isHindi) "अपने लॉक, अनलॉक ओवरले और फ़ोन खोजें अलर्ट को जांचें" else "Verify lock, unlock overlay, and find-phone alert behavior"
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = { onTestAction(CommandAction.LOCK_SCREEN) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Lock, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isHindi) "लॉक" else "Lock")
                }
                FilledTonalButton(
                    onClick = { onTestAction(CommandAction.UNLOCK_SCREEN) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(painterResource(R.drawable.ic_lock_open), null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isHindi) "ओवरले" else "Overlay")
                }
                FilledTonalButton(
                    onClick = { onTestAction(CommandAction.FIND_PHONE) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(painterResource(R.drawable.ic_phone_android), null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isHindi) "खोजें" else "Find")
                }
            }
        }

        // System & OEM Readiness Checklist
        SectionCard(
            title = if (isHindi) "सिस्टम और OEM स्वास्थ्य" else "Reliability & OEM Health",
            subtitle = oem.displayName
        ) {
            HealthStatusRow(
                title = if (isHindi) "माइक्रोफ़ोन अनुमति" else "Microphone Access",
                subtitle = if (isHindi) "ऑन-डिवाइस वॉइस और ताली पहचान के लिए" else "Required for on-device voice & clap detection",
                granted = health.hasMicPermission,
                actionLabel = if (isHindi) "अनुमति" else "Grant",
                onAction = onRequestMicPermission
            )
            HealthStatusRow(
                title = if (isHindi) "स्मार्ट स्क्रीन लॉक (Accessibility)" else "Smart Screen Lock (Accessibility)",
                subtitle = if (isHindi) "फिंगरप्रिंट/फेस अनलॉक सुरक्षित रखता है" else "Locks screen without disabling biometric unlock",
                granted = health.isAccessibilityEnabled,
                actionLabel = if (isHindi) "खोलें" else "Enable",
                onAction = onOpenAccessibility
            )
            HealthStatusRow(
                title = if (isHindi) "बैटरी अनरिस्ट्रिक्टेड" else "Unrestricted Battery",
                subtitle = if (isHindi) "बैकग्राउंड में बंद होने से बचाता है" else "Prevents Doze & OEM task killers from stopping sunBe",
                granted = health.isBatteryOptimizationIgnored,
                actionLabel = if (isHindi) "सेट करें" else "Allow",
                onAction = onRequestBatteryOptimization
            )
            if (oem.requiresExtraAutostart) {
                Spacer(Modifier.height(8.dp))
                FilledTonalButton(
                    onClick = onOpenOemAutoStart,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(painterResource(R.drawable.ic_security), null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (isHindi) "${oem.displayName} ऑटो-स्टार्ट सेटिंग खोलें"
                        else "Open ${oem.name} AutoStart / Battery Settings"
                    )
                }
            }
        }
    }
}
