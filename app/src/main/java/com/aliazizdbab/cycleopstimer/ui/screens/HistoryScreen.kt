package com.aliazizdbab.cycleopstimer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.aliazizdbab.cycleopstimer.R
import com.aliazizdbab.cycleopstimer.engine.TimerMath
import com.aliazizdbab.cycleopstimer.model.SessionEventType
import com.aliazizdbab.cycleopstimer.model.SessionReportFormatter
import com.aliazizdbab.cycleopstimer.model.SessionStatus
import com.aliazizdbab.cycleopstimer.model.SessionTimelineEvent
import com.aliazizdbab.cycleopstimer.model.TimerSessionRecord
import com.aliazizdbab.cycleopstimer.ui.theme.IndustrialColors
import com.aliazizdbab.cycleopstimer.ui.theme.toColor
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(
    sessions: List<TimerSessionRecord>,
    onResumeSession: (TimerSessionRecord) -> Unit,
    onUpdateNote: (String, String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onClearAll: () -> Unit,
    onShareTextReport: (TimerSessionRecord) -> Unit,
    onExportCsvReport: (TimerSessionRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedPresetFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var openedSessionId by rememberSaveable { mutableStateOf<String?>(null) }
    var sessionToDelete by remember { mutableStateOf<TimerSessionRecord?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val openedSession = remember(sessions, openedSessionId) {
        openedSessionId?.let { id -> sessions.firstOrNull { it.id == id } }
    }

    if (openedSession != null) {
        SessionDetailScreen(
            session = openedSession,
            onBack = { openedSessionId = null },
            onResume = {
                openedSessionId = null
                onResumeSession(openedSession)
            },
            onSaveNote = { newNote -> onUpdateNote(openedSession.id, newNote) },
            onDelete = {
                openedSessionId = null
                onDeleteSession(openedSession.id)
            },
            onShareText = { onShareTextReport(openedSession) },
            onExportCsv = { onExportCsvReport(openedSession) }
        )
        return
    }

    val presetNames = remember(sessions) {
        sessions.map { it.presetName }.distinct()
    }
    val filteredSessions = remember(sessions, selectedPresetFilter) {
        if (selectedPresetFilter == null) sessions
        else sessions.filter { it.presetName == selectedPresetFilter }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IndustrialColors.Background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.history_title),
                style = MaterialTheme.typography.headlineMedium,
                color = IndustrialColors.TextPrimary
            )
            if (sessions.isNotEmpty()) {
                IconButton(onClick = { showClearConfirm = true }) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = stringResource(R.string.history_clear_all),
                        tint = IndustrialColors.Danger
                    )
                }
            }
        }

        if (presetNames.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedPresetFilter == null,
                    onClick = { selectedPresetFilter = null },
                    label = { Text(stringResource(R.string.history_filter_all)) }
                )
                presetNames.forEach { name ->
                    FilterChip(
                        selected = selectedPresetFilter == name,
                        onClick = { selectedPresetFilter = if (selectedPresetFilter == name) null else name },
                        label = { Text(name, maxLines = 1) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        if (filteredSessions.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = IndustrialColors.TextMuted,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.history_empty_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = IndustrialColors.TextPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.history_empty_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = IndustrialColors.TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredSessions, key = { it.id }) { session ->
                    SessionSummaryCard(
                        session = session,
                        onOpen = { openedSessionId = session.id },
                        onResume = { onResumeSession(session) },
                        onShare = { onShareTextReport(session) },
                        onDelete = { sessionToDelete = session }
                    )
                }
            }
        }
    }

    sessionToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { sessionToDelete = null },
            containerColor = IndustrialColors.Surface,
            title = { Text(stringResource(R.string.history_delete_confirm_title)) },
            text = { Text(stringResource(R.string.history_delete_confirm_msg, target.presetName)) },
            confirmButton = {
                Button(
                    onClick = {
                        sessionToDelete = null
                        onDeleteSession(target.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IndustrialColors.Danger)
                ) {
                    Text(stringResource(R.string.action_delete), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { sessionToDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = IndustrialColors.Surface,
            title = { Text(stringResource(R.string.history_clear_confirm_title)) },
            text = { Text(stringResource(R.string.history_clear_confirm_msg)) },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirm = false
                        onClearAll()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IndustrialColors.Danger)
                ) {
                    Text(stringResource(R.string.history_clear_all), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionSummaryCard(
    session: TimerSessionRecord,
    onOpen: () -> Unit,
    onResume: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val statusColor = sessionStatusColor(session.status)
    val startStr = SessionReportFormatter.formatShortDateTime(session.startedAtMs, Locale.US)
    val endStr = session.endedAtMs?.let { SessionReportFormatter.formatTimeOnly(it, Locale.US) }
        ?: stringResource(R.string.history_running_now)
    val activeDuration = TimerMath.formatDurationSeconds(
        session.totalActiveMillis / 1000L,
        alwaysShowHours = session.totalActiveMillis >= 3600_000L
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(IndustrialColors.SurfaceCard)
            .border(
                width = if (session.status == SessionStatus.ACTIVE) 1.5.dp else 1.dp,
                color = if (session.status == SessionStatus.ACTIVE) statusColor else IndustrialColors.Border,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onOpen)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = session.presetName,
                style = MaterialTheme.typography.titleLarge,
                color = IndustrialColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            SessionStatusPill(status = session.status)
        }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
                text = "$startStr  →  $endStr",
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                color = IndustrialColors.TextSecondary
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.history_cycles_summary, session.currentCycle, session.completedCycles),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = stringResource(R.string.history_active_duration, activeDuration),
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = FontFamily.Monospace,
                    color = IndustrialColors.TextPrimary
                )
            }
        }

        if (session.canResume && session.currentPhaseName.isNotBlank()) {
            Text(
                text = stringResource(
                    R.string.history_checkpoint_label,
                    session.currentPhaseName,
                    TimerMath.formatCountdown(session.remainingMillisAtCheckpoint)
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = IndustrialColors.Warning
            )
        }

        if (session.phaseTotals.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                session.phaseTotals.forEach { p ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(IndustrialColors.SurfaceElevated)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(p.colorTag.toColor())
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = p.phaseName,
                            style = MaterialTheme.typography.labelMedium,
                            color = IndustrialColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = "${TimerMath.formatDurationSeconds(p.totalActiveMillis / 1000L)} (${p.runCount}x)",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                color = p.colorTag.toColor()
                            )
                        }
                    }
                }
            }
        }

        if (session.note.isNotBlank()) {
            Text(
                text = session.note,
                style = MaterialTheme.typography.bodyMedium,
                color = IndustrialColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(IndustrialColors.Background)
                    .padding(8.dp)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (session.canResume) {
                OutlinedButton(onClick = onResume) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.history_resume_session))
                }
            } else {
                Spacer(modifier = Modifier.width(1.dp))
            }

            Row {
                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = stringResource(R.string.history_share_text),
                        tint = IndustrialColors.TextSecondary
                    )
                }
                if (session.status != SessionStatus.ACTIVE && session.status != SessionStatus.PAUSED) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = IndustrialColors.Danger
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SessionDetailScreen(
    session: TimerSessionRecord,
    onBack: () -> Unit,
    onResume: () -> Unit,
    onSaveNote: (String) -> Unit,
    onDelete: () -> Unit,
    onShareText: () -> Unit,
    onExportCsv: () -> Unit
) {
    var noteDraft by remember(session.id, session.note) { mutableStateOf(session.note) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val activeDuration = TimerMath.formatDurationSeconds(
        session.totalActiveMillis / 1000L,
        alwaysShowHours = true
    )

    Scaffold(
        containerColor = IndustrialColors.Background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.history_detail_title),
                        color = IndustrialColors.TextPrimary
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.close),
                            tint = IndustrialColors.TextPrimary
                        )
                    }
                },
                actions = {
                    if (session.status != SessionStatus.ACTIVE && session.status != SessionStatus.PAUSED) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = stringResource(R.string.action_delete),
                                tint = IndustrialColors.Danger
                            )
                        }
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Summary Header Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(IndustrialColors.SurfaceCard)
                    .border(1.dp, IndustrialColors.Border, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = session.presetName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = IndustrialColors.TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    SessionStatusPill(status = session.status)
                }

                DetailMetaRow(
                    label = stringResource(R.string.history_started_at),
                    value = SessionReportFormatter.formatTimestamp(session.startedAtMs, Locale.US)
                )
                DetailMetaRow(
                    label = stringResource(R.string.history_ended_at),
                    value = session.endedAtMs?.let { SessionReportFormatter.formatTimestamp(it, Locale.US) }
                        ?: stringResource(R.string.history_running_now)
                )
                DetailMetaRow(
                    label = stringResource(R.string.history_active_duration, ""),
                    value = activeDuration
                )
                DetailMetaRow(
                    label = stringResource(R.string.cycle_control_title),
                    value = stringResource(R.string.history_cycles_summary, session.currentCycle, session.completedCycles)
                )

                if (session.canResume) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = onResume,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${stringResource(R.string.history_resume_session)} (${TimerMath.formatCountdown(session.remainingMillisAtCheckpoint)})",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Share & Export Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onShareText,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.history_share_text))
                }
                OutlinedButton(
                    onClick = onExportCsv,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.history_export_csv))
                }
            }

            // Operator Note Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(IndustrialColors.SurfaceCard)
                    .border(1.dp, IndustrialColors.Border, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.history_note_label),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = noteDraft,
                    onValueChange = { noteDraft = it },
                    placeholder = { Text(stringResource(R.string.history_note_hint)) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                if (noteDraft.trim() != session.note.trim()) {
                    Button(
                        onClick = { onSaveNote(noteDraft) },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(stringResource(R.string.history_save_note))
                    }
                }
            }

            // Phase Breakdown Card
            if (session.phaseTotals.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(IndustrialColors.SurfaceCard)
                        .border(1.dp, IndustrialColors.Border, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.history_phase_breakdown),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    session.phaseTotals.forEach { p ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(p.colorTag.toColor())
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${p.phaseName} (${p.runCount}x)",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = IndustrialColors.TextPrimary
                                )
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = TimerMath.formatDurationSeconds(
                                        p.totalActiveMillis / 1000L,
                                        alwaysShowHours = p.totalActiveMillis >= 3600_000L
                                    ),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = FontFamily.Monospace,
                                    color = p.colorTag.toColor()
                                )
                            }
                        }
                    }
                }
            }

            // Full Audit Timeline Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(IndustrialColors.SurfaceCard)
                    .border(1.dp, IndustrialColors.Border, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.history_audit_timeline, session.events.size),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                session.events.forEach { ev ->
                    TimelineEventRow(event = ev)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = IndustrialColors.Surface,
            title = { Text(stringResource(R.string.history_delete_confirm_title)) },
            text = { Text(stringResource(R.string.history_delete_confirm_msg, session.presetName)) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IndustrialColors.Danger)
                ) {
                    Text(stringResource(R.string.action_delete), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun TimelineEventRow(event: SessionTimelineEvent) {
    val dotColor = when (event.type) {
        SessionEventType.PAUSED -> IndustrialColors.Warning
        SessionEventType.STOPPED -> IndustrialColors.Danger
        SessionEventType.MANUAL_ADJUST -> Color(0xFF38BDF8)
        else -> event.phaseColorTag.toColor()
    }
    val labelRes = when (event.type) {
        SessionEventType.STARTED -> R.string.event_started
        SessionEventType.PHASE_CHANGED -> R.string.event_phase_changed
        SessionEventType.PHASE_SKIPPED_NEXT -> R.string.event_skipped_next
        SessionEventType.PHASE_SKIPPED_PREV -> R.string.event_skipped_prev
        SessionEventType.CYCLE_COMPLETED -> R.string.event_cycle_completed
        SessionEventType.PAUSED -> R.string.event_paused
        SessionEventType.RESUMED -> R.string.event_resumed
        SessionEventType.MANUAL_ADJUST -> R.string.event_manual_adjust
        SessionEventType.STOPPED -> R.string.event_stopped
        SessionEventType.COMPLETED -> R.string.event_completed
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(IndustrialColors.Background)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.labelLarge,
                color = dotColor
            )
            val detailLine = if (event.type == SessionEventType.MANUAL_ADJUST && event.previousRemainingMillis != null) {
                "${event.phaseName} · ${TimerMath.formatCountdown(event.previousRemainingMillis)} → ${TimerMath.formatCountdown(event.remainingMillis)}"
            } else {
                "${event.phaseName} · #${event.cycleNumber} (${TimerMath.formatCountdown(event.remainingMillis)})"
            }
            Text(
                text = detailLine,
                style = MaterialTheme.typography.bodyMedium,
                color = IndustrialColors.TextPrimary
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
                text = SessionReportFormatter.formatTimeOnly(event.timestampMs, Locale.US),
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
                color = IndustrialColors.TextSecondary
            )
        }
    }
}

@Composable
private fun DetailMetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label.trimEnd(':', ' '),
            style = MaterialTheme.typography.bodyMedium,
            color = IndustrialColors.TextSecondary
        )
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                color = IndustrialColors.TextPrimary
            )
        }
    }
}

@Composable
private fun SessionStatusPill(status: SessionStatus) {
    val color = sessionStatusColor(status)
    val labelRes = when (status) {
        SessionStatus.ACTIVE -> R.string.history_status_active
        SessionStatus.PAUSED -> R.string.history_status_paused
        SessionStatus.STOPPED -> R.string.history_status_stopped
        SessionStatus.COMPLETED -> R.string.history_status_completed
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.18f))
            .border(1.dp, color.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelMedium,
            color = color,
            fontWeight = FontWeight.Bold
        )
    }
}

private fun sessionStatusColor(status: SessionStatus): Color = when (status) {
    SessionStatus.ACTIVE -> IndustrialColors.Success
    SessionStatus.PAUSED -> IndustrialColors.Warning
    SessionStatus.STOPPED -> Color(0xFF94A3B8)
    SessionStatus.COMPLETED -> Color(0xFF38BDF8)
}
