package com.sunbe.voice.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sunbe.voice.data.local.AppSettingsEntity
import com.sunbe.voice.domain.model.AppLanguage
import com.sunbe.voice.system.OemCompatibilityManager
import com.sunbe.voice.ui.MainUiState
import com.sunbe.voice.ui.components.SectionCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: MainUiState,
    onUpdateSettings: ((AppSettingsEntity) -> AppSettingsEntity) -> Unit,
    onChangeLanguage: (AppLanguage) -> Unit,
    onRequestBatteryOptimization: () -> Unit,
    onOpenOemAutoStart: () -> Unit
) {
    val s = state.settings
    val isHindi = s.appLanguage == AppLanguage.HINDI
    val oem = OemCompatibilityManager.detectOem()
    val checklist = OemCompatibilityManager.checklistForOem(oem, isHindi)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionCard(title = if (isHindi) "भाषा और थीम" else "Language & Appearance") {
            Text(
                if (isHindi) "ऐप की भाषा" else "App Language",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = s.appLanguage == lang,
                        onClick = { onChangeLanguage(lang) },
                        label = { Text(lang.displayName) }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                if (isHindi) "थीम मोड (Material You)" else "Theme Mode (Material You)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val modes = listOf(
                    0 to (if (isHindi) "सिस्टम" else "System"),
                    1 to (if (isHindi) "डार्क" else "Dark"),
                    2 to (if (isHindi) "लाइट" else "Light")
                )
                modes.forEach { (mode, label) ->
                    FilterChip(
                        selected = s.darkThemeMode == mode,
                        onClick = { onUpdateSettings { it.copy(darkThemeMode = mode) } },
                        label = { Text(label) }
                    )
                }
            }
        }

        SectionCard(
            title = if (isHindi) "बैटरी और OEM ऑटो-स्टार्ट गाइड" else "Battery & OEM AutoStart Guide",
            subtitle = oem.displayName
        ) {
            SettingSwitchRow(
                title = if (isHindi) "रीबूट के बाद ऑटो-स्टार्ट" else "Auto-Start After Device Reboot",
                subtitle = if (isHindi) "फोन रीस्टार्ट होने पर sunBe सेवा को पुनः शुरू करें" else "Restores VoiceMonitorService after reboot or app update",
                checked = s.autoStartOnBoot,
                onCheckedChange = { enabled -> onUpdateSettings { it.copy(autoStartOnBoot = enabled) } }
            )
            Spacer(Modifier.height(8.dp))
            checklist.forEachIndexed { idx, step ->
                Text(
                    text = "${idx + 1}. $step",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(vertical = 3.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Button(onClick = onOpenOemAutoStart, modifier = Modifier.fillMaxWidth()) {
                Text(if (isHindi) "OEM बैकग्राउंड सेटिंग खोलें" else "Open OEM AutoStart / Power Settings")
            }
            if (!state.health.isBatteryOptimizationIgnored) {
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = onRequestBatteryOptimization, modifier = Modifier.fillMaxWidth()) {
                    Text(if (isHindi) "बैटरी ऑप्टिमाइज़ेशन छूट दें" else "Ignore Battery Optimizations")
                }
            }
        }

        SectionCard(
            title = if (isHindi) "गोपनीयता नीति (Privacy First)" else "Privacy-First Architecture"
        ) {
            Text(
                text = if (isHindi) {
                    "• sunBe के AndroidManifest में INTERNET अनुमति नहीं है।\n" +
                        "• आपकी आवाज़ के MFCC टेम्पलेट, लॉग और PIN हैश केवल आपके फ़ोन के एन्क्रिप्टेड ऐप स्टोरेज (Room DB) में रहते हैं।\n" +
                        "• कोई ऑडियो रिकॉर्डिंग सेव या क्लाउड पर अपलोड नहीं की जाती।"
                } else {
                    "• Zero Network Permission: sunBe does not declare android.permission.INTERNET.\n" +
                        "• 100% On-Device DSP: Continuous listening, VAD, Clap/Snap DSP, and MFCC-DTW phrase matching run locally in memory.\n" +
                        "• Minimal Local Storage: Only compact numeric MFCC templates, salted SHA-256 PIN hash, and command timestamps are stored in local Room DB. Raw audio is never persisted."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
