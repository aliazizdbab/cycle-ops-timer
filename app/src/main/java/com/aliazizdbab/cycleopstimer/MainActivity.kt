package com.aliazizdbab.cycleopstimer

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ListAlt
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aliazizdbab.cycleopstimer.model.PhaseColorTag
import com.aliazizdbab.cycleopstimer.model.SessionReportFormatter
import com.aliazizdbab.cycleopstimer.model.TimerPreset
import com.aliazizdbab.cycleopstimer.model.TimerRunStatus
import com.aliazizdbab.cycleopstimer.model.TimerSessionRecord
import com.aliazizdbab.cycleopstimer.ui.components.UpdateDialog
import com.aliazizdbab.cycleopstimer.ui.screens.HistoryScreen
import com.aliazizdbab.cycleopstimer.ui.screens.PresetEditorScreen
import java.io.File
import java.util.Locale
import com.aliazizdbab.cycleopstimer.ui.screens.PresetsScreen
import com.aliazizdbab.cycleopstimer.ui.screens.SettingsScreen
import com.aliazizdbab.cycleopstimer.ui.screens.TimerScreen
import com.aliazizdbab.cycleopstimer.ui.theme.CycleOpsTheme
import com.aliazizdbab.cycleopstimer.ui.theme.IndustrialColors
import com.aliazizdbab.cycleopstimer.ui.theme.toColor
import com.aliazizdbab.cycleopstimer.viewmodel.MainViewModel

private enum class MainTab {
    TIMER, PRESETS, HISTORY, SETTINGS
}

class MainActivity : AppCompatActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* handled dynamically on settings resume */ }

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
            if (uri != null) {
                val title = runCatching { RingtoneManager.getRingtone(this, uri)?.getTitle(this) }.getOrNull()
                viewModel.setCustomRingtone(uri.toString(), title)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_ALARM
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()

        setContent {
            CycleOpsAppRoot(
                viewModel = viewModel,
                onWindowFlagsChanged = { keepScreenOn, showWhenLocked ->
                    applyWindowFlags(keepScreenOn, showWhenLocked)
                },
                onInstallApk = { file ->
                    val intent = viewModel.updateManager.createInstallApkIntent(file)
                    startActivity(intent)
                },
                onOpenUnknownSourcesSettings = {
                    startActivity(viewModel.updateManager.createUnknownSourcesSettingsIntent())
                },
                onRequestNotificationPermission = {
                    requestOrOpenNotificationSettings()
                },
                onPickPhoneRingtone = { currentUri ->
                    launchPhoneRingtonePicker(currentUri)
                },
                onShareSessionText = { session ->
                    shareSessionTextReport(session)
                },
                onExportSessionCsv = { session ->
                    exportSessionCsvReport(session)
                }
            )
        }
    }

    private fun shareSessionTextReport(session: TimerSessionRecord) {
        val isArabic = Locale.getDefault().language.equals("ar", ignoreCase = true) ||
            resources.configuration.locales[0]?.language.equals("ar", ignoreCase = true)
        val report = SessionReportFormatter.formatPlainTextReport(session, isArabic = isArabic)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "${session.presetName} — Cycle Ops Timer")
            putExtra(Intent.EXTRA_TEXT, report)
        }
        startActivity(Intent.createChooser(intent, getString(R.string.history_share_chooser)))
    }

    private fun exportSessionCsvReport(session: TimerSessionRecord) {
        runCatching {
            val exportsDir = File(cacheDir, "exports").apply { mkdirs() }
            val safePreset = session.presetName.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "session" }
            val file = File(exportsDir, "CycleOps_${safePreset}_${session.startedAtMs}.csv")
            file.writeText(SessionReportFormatter.formatCsvReport(session))
            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "${session.presetName} CSV Log")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, getString(R.string.history_export_csv)))
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.reinitializeTtsIfNeeded()
    }

    private fun launchPhoneRingtonePicker(currentUriString: String?) {
        val existingUri = currentUriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, getString(R.string.pick_phone_ringtone))
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri)
        }
        runCatching { ringtonePickerLauncher.launch(intent) }
    }

    private fun applyWindowFlags(keepScreenOn: Boolean, showWhenLocked: Boolean) {
        if (keepScreenOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(showWhenLocked)
        } else {
            @Suppress("DEPRECATION")
            if (showWhenLocked) {
                window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun requestOrOpenNotificationSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                if (shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                    }
                    runCatching { startActivity(intent) }.onFailure {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }
        }
    }
}

