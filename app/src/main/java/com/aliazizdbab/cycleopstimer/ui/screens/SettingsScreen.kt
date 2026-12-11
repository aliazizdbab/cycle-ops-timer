package com.aliazizdbab.cycleopstimer.ui.screens

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import kotlin.math.roundToInt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aliazizdbab.cycleopstimer.BuildConfig
import com.aliazizdbab.cycleopstimer.R
import com.aliazizdbab.cycleopstimer.model.AlarmTone
import com.aliazizdbab.cycleopstimer.model.AppLanguage
import com.aliazizdbab.cycleopstimer.model.AppSettings
import com.aliazizdbab.cycleopstimer.ui.theme.IndustrialColors
import com.aliazizdbab.cycleopstimer.viewmodel.UpdateUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlarmToneChipRow(
    selected: AlarmTone,
    onSelect: (AlarmTone) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        AlarmTone.entries.forEach { tone ->
            val labelRes = when (tone) {
                AlarmTone.SYSTEM_ALARM -> R.string.tone_system_alarm
                AlarmTone.SYSTEM_NOTIFICATION -> R.string.tone_system_notification
                AlarmTone.CUSTOM_RINGTONE -> R.string.tone_custom_ringtone
                AlarmTone.INDUSTRIAL_SIREN -> R.string.tone_industrial_siren
                AlarmTone.DUAL_BEEP -> R.string.tone_dual_beep
                AlarmTone.HORN_PULSE -> R.string.tone_horn_pulse
            }
            FilterChip(
                selected = selected == tone,
                onClick = { onSelect(tone) },
                label = { Text(stringResource(labelRes)) }
            )
        }
    }
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    isTtsReady: Boolean,
    updateUiState: UpdateUiState,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetSoundEnabled: (Boolean) -> Unit,
    onSetAlarmTone: (AlarmTone) -> Unit,
    onPickPhoneRingtone: () -> Unit,
    onSetOverrideAlarmVolume: (Boolean) -> Unit,
    onSetAlertVolumePercent: (Int) -> Unit,
    onSetVibrationEnabled: (Boolean) -> Unit,
    onSetTtsEnabled: (Boolean) -> Unit,
    onSetCountdownBeepEnabled: (Boolean) -> Unit,
    onSetKeepScreenOn: (Boolean) -> Unit,
    onSetShowOverLockScreen: (Boolean) -> Unit,
    onSetAutoCheckUpdates: (Boolean) -> Unit,
    onTestAlert: (String) -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isIgnoringBatteryOpt by remember { mutableStateOf(checkBatteryOptIgnored(context)) }
    var canScheduleExactAlarms by remember { mutableStateOf(checkExactAlarmAllowed(context)) }
    var notificationsAllowed by remember { mutableStateOf(checkNotificationsAllowed(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isIgnoringBatteryOpt = checkBatteryOptIgnored(context)
                canScheduleExactAlarms = checkExactAlarmAllowed(context)
                notificationsAllowed = checkNotificationsAllowed(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val ttsSample = stringResource(R.string.test_tts_sample)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IndustrialColors.Background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.headlineMedium,
            color = IndustrialColors.TextPrimary
        )

        // Language Section
        SettingsCard(title = stringResource(R.string.section_language)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LanguageChip(
                    label = stringResource(R.string.lang_system),
                    selected = settings.language == AppLanguage.SYSTEM,
                    onClick = { onSetLanguage(AppLanguage.SYSTEM) },
                    modifier = Modifier.weight(1f)
                )
                LanguageChip(
                    label = stringResource(R.string.lang_english),
                    selected = settings.language == AppLanguage.ENGLISH,
                    onClick = { onSetLanguage(AppLanguage.ENGLISH) },
                    modifier = Modifier.weight(1f)
                )
                LanguageChip(
                    label = stringResource(R.string.lang_arabic),
                    selected = settings.language == AppLanguage.ARABIC,
                    onClick = { onSetLanguage(AppLanguage.ARABIC) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Alerts Section
        SettingsCard(title = stringResource(R.string.section_alerts)) {
            SettingsToggleRow(
                title = stringResource(R.string.setting_alarm_sound),
                description = stringResource(R.string.setting_alarm_sound_desc),
                checked = settings.soundEnabled,
                onCheckedChange = onSetSoundEnabled
            )
            if (settings.soundEnabled) {
                Text(
                    text = stringResource(R.string.setting_alarm_tone),
                    style = MaterialTheme.typography.labelLarge,
                    color = IndustrialColors.TextSecondary
                )
                AlarmToneChipRow(
                    selected = settings.alarmTone,
                    onSelect = { tone ->
                        onSetAlarmTone(tone)
                        if (tone == AlarmTone.CUSTOM_RINGTONE && settings.customRingtoneUri == null) {
                            onPickPhoneRingtone()
                        }
                    }
                )
                OutlinedButton(
                    onClick = onPickPhoneRingtone,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (!settings.customRingtoneName.isNullOrBlank()) {
                            stringResource(R.string.selected_ringtone_label, settings.customRingtoneName)
                        } else {
                            stringResource(R.string.pick_phone_ringtone)
                        }
                    )
                }
            }
            SettingsToggleRow(
                title = stringResource(R.string.setting_override_volume),
                description = stringResource(R.string.setting_override_volume_desc),
                checked = settings.overrideAlarmVolume,
                onCheckedChange = onSetOverrideAlarmVolume
            )
            if (settings.overrideAlarmVolume) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.setting_alert_volume, settings.alertVolumePercent),
                        style = MaterialTheme.typography.labelLarge,
                        color = IndustrialColors.TextPrimary
                    )
                    Slider(
                        value = settings.alertVolumePercent.toFloat(),
                        onValueChange = { onSetAlertVolumePercent(it.roundToInt()) },
                        valueRange = 20f..100f,
                        steps = 7
                    )
                }
            }
            SettingsToggleRow(
                title = stringResource(R.string.setting_vibration),
                description = stringResource(R.string.setting_vibration_desc),
                checked = settings.vibrationEnabled,
                onCheckedChange = onSetVibrationEnabled
            )
            SettingsToggleRow(
                title = stringResource(R.string.setting_tts),
                description = stringResource(R.string.setting_tts_desc),
                checked = settings.ttsEnabled,
                onCheckedChange = onSetTtsEnabled
            )
            if (settings.ttsEnabled) {
                HealthStatusRow(
                    title = stringResource(R.string.setting_tts),
                    subtitle = stringResource(
                        if (isTtsReady) R.string.tts_status_ready else R.string.tts_status_unavailable
                    ),
                    isHealthy = isTtsReady,
                    fixLabel = stringResource(R.string.open_tts_settings),
                    onFix = {
                        val intent = Intent("com.android.settings.TTS_SETTINGS")
                        runCatching { context.startActivity(intent) }.onFailure {
                            runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                        }
                    }
                )
            }
            SettingsToggleRow(
                title = stringResource(R.string.setting_countdown_beep),
                description = stringResource(R.string.setting_countdown_beep_desc),
                checked = settings.countdownBeepEnabled,
                onCheckedChange = onSetCountdownBeepEnabled
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onTestAlert(ttsSample) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.test_alert_button))
                }
                OutlinedButton(
                    onClick = {
                        val intent = Intent("com.android.settings.TTS_SETTINGS")
                        runCatching { context.startActivity(intent) }.onFailure {
                            runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                        }
                    }
                ) {
                    Text(stringResource(R.string.open_tts_settings))
                }
            }
        }

        // Display & Lock Screen
        SettingsCard(title = stringResource(R.string.section_display)) {
            SettingsToggleRow(
                title = stringResource(R.string.setting_keep_screen_on),
                description = stringResource(R.string.setting_keep_screen_on_desc),
                checked = settings.keepScreenOn,
                onCheckedChange = onSetKeepScreenOn
            )
            SettingsToggleRow(
                title = stringResource(R.string.setting_show_lock_screen),
                description = stringResource(R.string.setting_show_lock_screen_desc),
                checked = settings.showOverLockScreen,
                onCheckedChange = onSetShowOverLockScreen
            )
        }

        // Background Reliability Health Checks
        SettingsCard(title = stringResource(R.string.section_reliability)) {
            HealthStatusRow(
                title = stringResource(R.string.battery_opt_title),
                subtitle = stringResource(
                    if (isIgnoringBatteryOpt) R.string.battery_opt_unrestricted else R.string.battery_opt_restricted
                ),
                isHealthy = isIgnoringBatteryOpt,
                fixLabel = stringResource(R.string.battery_opt_fix),
                onFix = {
                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                    runCatching { context.startActivity(intent) }.onFailure {
                        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
                }
            )

            HealthStatusRow(
                title = stringResource(R.string.exact_alarm_title),
                subtitle = stringResource(
                    if (canScheduleExactAlarms) R.string.exact_alarm_granted else R.string.exact_alarm_denied
                ),
                isHealthy = canScheduleExactAlarms,
                fixLabel = stringResource(R.string.exact_alarm_fix),
                onFix = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                        runCatching { context.startActivity(intent) }
                    }
                }
            )

            HealthStatusRow(
                title = stringResource(R.string.notifications_perm_title),
                subtitle = stringResource(
                    if (notificationsAllowed) R.string.notifications_perm_granted else R.string.notifications_perm_denied
                ),
                isHealthy = notificationsAllowed,
                fixLabel = stringResource(R.string.notifications_perm_fix),
                onFix = onRequestNotificationPermission
            )
        }

        // App Updates Section (GitHub Releases)
        SettingsCard(title = stringResource(R.string.section_updates)) {
            Text(
                text = stringResource(R.string.current_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.titleMedium,
                color = IndustrialColors.TextPrimary
            )

            SettingsToggleRow(
                title = stringResource(R.string.setting_auto_update_check),
                description = stringResource(R.string.setting_auto_update_check_desc),
                checked = settings.autoCheckUpdatesOnLaunch,
                onCheckedChange = onSetAutoCheckUpdates
            )

            updateUiState.statusMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (updateUiState.availableRelease != null) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        IndustrialColors.TextSecondary
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onCheckForUpdates,
                    enabled = !updateUiState.isChecking,
                    modifier = Modifier.weight(1f)
                ) {
                    if (updateUiState.isChecking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.Black
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    } else {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(stringResource(R.string.check_for_updates))
                }

                if (updateUiState.availableRelease != null) {
                    OutlinedButton(onClick = onOpenUpdateDialog) {
                        Text(stringResource(R.string.update_view))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(IndustrialColors.SurfaceCard)
            .border(1.dp, IndustrialColors.Border, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )
        content()
    }
}

@Composable
private fun LanguageChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                maxLines = 1
            )
        },
        modifier = modifier
    )
}

@Composable
private fun SettingsToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = IndustrialColors.TextPrimary,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = IndustrialColors.TextSecondary
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun HealthStatusRow(
    title: String,
    subtitle: String,
    isHealthy: Boolean,
    fixLabel: String,
    onFix: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isHealthy) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                contentDescription = null,
                tint = if (isHealthy) IndustrialColors.Success else IndustrialColors.Warning,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = IndustrialColors.TextPrimary,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isHealthy) IndustrialColors.Success else IndustrialColors.Warning
                )
            }
        }

        if (!isHealthy) {
            OutlinedButton(onClick = onFix) {
                Text(fixLabel)
            }
        }
    }
}

private fun checkBatteryOptIgnored(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}

private fun checkExactAlarmAllowed(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.canScheduleExactAlarms()
    } else {
        true
    }
}

private fun checkNotificationsAllowed(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}
