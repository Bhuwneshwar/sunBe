package com.sunbe.voice.ui

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sunbe.voice.R
import com.sunbe.voice.SunBeApp
import com.sunbe.voice.audio.OfflineSpeechMatcher
import com.sunbe.voice.domain.model.CommandAction
import com.sunbe.voice.system.VoiceMonitorService
import com.sunbe.voice.ui.theme.CoralAlert
import com.sunbe.voice.ui.theme.DeepObsidian
import com.sunbe.voice.ui.theme.SolarAmber
import com.sunbe.voice.ui.theme.SunBeTheme
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LockOverlayActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        activeRef = WeakReference(this)
        configureLockFlags()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Keep lock overlay active until unlocked via voice or PIN
            }
        })

        val app = application as SunBeApp
        val repo = app.container.repository

        setContent {
            SunBeTheme(darkThemeMode = 1, dynamicColor = false) {
                val scope = rememberCoroutineScope()
                var pinInput by remember { mutableStateOf("") }
                var errorText by remember { mutableStateOf("") }
                var asrStatus by remember { mutableStateOf("Say your trained Unlock phrase or use PIN") }
                var hasPinSet by remember { mutableStateOf(false) }

                LaunchedEffect(Unit) {
                    val settings = repo.getSettings()
                    hasPinSet = settings.overlayPinHash.isNotBlank()
                    app.container.lockManager.dismissOverlayEvents.collect {
                        finish()
                    }
                }

                val timeStr = remember {
                    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(DeepObsidian)
                        .padding(horizontal = 24.dp, vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Lock, null, tint = SolarAmber, modifier = Modifier.size(32.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(timeStr, fontSize = 52.sp, fontWeight = FontWeight.Light, color = MaterialTheme.colorScheme.onBackground)
                        Text("sunBe Voice Guard", style = MaterialTheme.typography.titleMedium, color = SolarAmber)
                        Spacer(Modifier.height(8.dp))
                        Text(asrStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    // PIN Dots
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (pinInput.isEmpty()) (if (hasPinSet) "Enter PIN" else "No PIN set (tap Unlock)")
                            else "•".repeat(pinInput.length),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        if (errorText.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(errorText, color = CoralAlert, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    // Keypad
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        val rows = listOf(
                            listOf("1", "2", "3"),
                            listOf("4", "5", "6"),
                            listOf("7", "8", "9")
                        )
                        rows.forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                row.forEach { digit ->
                                    FilledTonalButton(
                                        onClick = {
                                            if (pinInput.length < 6) {
                                                pinInput += digit
                                                errorText = ""
                                            }
                                        },
                                        shape = CircleShape,
                                        modifier = Modifier.size(68.dp)
                                    ) {
                                        Text(digit, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            OutlinedButton(
                                onClick = {
                                    // Trigger one-shot offline ASR check
                                    scope.launch {
                                        val settings = repo.getSettings()
                                        val phrases = repo.getActiveEnabledPhrases()
                                            .filter { it.action == CommandAction.UNLOCK_SCREEN }
                                        if (phrases.isEmpty()) {
                                            asrStatus = "No unlock phrases configured."
                                            return@launch
                                        }
                                        asrStatus = "Listening offline ASR..."
                                        VoiceMonitorService.setRecordingPause(this@LockOverlayActivity, true)
                                        OfflineSpeechMatcher(this@LockOverlayActivity).listenOnce(
                                            languageTag = settings.appLanguage.tag,
                                            phrases = phrases,
                                            onResult = { match ->
                                                VoiceMonitorService.setRecordingPause(this@LockOverlayActivity, false)
                                                if (match != null && match.action == CommandAction.UNLOCK_SCREEN) {
                                                    finish()
                                                } else {
                                                    asrStatus = "Phrase did not match. Try again or enter PIN."
                                                }
                                            },
                                            onError = { err ->
                                                VoiceMonitorService.setRecordingPause(this@LockOverlayActivity, false)
                                                asrStatus = "ASR: $err (use trained voice or PIN)"
                                            }
                                        )
                                    }
                                },
                                shape = CircleShape,
                                modifier = Modifier.size(68.dp)
                            ) {
                                Icon(painterResource(R.drawable.ic_mic), contentDescription = "Voice Verify")
                            }

                            FilledTonalButton(
                                onClick = {
                                    if (pinInput.length < 6) {
                                        pinInput += "0"
                                        errorText = ""
                                    }
                                },
                                shape = CircleShape,
                                modifier = Modifier.size(68.dp)
                            ) {
                                Text("0", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                            }

                            OutlinedButton(
                                onClick = { if (pinInput.isNotEmpty()) pinInput = pinInput.dropLast(1) },
                                shape = CircleShape,
                                modifier = Modifier.size(68.dp)
                            ) {
                                Icon(painterResource(R.drawable.ic_backspace), contentDescription = "Backspace")
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    if (repo.verifyOverlayPin(pinInput)) {
                                        finish()
                                    } else {
                                        errorText = "Incorrect PIN"
                                        pinInput = ""
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) {
                            Text("Unlock")
                        }
                    }
                }
            }
        }
    }

    private fun configureLockFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            km.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    override fun onDestroy() {
        if (activeRef?.get() === this) activeRef = null
        super.onDestroy()
    }

    companion object {
        private var activeRef: WeakReference<LockOverlayActivity>? = null

        fun requestDismiss() {
            activeRef?.get()?.runOnUiThread {
                activeRef?.get()?.finish()
            }
        }
    }
}
