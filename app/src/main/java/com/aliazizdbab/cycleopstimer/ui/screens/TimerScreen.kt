package com.aliazizdbab.cycleopstimer.ui.screens

import android.content.res.Configuration
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.aliazizdbab.cycleopstimer.R
import com.aliazizdbab.cycleopstimer.engine.TimerMath
import com.aliazizdbab.cycleopstimer.model.AppSettings
import com.aliazizdbab.cycleopstimer.model.PhaseColorTag
import com.aliazizdbab.cycleopstimer.model.TimerPreset
import com.aliazizdbab.cycleopstimer.model.TimerRunStatus
import com.aliazizdbab.cycleopstimer.model.TimerSessionRecord
import com.aliazizdbab.cycleopstimer.model.TimerState
import com.aliazizdbab.cycleopstimer.ui.components.CircularCountdownGauge
import com.aliazizdbab.cycleopstimer.ui.theme.IndustrialColors
import com.aliazizdbab.cycleopstimer.ui.theme.toColor
import com.aliazizdbab.cycleopstimer.ui.theme.toSurfaceTint
import com.aliazizdbab.cycleopstimer.viewmodel.UpdateUiState

@Composable
fun TimerScreen(
    timerState: TimerState,
    presets: List<TimerPreset>,
    settings: AppSettings,
    updateUiState: UpdateUiState,
    resumableSession: TimerSessionRecord?,
    onStartOrResume: () -> Unit,
    onResumeFromHistorySession: (String) -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onNextPhase: () -> Unit,
    onPreviousPhase: () -> Unit,
    onAdjustRemainingMillis: (Long) -> Unit,
    onSelectPreset: (TimerPreset) -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onOpenUpdateDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activePhase = timerState.currentPhase
    val phaseTag = activePhase?.colorTag ?: PhaseColorTag.GREEN
    val accentColor by animateColorAsState(targetValue = phaseTag.toColor(), label = "phaseAccent")
    val headerTint by animateColorAsState(targetValue = phaseTag.toSurfaceTint(), label = "headerTint")

    val upNext = remember(timerState) { TimerMath.computeUpNext(timerState) }

    val statusLabel = when (timerState.status) {
        TimerRunStatus.IDLE -> stringResource(R.string.status_ready)
        TimerRunStatus.RUNNING -> stringResource(R.string.status_running)
        TimerRunStatus.PAUSED -> stringResource(R.string.status_paused)
        TimerRunStatus.COMPLETED -> stringResource(R.string.status_completed)
    }

    val cycleLabel = if (timerState.preset.isInfiniteLoop) {
        stringResource(R.string.cycle_infinite, timerState.currentCycle)
    } else {
        stringResource(R.string.cycle_fixed, timerState.currentCycle, timerState.preset.targetCycles)
    }

    val phasePosLabel = stringResource(
        R.string.phase_position,
        (timerState.currentPhaseIndex + 1).coerceAtLeast(1),
        timerState.preset.phases.size.coerceAtLeast(1)
    )

    var showResetConfirm by remember { mutableStateOf(false) }
    var isDialLocked by rememberSaveable { mutableStateOf(true) }

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        headerTint.copy(alpha = 0.85f),
                        IndustrialColors.Background,
                        IndustrialColors.Background
                    )
                )
            )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Dynamic top accent bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(accentColor)
            )

            // Top Preset Selector & Screen-On Bar
            TimerTopBar(
                activePreset = timerState.preset,
                presets = presets,
                keepScreenOn = settings.keepScreenOn,
                accentColor = accentColor,
                onSelectPreset = onSelectPreset,
                onToggleKeepScreenOn = onToggleKeepScreenOn
            )

            // Non-intrusive update banner if available
            updateUiState.availableRelease?.let { rel ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(IndustrialColors.SurfaceElevated)
                        .border(1.dp, accentColor.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .clickable { onOpenUpdateDialog() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.update_available_banner, rel.tagName),
                            style = MaterialTheme.typography.bodyMedium,
                            color = IndustrialColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = stringResource(R.string.update_view),
                        style = MaterialTheme.typography.labelLarge,
                        color = accentColor
                    )
                }
            }

            // Non-intrusive quick-resume banner when IDLE and this preset has a saved stopped session
            if (timerState.status == TimerRunStatus.IDLE && resumableSession != null && resumableSession.canResume) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(IndustrialColors.SurfaceElevated)
                        .border(1.dp, IndustrialColors.Warning.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                        .clickable { onResumeFromHistorySession(resumableSession.id) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = IndustrialColors.Warning,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                R.string.history_quick_resume_banner,
                                resumableSession.currentCycle,
                                resumableSession.currentPhaseName,
                                TimerMath.formatCountdown(resumableSession.remainingMillisAtCheckpoint)
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = IndustrialColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.history_quick_resume_action),
                        style = MaterialTheme.typography.labelLarge,
                        color = IndustrialColors.Warning
                    )
                }
            }

            if (isLandscape) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularCountdownGauge(
                            remainingMillis = timerState.remainingMillis,
                            phaseDurationMillis = timerState.phaseDurationMillis,
                            phaseName = activePhase?.name ?: timerState.preset.name,
                            statusLabel = statusLabel,
                            cycleLabel = cycleLabel,
                            phasePositionLabel = phasePosLabel,
                            accentColor = accentColor,
                            isRunning = timerState.status == TimerRunStatus.RUNNING,
                            isAdjustmentLocked = isDialLocked,
                            onAdjustRemainingMillis = onAdjustRemainingMillis,
                            compact = true
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        DialLockTogglePill(
                            isLocked = isDialLocked,
                            accentColor = accentColor,
                            onToggle = { isDialLocked = !isDialLocked }
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        PhaseSequenceStrip(
                            preset = timerState.preset,
                            currentPhaseIndex = timerState.currentPhaseIndex
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        UpNextCard(upNext = upNext)
                        Spacer(modifier = Modifier.height(16.dp))
                        TimerControlsBar(
                            status = timerState.status,
                            accentColor = accentColor,
                            onStartOrResume = onStartOrResume,
                            onPause = onPause,
                            onResetClick = {
                                if (timerState.status == TimerRunStatus.RUNNING || timerState.status == TimerRunStatus.PAUSED) {
                                    showResetConfirm = true
                                } else {
                                    onReset()
                                }
                            },
                            onNextPhase = onNextPhase,
                            onPreviousPhase = onPreviousPhase
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    PhaseSequenceStrip(
                        preset = timerState.preset,
                        currentPhaseIndex = timerState.currentPhaseIndex
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    CircularCountdownGauge(
                        remainingMillis = timerState.remainingMillis,
                        phaseDurationMillis = timerState.phaseDurationMillis,
                        phaseName = activePhase?.name ?: timerState.preset.name,
                        statusLabel = statusLabel,
                        cycleLabel = cycleLabel,
                        phasePositionLabel = phasePosLabel,
                        accentColor = accentColor,
                        isRunning = timerState.status == TimerRunStatus.RUNNING,
                        isAdjustmentLocked = isDialLocked,
                        onAdjustRemainingMillis = onAdjustRemainingMillis,
                        compact = false,
                        modifier = Modifier.fillMaxWidth(0.88f)
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    DialLockTogglePill(
                        isLocked = isDialLocked,
                        accentColor = accentColor,
                        onToggle = { isDialLocked = !isDialLocked }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    UpNextCard(upNext = upNext)

                    Spacer(modifier = Modifier.height(18.dp))

                    TimerControlsBar(
                        status = timerState.status,
                        accentColor = accentColor,
                        onStartOrResume = onStartOrResume,
                        onPause = onPause,
                        onResetClick = {
                            if (timerState.status == TimerRunStatus.RUNNING || timerState.status == TimerRunStatus.PAUSED) {
                                showResetConfirm = true
                            } else {
                                onReset()
                            }
                        },
                        onNextPhase = onNextPhase,
                        onPreviousPhase = onPreviousPhase
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = IndustrialColors.Surface,
            title = { Text(stringResource(R.string.reset_confirm_title)) },
            text = { Text(stringResource(R.string.reset_confirm_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        onReset()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IndustrialColors.Danger)
                ) {
                    Text(stringResource(R.string.action_reset), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun TimerTopBar(
    activePreset: TimerPreset,
    presets: List<TimerPreset>,
    keepScreenOn: Boolean,
    accentColor: Color,
    onSelectPreset: (TimerPreset) -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(IndustrialColors.SurfaceCard)
                    .border(1.dp, IndustrialColors.BorderStrong, RoundedCornerShape(12.dp))
                    .clickable { menuExpanded = true }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = activePreset.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = IndustrialColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.ArrowDropDown,
                    contentDescription = stringResource(R.string.select_preset),
                    tint = IndustrialColors.TextSecondary
                )
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = IndustrialColors.SurfaceElevated
            ) {
                presets.forEach { preset ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    text = preset.name,
                                    fontWeight = if (preset.id == activePreset.id) FontWeight.Bold else FontWeight.Normal,
                                    color = if (preset.id == activePreset.id) accentColor else IndustrialColors.TextPrimary
                                )
                                Text(
                                    text = "${preset.phases.size} phases · " + if (preset.isInfiniteLoop) "∞" else "${preset.targetCycles}x",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = IndustrialColors.TextSecondary
                                )
                            }
                        },
                        onClick = {
                            menuExpanded = false
                            if (preset.id != activePreset.id) {
                                onSelectPreset(preset)
                            }
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        // Quick Keep Screen On toggle pill
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (keepScreenOn) accentColor.copy(alpha = 0.16f) else IndustrialColors.SurfaceCard
                )
                .border(
                    width = 1.dp,
                    color = if (keepScreenOn) accentColor.copy(alpha = 0.65f) else IndustrialColors.Border,
                    shape = RoundedCornerShape(12.dp)
                )
                .clickable { onToggleKeepScreenOn(!keepScreenOn) }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (keepScreenOn) Icons.Rounded.BrightnessHigh else Icons.Rounded.BrightnessLow,
                contentDescription = stringResource(R.string.setting_keep_screen_on),
                tint = if (keepScreenOn) accentColor else IndustrialColors.TextMuted,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.keep_screen_on_short),
                style = MaterialTheme.typography.labelMedium,
                color = if (keepScreenOn) IndustrialColors.TextPrimary else IndustrialColors.TextMuted
            )
        }
    }
}

@Composable
private fun PhaseSequenceStrip(
    preset: TimerPreset,
    currentPhaseIndex: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        preset.phases.forEachIndexed { index, phase ->
            val isActive = index == currentPhaseIndex
            val tagColor = phase.colorTag.toColor()
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (isActive) tagColor.copy(alpha = 0.22f) else IndustrialColors.SurfaceCard
                    )
                    .border(
                        width = if (isActive) 1.5.dp else 1.dp,
                        color = if (isActive) tagColor else IndustrialColors.Border,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(tagColor)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = phase.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isActive) IndustrialColors.TextPrimary else IndustrialColors.TextSecondary,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.width(6.dp))
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = TimerMath.formatDurationSeconds(phase.durationSeconds),
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        color = if (isActive) tagColor else IndustrialColors.TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun UpNextCard(upNext: com.aliazizdbab.cycleopstimer.engine.UpNextInfo) {
    val nextPhase = upNext.phase
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(IndustrialColors.SurfaceCard)
            .border(1.dp, IndustrialColors.Border, RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.up_next),
                style = MaterialTheme.typography.labelMedium,
                color = IndustrialColors.TextMuted
            )
            Spacer(modifier = Modifier.height(4.dp))
            if (nextPhase != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(nextPhase.colorTag.toColor())
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (upNext.isNextCycle) {
                            stringResource(R.string.up_next_next_cycle, nextPhase.name)
                        } else {
                            nextPhase.name
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = IndustrialColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.up_next_final),
                    style = MaterialTheme.typography.titleMedium,
                    color = IndustrialColors.TextSecondary
                )
            }
        }

        if (nextPhase != null) {
            Spacer(modifier = Modifier.width(12.dp))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = TimerMath.formatDurationSeconds(nextPhase.durationSeconds),
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = nextPhase.colorTag.toColor()
                )
            }
        }
    }
}