@Composable
private fun CycleOpsAppRoot(
    viewModel: MainViewModel,
    onWindowFlagsChanged: (keepScreenOn: Boolean, showWhenLocked: Boolean) -> Unit,
    onInstallApk: (java.io.File) -> Unit,
    onOpenUnknownSourcesSettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onPickPhoneRingtone: (String?) -> Unit,
    onShareSessionText: (TimerSessionRecord) -> Unit,
    onExportSessionCsv: (TimerSessionRecord) -> Unit
) {
    val timerState by viewModel.timerState.collectAsStateWithLifecycle()
    val presets by viewModel.presets.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val updateUiState by viewModel.updateUiState.collectAsStateWithLifecycle()
    val isTtsReady by viewModel.isTtsReady.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(MainTab.TIMER) }
    var editingPreset by remember { mutableStateOf<TimerPreset?>(null) }
    var isCreatingPreset by remember { mutableStateOf(false) }

    val activeAccent = (timerState.currentPhase?.colorTag ?: PhaseColorTag.GREEN).toColor()
    val isActiveRun = timerState.status == TimerRunStatus.RUNNING || timerState.status == TimerRunStatus.PAUSED

    LaunchedEffect(settings.keepScreenOn, settings.showOverLockScreen, timerState.status) {
        val shouldKeepAwake = settings.keepScreenOn && timerState.status == TimerRunStatus.RUNNING
        val shouldShowOverLock = settings.showOverLockScreen && isActiveRun
        onWindowFlagsChanged(shouldKeepAwake, shouldShowOverLock)
    }

    CycleOpsTheme(accentColor = activeAccent) {
        if (isCreatingPreset || editingPreset != null) {
            PresetEditorScreen(
                initialPreset = editingPreset,
                globalSettings = settings,
                onCancel = {
                    isCreatingPreset = false
                    editingPreset = null
                },
                onSave = { saved ->
                    val selectImmediately = isCreatingPreset
                    viewModel.savePreset(saved, selectAfterSave = selectImmediately)
                    isCreatingPreset = false
                    editingPreset = null
                    if (selectImmediately) {
                        currentTab = MainTab.TIMER
                    }
                }
            )
        } else {
            Scaffold(
                containerColor = IndustrialColors.Background,
                bottomBar = {
                    NavigationBar(
                        containerColor = IndustrialColors.Surface,
                        contentColor = IndustrialColors.TextPrimary
                    ) {
                        NavigationBarItem(
                            selected = currentTab == MainTab.TIMER,
                            onClick = { currentTab = MainTab.TIMER },
                            icon = { Icon(Icons.Rounded.Timer, contentDescription = null) },
                            label = { Text(stringResource(R.string.nav_timer)) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = activeAccent,
                                selectedTextColor = activeAccent,
                                indicatorColor = activeAccent.copy(alpha = 0.16f),
                                unselectedIconColor = IndustrialColors.TextSecondary,
                                unselectedTextColor = IndustrialColors.TextSecondary
                            )
                        )
                        NavigationBarItem(
                            selected = currentTab == MainTab.PRESETS,
                            onClick = { currentTab = MainTab.PRESETS },
                            icon = { Icon(Icons.AutoMirrored.Rounded.ListAlt, contentDescription = null) },
                            label = { Text(stringResource(R.string.nav_presets)) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = activeAccent,
                                selectedTextColor = activeAccent,
                                indicatorColor = activeAccent.copy(alpha = 0.16f),
                                unselectedIconColor = IndustrialColors.TextSecondary,
                                unselectedTextColor = IndustrialColors.TextSecondary
                            )
                        )
                        NavigationBarItem(
                            selected = currentTab == MainTab.HISTORY,
                            onClick = { currentTab = MainTab.HISTORY },
                            icon = { Icon(Icons.Rounded.History, contentDescription = null) },
                            label = { Text(stringResource(R.string.nav_history)) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = activeAccent,
                                selectedTextColor = activeAccent,
                                indicatorColor = activeAccent.copy(alpha = 0.16f),
                                unselectedIconColor = IndustrialColors.TextSecondary,
                                unselectedTextColor = IndustrialColors.TextSecondary
                            )
                        )
                        NavigationBarItem(
                            selected = currentTab == MainTab.SETTINGS,
                            onClick = { currentTab = MainTab.SETTINGS },
                            icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                            label = { Text(stringResource(R.string.nav_settings)) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = activeAccent,
                                selectedTextColor = activeAccent,
                                indicatorColor = activeAccent.copy(alpha = 0.16f),
                                unselectedIconColor = IndustrialColors.TextSecondary,
                                unselectedTextColor = IndustrialColors.TextSecondary
                            )
                        )
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    when (currentTab) {
                        MainTab.TIMER -> {
                            val latestResumable = remember(sessions, timerState.preset.id) {
                                sessions.firstOrNull {
                                    it.presetId == timerState.preset.id && it.canResume
                                }
                            }
                            TimerScreen(
                                timerState = timerState,
                                presets = presets,
                                settings = settings,
                                updateUiState = updateUiState,
                                resumableSession = latestResumable,
                                onStartOrResume = viewModel::startOrResume,
                                onResumeFromHistorySession = viewModel::resumeFromSession,
                                onPause = viewModel::pause,
                                onReset = viewModel::reset,
                                onNextPhase = viewModel::nextPhase,
                                onPreviousPhase = viewModel::previousPhase,
                                onAdjustRemainingMillis = viewModel::adjustRemainingMillis,
                                onSelectPreset = viewModel::selectPreset,
                                onToggleKeepScreenOn = viewModel::setKeepScreenOn,
                                onOpenUpdateDialog = viewModel::openUpdateDialog
                            )
                        }

                        MainTab.PRESETS -> PresetsScreen(
                            presets = presets,
                            activePresetId = timerState.preset.id,
                            onSelectPreset = { preset ->
                                viewModel.selectPreset(preset)
                                currentTab = MainTab.TIMER
                            },
                            onCreatePreset = {
                                editingPreset = null
                                isCreatingPreset = true
                            },
                            onEditPreset = { preset ->
                                isCreatingPreset = false
                                editingPreset = preset
                            },
                            onDuplicatePreset = { preset ->
                                viewModel.duplicatePreset(preset.id)
                            },
                            onMovePreset = { id, moveUp ->
                                viewModel.movePreset(id, moveUp)
                            },
                            onDeletePreset = { preset, onCannotDeleteLast ->
                                viewModel.deletePreset(preset.id, onCannotDeleteLast)
                            }
                        )

                        MainTab.HISTORY -> HistoryScreen(
                            sessions = sessions,
                            onResumeSession = { session ->
                                viewModel.resumeFromSession(session.id)
                                currentTab = MainTab.TIMER
                            },
                            onUpdateNote = viewModel::updateSessionNote,
                            onDeleteSession = viewModel::deleteSession,
                            onClearAll = viewModel::clearHistory,
                            onShareTextReport = onShareSessionText,
                            onExportCsvReport = onExportSessionCsv
                        )

                        MainTab.SETTINGS -> SettingsScreen(
                            settings = settings,
                            isTtsReady = isTtsReady,
                            updateUiState = updateUiState,
                            onSetLanguage = viewModel::setLanguage,
                            onSetSoundEnabled = viewModel::setSoundEnabled,
                            onSetAlarmTone = viewModel::setAlarmTone,
                            onPickPhoneRingtone = { onPickPhoneRingtone(settings.customRingtoneUri) },
                            onSetOverrideAlarmVolume = viewModel::setOverrideAlarmVolume,
                            onSetAlertVolumePercent = viewModel::setAlertVolumePercent,
                            onSetVibrationEnabled = viewModel::setVibrationEnabled,
                            onSetTtsEnabled = viewModel::setTtsEnabled,
                            onSetCountdownBeepEnabled = viewModel::setCountdownBeepEnabled,
                            onSetKeepScreenOn = viewModel::setKeepScreenOn,
                            onSetShowOverLockScreen = viewModel::setShowOverLockScreen,
                            onSetAutoCheckUpdates = viewModel::setAutoCheckUpdatesOnLaunch,
                            onTestAlert = viewModel::testCurrentAlerts,
                            onCheckForUpdates = { viewModel.checkForUpdates(silent = false) },
                            onOpenUpdateDialog = viewModel::openUpdateDialog,
                            onRequestNotificationPermission = onRequestNotificationPermission
                        )
                    }
                }
            }
        }

        if (updateUiState.showReleaseDialog && updateUiState.availableRelease != null) {
            UpdateDialog(
                updateState = updateUiState,
                onDismiss = viewModel::dismissUpdateDialog,
                onDownloadAndInstall = {
                    viewModel.downloadAndInstallUpdate(
                        onReadyToInstall = onInstallApk,
                        onNeedInstallPermission = onOpenUnknownSourcesSettings
                    )
                },
                onOpenInstallPermission = onOpenUnknownSourcesSettings
            )
        }
    }
}
