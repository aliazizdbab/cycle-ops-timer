package com.aliazizdbab.cycleopstimer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.aliazizdbab.cycleopstimer.R
import com.aliazizdbab.cycleopstimer.engine.TimerMath
import com.aliazizdbab.cycleopstimer.model.AlarmTone
import com.aliazizdbab.cycleopstimer.model.AlertOverrides
import com.aliazizdbab.cycleopstimer.model.AppSettings
import com.aliazizdbab.cycleopstimer.model.PhaseColorTag
import com.aliazizdbab.cycleopstimer.model.TimerPhase
import com.aliazizdbab.cycleopstimer.model.TimerPreset
import com.aliazizdbab.cycleopstimer.ui.components.DurationPickerDialog
import com.aliazizdbab.cycleopstimer.ui.components.PhaseColorPicker
import com.aliazizdbab.cycleopstimer.ui.theme.IndustrialColors
import com.aliazizdbab.cycleopstimer.ui.theme.toColor
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PresetEditorScreen(
    initialPreset: TimerPreset?,
    globalSettings: AppSettings,
    onCancel: () -> Unit,
    onSave: (TimerPreset) -> Unit
) {
    val isEditing = initialPreset != null
    var presetName by remember { mutableStateOf(initialPreset?.name ?: "") }
    var isInfiniteLoop by remember { mutableStateOf(initialPreset?.isInfiniteLoop ?: true) }
    var targetCycles by remember { mutableIntStateOf((initialPreset?.targetCycles ?: 10).coerceIn(1, 99)) }

    val phases = remember {
        mutableStateListOf<TimerPhase>().apply {
            if (initialPreset != null && initialPreset.phases.size >= 2) {
                addAll(initialPreset.phases)
            } else {
                add(
                    TimerPhase(
                        name = "Work",
                        durationSeconds = 30 * 60L,
                        colorTag = PhaseColorTag.GREEN
                    )
                )
                add(
                    TimerPhase(
                        name = "Rest",
                        durationSeconds = 5 * 60L,
                        colorTag = PhaseColorTag.AMBER
                    )
                )
            }
        }
    }

    val initialOverrides = initialPreset?.alertOverrides
    var customAlertsEnabled by remember { mutableStateOf(initialOverrides?.enabled == true) }
    var overrideSound by remember { mutableStateOf(initialOverrides?.soundEnabled ?: globalSettings.soundEnabled) }
    var overrideVibration by remember { mutableStateOf(initialOverrides?.vibrationEnabled ?: globalSettings.vibrationEnabled) }
    var overrideTts by remember { mutableStateOf(initialOverrides?.ttsEnabled ?: globalSettings.ttsEnabled) }
    var overrideCountdownBeep by remember { mutableStateOf(initialOverrides?.countdownBeepEnabled ?: globalSettings.countdownBeepEnabled) }
    var overrideAlarmTone by remember { mutableStateOf(initialOverrides?.alarmTone ?: globalSettings.alarmTone) }

    var editingDurationPhaseIndex by remember { mutableStateOf<Int?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val errPresetName = stringResource(R.string.validation_preset_name)
    val errMinPhases = stringResource(R.string.validation_min_phases)
    val errPhaseName = stringResource(R.string.validation_phase_name)
    val errPhaseDuration = stringResource(R.string.validation_phase_duration)

    Scaffold(
        containerColor = IndustrialColors.Background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(if (isEditing) R.string.edit_preset else R.string.new_preset),
                        color = IndustrialColors.TextPrimary
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cancel),
                            tint = IndustrialColors.TextPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = IndustrialColors.Surface)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Preset Name
            OutlinedTextField(
                value = presetName,
                onValueChange = {
                    presetName = it
                    validationError = null
                },
                label = { Text(stringResource(R.string.preset_name_label)) },
                placeholder = { Text(stringResource(R.string.preset_name_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Cycle Control Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(IndustrialColors.SurfaceCard)
                    .border(1.dp, IndustrialColors.Border, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.cycle_control_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = IndustrialColors.TextPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = isInfiniteLoop,
                        onClick = { isInfiniteLoop = true },
                        label = { Text(stringResource(R.string.cycle_mode_infinite)) }
                    )
                    FilterChip(
                        selected = !isInfiniteLoop,
                        onClick = { isInfiniteLoop = false },
                        label = { Text(stringResource(R.string.cycle_mode_fixed)) }
                    )
                }

                if (!isInfiniteLoop) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.cycles_number_label),
                            style = MaterialTheme.typography.bodyMedium,
                            color = IndustrialColors.TextSecondary
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { targetCycles = (targetCycles - 1).coerceAtLeast(1) }) {
                                Icon(Icons.Rounded.Remove, contentDescription = null)
                            }
                            OutlinedTextField(
                                value = targetCycles.toString(),
                                onValueChange = { raw ->
                                    val num = raw.filter { it.isDigit() }.toIntOrNull()
                                    if (num != null) {
                                        targetCycles = num.coerceIn(1, 99)
                                    }
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                textStyle = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    textAlign = TextAlign.Center
                                ),
                                modifier = Modifier.width(72.dp)
                            )
                            IconButton(onClick = { targetCycles = (targetCycles + 1).coerceAtMost(99) }) {
                                Icon(Icons.Rounded.Add, contentDescription = null)
                            }
                        }
                    }
                }
            }

            // Phases List
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.phases_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = IndustrialColors.TextPrimary
                )
                OutlinedButton(
                    onClick = {
                        val nextColor = PhaseColorTag.entries[phases.size % PhaseColorTag.entries.size]
                        phases.add(
                            TimerPhase(
                                name = "Phase ${phases.size + 1}",
                                durationSeconds = 5 * 60L,
                                colorTag = nextColor
                            )
                        )
                    }
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.add_phase))
                }
            }

            phases.forEachIndexed { index, phase ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(IndustrialColors.SurfaceCard)
                        .border(1.dp, phase.colorTag.toColor().copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(phase.colorTag.toColor())
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "#${index + 1}",
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = FontFamily.Monospace,
                                color = phase.colorTag.toColor()
                            )
                        }

                        Row {
                            IconButton(
                                onClick = {
                                    if (index > 0) {
                                        val item = phases.removeAt(index)
                                        phases.add(index - 1, item)
                                    }
                                },
                                enabled = index > 0
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = stringResource(R.string.action_move_up))
                            }
                            IconButton(
                                onClick = {
                                    if (index < phases.lastIndex) {
                                        val item = phases.removeAt(index)
                                        phases.add(index + 1, item)
                                    }
                                },
                                enabled = index < phases.lastIndex
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = stringResource(R.string.action_move_down))
                            }
                            IconButton(
                                onClick = {
                                    if (phases.size > 2) {
                                        phases.removeAt(index)
                                    }
                                },
                                enabled = phases.size > 2
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = stringResource(R.string.action_delete),
                                    tint = if (phases.size > 2) IndustrialColors.Danger else IndustrialColors.TextMuted.copy(alpha = 0.35f)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = phase.name,
                        onValueChange = { updatedName ->
                            phases[index] = phase.copy(name = updatedName)
                            validationError = null
                        },
                        label = { Text(stringResource(R.string.phase_name_label)) },
                        placeholder = { Text(stringResource(R.string.phase_name_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Duration picker trigger
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(IndustrialColors.SurfaceElevated)
                            .border(1.dp, IndustrialColors.BorderStrong, RoundedCornerShape(10.dp))
                            .clickable { editingDurationPhaseIndex = index }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = phase.colorTag.toColor(),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.phase_duration_label),
                                style = MaterialTheme.typography.bodyLarge,
                                color = IndustrialColors.TextSecondary
                            )
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = TimerMath.formatDurationSeconds(phase.durationSeconds, alwaysShowHours = true),
                                style = MaterialTheme.typography.titleLarge,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = IndustrialColors.TextPrimary
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.phase_color_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = IndustrialColors.TextSecondary
                    )
                    PhaseColorPicker(
                        selected = phase.colorTag,
                        onSelect = { newColor ->
                            phases[index] = phase.copy(colorTag = newColor)
                        }
                    )
                }
            }

            // Optional per-preset alert overrides
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(IndustrialColors.SurfaceCard)
                    .border(1.dp, IndustrialColors.Border, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.per_preset_alerts_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = IndustrialColors.TextPrimary
                        )
                        Text(
                            text = stringResource(R.string.per_preset_alerts_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = IndustrialColors.TextSecondary
                        )
                    }
                    Switch(
                        checked = customAlertsEnabled,
                        onCheckedChange = { customAlertsEnabled = it }
                    )
                }

                if (customAlertsEnabled) {
                    EditorToggleRow(
                        label = stringResource(R.string.setting_alarm_sound),
                        checked = overrideSound,
                        onCheckedChange = { overrideSound = it }
                    )
                    if (overrideSound) {
                        AlarmToneChipRow(
                            selected = overrideAlarmTone,
                            onSelect = { overrideAlarmTone = it }
                        )
                    }
                    EditorToggleRow(
                        label = stringResource(R.string.setting_vibration),
                        checked = overrideVibration,
                        onCheckedChange = { overrideVibration = it }
                    )
                    EditorToggleRow(
                        label = stringResource(R.string.setting_tts),
                        checked = overrideTts,
                        onCheckedChange = { overrideTts = it }
                    )
                    EditorToggleRow(
                        label = stringResource(R.string.setting_countdown_beep),
                        checked = overrideCountdownBeep,
                        onCheckedChange = { overrideCountdownBeep = it }
                    )
                }
            }

            validationError?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodyMedium,
                    color = IndustrialColors.Danger
                )
            }

            Button(
                onClick = {
                    val trimmedName = presetName.trim()
                    when {
                        trimmedName.isBlank() -> validationError = errPresetName
                        phases.size < 2 -> validationError = errMinPhases
                        phases.any { it.name.trim().isBlank() } -> validationError = errPhaseName
                        phases.any { it.durationSeconds < 1L } -> validationError = errPhaseDuration
                        else -> {
                            val result = TimerPreset(
                                id = initialPreset?.id ?: UUID.randomUUID().toString(),
                                name = trimmedName,
                                phases = phases.map { it.copy(name = it.name.trim()) },
                                isInfiniteLoop = isInfiniteLoop,
                                targetCycles = targetCycles.coerceIn(1, 99),
                                alertOverrides = if (customAlertsEnabled) {
                                    AlertOverrides(
                                        enabled = true,
                                        soundEnabled = overrideSound,
                                        vibrationEnabled = overrideVibration,
                                        ttsEnabled = overrideTts,
                                        countdownBeepEnabled = overrideCountdownBeep,
                                        alarmTone = overrideAlarmTone
                                    )
                                } else {
                                    null
                                },
                                sortOrder = initialPreset?.sortOrder ?: 0
                            )
                            onSave(result)
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.save_preset),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    editingDurationPhaseIndex?.let { idx ->
        val phase = phases.getOrNull(idx)
        if (phase != null) {
            DurationPickerDialog(
                initialSeconds = phase.durationSeconds,
                onDismiss = { editingDurationPhaseIndex = null },
                onConfirm = { newSeconds ->
                    phases[idx] = phase.copy(durationSeconds = newSeconds)
                    editingDurationPhaseIndex = null
                }
            )
        }
    }
}

@Composable
private fun EditorToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = IndustrialColors.TextPrimary
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
