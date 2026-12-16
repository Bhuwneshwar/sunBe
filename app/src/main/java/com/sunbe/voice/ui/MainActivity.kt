package com.sunbe.voice.ui

import android.Manifest
import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.sunbe.voice.R
import com.sunbe.voice.system.OemCompatibilityManager
import com.sunbe.voice.system.SunBeDeviceAdminReceiver
import com.sunbe.voice.ui.screens.CommandsScreen
import com.sunbe.voice.ui.screens.DashboardScreen
import com.sunbe.voice.ui.screens.LogsScreen
import com.sunbe.voice.ui.screens.ProtectionScreen
import com.sunbe.voice.ui.screens.SettingsScreen
import com.sunbe.voice.ui.theme.SunBeTheme

private enum class SunBeTab(
    val route: String,
    val labelRes: Int,
    val drawableRes: Int? = null,
    val vectorIcon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    HOME("home", R.string.nav_dashboard, vectorIcon = Icons.Default.Home),
    COMMANDS("commands", R.string.nav_commands, drawableRes = R.drawable.ic_graphic_eq),
    PROTECTION("protection", R.string.nav_protection, drawableRes = R.drawable.ic_security),
    LOGS("logs", R.string.nav_logs, drawableRes = R.drawable.ic_history),
    SETTINGS("settings", R.string.nav_settings, vectorIcon = Icons.Default.Settings)
}

class MainActivity : AppCompatActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshSystemHealth()
    }

    private val ringtonePickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            viewModel.updateSettings { it.copy(findPhoneRingtoneUri = uri?.toString().orEmpty()) }
            viewModel.showMessage("Custom Find Phone ringtone updated.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            SunBeTheme(darkThemeMode = state.settings.darkThemeMode) {
                SunBeRootScaffold(
                    state = state,
                    viewModel = viewModel,
                    onRequestMic = { requestAudioAndNotifPermissions() },
                    onRequestBattery = { startActivitySafe(OemCompatibilityManager.batteryOptimizationIntent(this)) },
                    onOpenAccessibility = { startActivitySafe(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                    onRequestDeviceAdmin = { launchDeviceAdminPrompt() },
                    onRequestOverlay = {
                        startActivitySafe(
                            Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:$packageName")
                            )
                        )
                    },
                    onRequestDnd = { startActivitySafe(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) },
                    onOpenOemAutoStart = { OemCompatibilityManager.openOemAutoStartSettings(this) },
                    onPickRingtone = { launchRingtonePicker(state.settings.findPhoneRingtoneUri) },
                    onPreviewLockOverlay = { startActivity(Intent(this, LockOverlayActivity::class.java)) }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshSystemHealth()
    }

    private fun requestAudioAndNotifPermissions() {
        val perms = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        micPermissionLauncher.launch(perms)
    }

    private fun launchDeviceAdminPrompt() {
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, SunBeDeviceAdminReceiver.componentName(this@MainActivity))
            putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, getString(R.string.device_admin_description))
        }
        startActivitySafe(intent)
    }

    private fun launchRingtonePicker(currentUri: String) {
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            if (currentUri.isNotBlank()) {
                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(currentUri))
            }
        }
        ringtonePickerLauncher.launch(intent)
    }

    private fun startActivitySafe(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: Exception) {
            viewModel.showMessage("Settings screen unavailable on this ROM.")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SunBeRootScaffold(
    state: MainUiState,
    viewModel: MainViewModel,
    onRequestMic: () -> Unit,
    onRequestBattery: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onRequestDeviceAdmin: () -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestDnd: () -> Unit,
    onOpenOemAutoStart: () -> Unit,
    onPickRingtone: () -> Unit,
    onPreviewLockOverlay: () -> Unit
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "sunBe",
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentDestination = navBackStackEntry?.destination
            NavigationBar {
                SunBeTab.entries.forEach { tab ->
                    val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            if (tab.vectorIcon != null) {
                                Icon(tab.vectorIcon, contentDescription = null)
                            } else if (tab.drawableRes != null) {
                                Icon(painterResource(tab.drawableRes), contentDescription = null)
                            }
                        },
                        label = { Text(stringResource(tab.labelRes)) }
                    )
                }
            }
        }
    ) { paddingValues ->
        Box(modifier = Modifier.padding(paddingValues)) {
            NavHost(
                navController = navController,
                startDestination = SunBeTab.HOME.route
            ) {
                composable(SunBeTab.HOME.route) {
                    DashboardScreen(
                        state = state,
                        onToggleListening = viewModel::toggleListening,
                        onRequestMicPermission = onRequestMic,
                        onRequestBatteryOptimization = onRequestBattery,
                        onOpenAccessibility = onOpenAccessibility,
                        onOpenOemAutoStart = onOpenOemAutoStart,
                        onTestAction = viewModel::testAction,
                        onStopFindPhone = viewModel::stopFindPhoneAlert
                    )
                }
                composable(SunBeTab.COMMANDS.route) {
                    CommandsScreen(
                        state = state,
                        onAddPhrase = viewModel::addCustomPhrase,
                        onTogglePhrase = viewModel::setPhraseEnabled,
                        onDeletePhrase = viewModel::deletePhrase,
                        onOpenTrainer = viewModel::openTrainer,
                        onCloseTrainer = viewModel::closeTrainer,
                        onRecordSample = viewModel::recordTrainingSample,
                        onSaveSamples = viewModel::saveTrainingSamples,
                        onSwitchProfile = viewModel::switchProfile,
                        onCreateProfile = viewModel::createProfile
                    )
                }
                composable(SunBeTab.PROTECTION.route) {
                    ProtectionScreen(
                        state = state,
                        onUpdateSettings = viewModel::updateSettings,
                        onSetLockMethod = viewModel::setLockMethod,
                        onSetClapSensitivity = viewModel::setClapSensitivity,
                        onSetVoiceSensitivity = viewModel::setVoiceSensitivity,
                        onSavePin = viewModel::saveOverlayPin,
                        onOpenAccessibility = onOpenAccessibility,
                        onRequestDeviceAdmin = onRequestDeviceAdmin,
                        onRequestOverlayPermission = onRequestOverlay,
                        onRequestDndAccess = onRequestDnd,
                        onPickRingtone = onPickRingtone,
                        onPreviewLockOverlay = onPreviewLockOverlay
                    )
                }
                composable(SunBeTab.LOGS.route) {
                    LogsScreen(
                        state = state,
                        onClearLogs = viewModel::clearLogs
                    )
                }
                composable(SunBeTab.SETTINGS.route) {
                    SettingsScreen(
                        state = state,
                        onUpdateSettings = viewModel::updateSettings,
                        onChangeLanguage = viewModel::setAppLanguage,
                        onRequestBatteryOptimization = onRequestBattery,
                        onOpenOemAutoStart = onOpenOemAutoStart
                    )
                }
            }
        }
    }
}