@Composable
private fun TimerControlsBar(
    status: TimerRunStatus,
    accentColor: Color,
    onStartOrResume: () -> Unit,
    onPause: () -> Unit,
    onResetClick: () -> Unit,
    onNextPhase: () -> Unit,
    onPreviousPhase: () -> Unit
) {
    val isRunning = status == TimerRunStatus.RUNNING
    val primaryLabel = when (status) {
        TimerRunStatus.RUNNING -> stringResource(R.string.action_pause)
        TimerRunStatus.PAUSED -> stringResource(R.string.action_resume)
        TimerRunStatus.IDLE, TimerRunStatus.COMPLETED -> stringResource(R.string.action_start)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Primary Start / Pause / Resume industrial button
        Button(
            onClick = { if (isRunning) onPause() else onStartOrResume() },
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = accentColor,
                contentColor = Color(0xFF06100A)
            ),
            contentPadding = PaddingValues(horizontal = 24.dp)
        ) {
            Icon(
                imageVector = if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = primaryLabel,
                modifier = Modifier.size(30.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = primaryLabel.uppercase(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold
            )
        }

        // Secondary tactile controls: Prev / Reset / Next
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SecondaryControlButton(
                icon = Icons.Rounded.SkipPrevious,
                label = stringResource(R.string.action_previous),
                onClick = onPreviousPhase,
                modifier = Modifier.weight(1f)
            )
            SecondaryControlButton(
                icon = Icons.Rounded.Refresh,
                label = stringResource(R.string.action_reset),
                onClick = onResetClick,
                tint = IndustrialColors.Warning,
                modifier = Modifier.weight(1f)
            )
            SecondaryControlButton(
                icon = Icons.Rounded.SkipNext,
                label = stringResource(R.string.action_next),
                onClick = onNextPhase,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SecondaryControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color = IndustrialColors.TextPrimary,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(IndustrialColors.SurfaceCard)
            .border(1.dp, IndustrialColors.BorderStrong, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = IndustrialColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DialLockTogglePill(
    isLocked: Boolean,
    accentColor: Color,
    onToggle: () -> Unit
) {
    val pillBg = if (isLocked) IndustrialColors.SurfaceCard else accentColor.copy(alpha = 0.18f)
    val pillBorder = if (isLocked) IndustrialColors.BorderStrong else accentColor
    val contentTint = if (isLocked) IndustrialColors.TextSecondary else accentColor

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(pillBg)
            .border(
                width = if (isLocked) 1.dp else 1.5.dp,
                color = pillBorder,
                shape = RoundedCornerShape(999.dp)
            )
            .clickable(onClick = onToggle)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
            contentDescription = null,
            tint = contentTint,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(
                if (isLocked) R.string.dial_locked_label else R.string.dial_unlocked_label
            ),
            style = MaterialTheme.typography.labelMedium,
            color = if (isLocked) IndustrialColors.TextSecondary else IndustrialColors.TextPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
