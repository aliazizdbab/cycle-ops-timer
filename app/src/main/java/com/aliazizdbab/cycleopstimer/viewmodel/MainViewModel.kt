package com.aliazizdbab.cycleopstimer.viewmodel

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aliazizdbab.cycleopstimer.CycleOpsApplication
import com.aliazizdbab.cycleopstimer.R
import com.aliazizdbab.cycleopstimer.engine.TimerMath
import com.aliazizdbab.cycleopstimer.model.AlarmTone
import com.aliazizdbab.cycleopstimer.model.AppLanguage
import com.aliazizdbab.cycleopstimer.model.AppSettings
import com.aliazizdbab.cycleopstimer.model.TimerPreset
import com.aliazizdbab.cycleopstimer.model.TimerSessionRecord
import com.aliazizdbab.cycleopstimer.model.TimerState
import com.aliazizdbab.cycleopstimer.update.AppReleaseInfo
import com.aliazizdbab.cycleopstimer.update.UpdateCheckResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class UpdateUiState(
    val isChecking: Boolean = false,
    val availableRelease: AppReleaseInfo? = null,
    val showReleaseDialog: Boolean = false,
    val statusMessage: String? = null,
    val isDownloading: Boolean = false,
    val downloadProgress: Int = 0,
    val downloadedApkFile: File? = null,
    val needsInstallPermission: Boolean = false,
    val downloadError: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as CycleOpsApplication
    private val repository = app.repository
    private val historyRepository = app.historyRepository
    private val timerController = app.timerController
    private val alertManager = app.alertManager
    val updateManager = app.updateManager

    val timerState: StateFlow<TimerState> = timerController.timerState
    val isTtsReady: StateFlow<Boolean> = alertManager.isTtsReady
    val sessions: StateFlow<List<TimerSessionRecord>> = historyRepository.sessionsFlow

    val presets: StateFlow<List<TimerPreset>> = repository.presetsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    val settings: StateFlow<AppSettings> = repository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppSettings()
    )

    private val _updateUiState = MutableStateFlow(UpdateUiState())
    val updateUiState: StateFlow<UpdateUiState> = _updateUiState.asStateFlow()

    private var autoUpdateCheckedOnce = false

    init {
        viewModelScope.launch {
            val initialSettings = repository.settingsFlow.first()
            applyAppLocale(initialSettings.language)
            if (initialSettings.autoCheckUpdatesOnLaunch && !autoUpdateCheckedOnce) {
                autoUpdateCheckedOnce = true
                checkForUpdates(silent = true)
            }
        }
    }

    // Timer Controls
    fun startOrResume() = timerController.startOrResume()
    fun pause() = timerController.pause()
    fun reset() = timerController.reset()
    fun nextPhase() = timerController.nextPhase()
    fun previousPhase() = timerController.previousPhase()
    fun adjustRemainingMillis(newRemainingMillis: Long) = timerController.adjustRemainingMillis(newRemainingMillis)

    fun selectPreset(preset: TimerPreset) {
        timerController.selectAndLoadPreset(preset)
    }

    // Operations History & Session Resume
    fun resumeFromSession(sessionId: String) {
        timerController.resumeFromSession(sessionId)
    }

    fun updateSessionNote(sessionId: String, note: String) {
        viewModelScope.launch {
            historyRepository.updateSessionNote(sessionId, note)
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            historyRepository.deleteSession(sessionId)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            val activeId = sessions.value.firstOrNull {
                it.status == com.aliazizdbab.cycleopstimer.model.SessionStatus.ACTIVE ||
                    it.status == com.aliazizdbab.cycleopstimer.model.SessionStatus.PAUSED
            }?.id
            historyRepository.clearAllSessions(keepActiveSessionId = activeId)
        }
    }

    // Preset CRUD
    fun savePreset(preset: TimerPreset, selectAfterSave: Boolean = false) {
        viewModelScope.launch {
            repository.savePreset(preset)
            val all = repository.getPresets()
            if (selectAfterSave) {
                val saved = all.firstOrNull { it.id == preset.id } ?: preset
                timerController.selectAndLoadPreset(saved)
            } else {
                timerController.syncPresetEdits(all)
            }
        }
    }

    fun duplicatePreset(presetId: String) {
        viewModelScope.launch {
            val copyLabel = app.getString(R.string.copy_suffix)
            repository.duplicatePreset(presetId, copyLabel)
        }
    }

    fun movePreset(presetId: String, moveUp: Boolean) {
        viewModelScope.launch {
            repository.movePreset(presetId, moveUp)
        }
    }

    fun deletePreset(presetId: String, onCannotDeleteLast: () -> Unit) {
        viewModelScope.launch {
            val deleted = repository.deletePreset(presetId)
            if (!deleted) {
                onCannotDeleteLast()
            } else {
                val all = repository.getPresets()
                timerController.syncPresetEdits(all)
            }
        }
    }

    // Settings Controls
    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(language = language) }
            applyAppLocale(language)
        }
    }

    fun setSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(soundEnabled = enabled) } }
    }

    fun setAlarmTone(tone: AlarmTone) {
        viewModelScope.launch { repository.updateSettings { it.copy(alarmTone = tone) } }
    }

    fun setCustomRingtone(uri: String?, title: String?) {
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(
                    alarmTone = if (uri != null) AlarmTone.CUSTOM_RINGTONE else it.alarmTone,
                    customRingtoneUri = uri,
                    customRingtoneName = title
                )
            }
        }
    }

    fun setAlertVolumePercent(percent: Int) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(alertVolumePercent = percent.coerceIn(10, 100)) }
        }
    }

    fun setOverrideAlarmVolume(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(overrideAlarmVolume = enabled) }
        }
    }

    fun reinitializeTtsIfNeeded() {
        alertManager.reinitializeTtsIfNeeded()
    }

    fun setVibrationEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(vibrationEnabled = enabled) } }
    }

    fun setTtsEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(ttsEnabled = enabled) } }
    }

    fun setCountdownBeepEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(countdownBeepEnabled = enabled) } }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(keepScreenOn = enabled) } }
    }

    fun setShowOverLockScreen(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(showOverLockScreen = enabled) } }
    }

    fun setAutoCheckUpdatesOnLaunch(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(autoCheckUpdatesOnLaunch = enabled) } }
    }

    fun testCurrentAlerts(sampleText: String) {
        val currentSettings = settings.value
        val config = TimerMath.resolveAlerts(
            preset = timerState.value.preset.copy(alertOverrides = null),
            settings = currentSettings
        )
        alertManager.triggerPhaseTransitionAlert(
            spokenText = sampleText,
            config = config
        )
    }

    // Update Checker
    fun checkForUpdates(silent: Boolean = false) {
        if (_updateUiState.value.isChecking) return
        viewModelScope.launch {
            _updateUiState.value = _updateUiState.value.copy(
                isChecking = true,
                statusMessage = if (silent) null else app.getString(R.string.checking_updates),
                downloadError = null
            )
            when (val result = updateManager.checkForUpdates()) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _updateUiState.value = _updateUiState.value.copy(
                        isChecking = false,
                        availableRelease = result.release,
                        showReleaseDialog = !silent,
                        statusMessage = app.getString(R.string.update_available_banner, result.release.tagName)
                    )
                }
                is UpdateCheckResult.UpToDate -> {
                    _updateUiState.value = _updateUiState.value.copy(
                        isChecking = false,
                        availableRelease = null,
                        showReleaseDialog = false,
                        statusMessage = if (silent) null else app.getString(R.string.update_up_to_date, result.currentVersion)
                    )
                }
                is UpdateCheckResult.Error -> {
                    _updateUiState.value = _updateUiState.value.copy(
                        isChecking = false,
                        statusMessage = if (silent) null else app.getString(R.string.update_error_prefix, result.message)
                    )
                }
            }
        }
    }

    fun openUpdateDialog() {
        if (_updateUiState.value.availableRelease != null) {
            _updateUiState.value = _updateUiState.value.copy(
                showReleaseDialog = true,
                downloadError = null
            )
        }
    }

    fun dismissUpdateDialog() {
        _updateUiState.value = _updateUiState.value.copy(
            showReleaseDialog = false,
            needsInstallPermission = false,
            downloadError = null
        )
    }

    fun downloadAndInstallUpdate(onReadyToInstall: (File) -> Unit, onNeedInstallPermission: () -> Unit) {
        val release = _updateUiState.value.availableRelease ?: return
        val existing = _updateUiState.value.downloadedApkFile
        if (existing != null && existing.exists()) {
            if (updateManager.canRequestPackageInstalls()) {
                _updateUiState.value = _updateUiState.value.copy(needsInstallPermission = false)
                onReadyToInstall(existing)
            } else {
                _updateUiState.value = _updateUiState.value.copy(needsInstallPermission = true)
                onNeedInstallPermission()
            }
            return
        }

        val url = release.apkDownloadUrl
        if (url.isNullOrBlank()) {
            _updateUiState.value = _updateUiState.value.copy(
                downloadError = app.getString(R.string.update_no_apk_asset, release.tagName)
            )
            return
        }

        if (_updateUiState.value.isDownloading) return

        viewModelScope.launch {
            _updateUiState.value = _updateUiState.value.copy(
                isDownloading = true,
                downloadProgress = 0,
                downloadError = null,
                needsInstallPermission = false
            )
            val result = updateManager.downloadApk(
                downloadUrl = url,
                fileName = release.apkFileName ?: "CycleOpsTimer-${release.tagName}.apk",
                onProgress = { pct ->
                    _updateUiState.value = _updateUiState.value.copy(downloadProgress = pct)
                }
            )
            result.fold(
                onSuccess = { apkFile ->
                    _updateUiState.value = _updateUiState.value.copy(
                        isDownloading = false,
                        downloadProgress = 100,
                        downloadedApkFile = apkFile
                    )
                    if (updateManager.canRequestPackageInstalls()) {
                        onReadyToInstall(apkFile)
                    } else {
                        _updateUiState.value = _updateUiState.value.copy(needsInstallPermission = true)
                        onNeedInstallPermission()
                    }
                },
                onFailure = { err ->
                    _updateUiState.value = _updateUiState.value.copy(
                        isDownloading = false,
                        downloadError = app.getString(
                            R.string.update_download_failed,
                            err.localizedMessage ?: err.javaClass.simpleName
                        )
                    )
                }
            )
        }
    }

    private fun applyAppLocale(language: AppLanguage) {
        val desired = if (language == AppLanguage.SYSTEM) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(language.tag)
        }
        val current = AppCompatDelegate.getApplicationLocales()
        if (current.toLanguageTags() != desired.toLanguageTags()) {
            AppCompatDelegate.setApplicationLocales(desired)
        }
    }
}
