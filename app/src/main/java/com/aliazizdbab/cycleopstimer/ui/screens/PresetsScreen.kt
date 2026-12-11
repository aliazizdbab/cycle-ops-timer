package com.aliazizdbab.cycleopstimer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.aliazizdbab.cycleopstimer.R
import com.aliazizdbab.cycleopstimer.engine.TimerMath
import com.aliazizdbab.cycleopstimer.model.TimerPreset
import com.aliazizdbab.cycleopstimer.ui.theme.IndustrialColors
import com.aliazizdbab.cycleopstimer.ui.theme.toColor
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PresetsScreen(
    presets: List<TimerPreset>,
    activePresetId: String,
    onSelectPreset: (TimerPreset) -> Unit,
    onCreatePreset: () -> Unit,
    onEditPreset: (TimerPreset) -> Unit,
    onDuplicatePreset: (TimerPreset) -> Unit,
    onMovePreset: (String, Boolean) -> Unit,
    onDeletePreset: (TimerPreset, () -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    var presetToDelete by remember { mutableStateOf<TimerPreset?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val cannotDeleteMsg = stringResource(R.string.cannot_delete_last_preset)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = IndustrialColors.Background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreatePreset,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color(0xFF06100A),
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.new_preset), fontWeight = FontWeight.Bold) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Text(
                text = stringResource(R.string.presets_title),
                style = MaterialTheme.typography.headlineMedium,
                color = IndustrialColors.TextPrimary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(presets, key = { _, item -> item.id }) { index, preset ->
                    val isActive = preset.id == activePresetId
                    val leadColor = preset.phases.firstOrNull()?.colorTag?.toColor()
                        ?: MaterialTheme.colorScheme.primary

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(IndustrialColors.SurfaceCard)
                            .border(
                                width = if (isActive) 2.dp else 1.dp,
                                color = if (isActive) leadColor else IndustrialColors.Border,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable { onSelectPreset(preset) }
                            .padding(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = IndustrialColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isActive) {
                                        BadgePill(
                                            text = stringResource(R.string.active_badge),
                                            color = leadColor
                                        )
                                    }
                                    if (preset.alertOverrides?.enabled == true) {
                                        BadgePill(
                                            text = stringResource(R.string.custom_alerts_badge),
                                            color = IndustrialColors.Warning
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(4.dp))

                                val cycleSummary = when {
                                    preset.isInfiniteLoop -> stringResource(R.string.infinite_loop)
                                    preset.targetCycles == 1 -> stringResource(R.string.cycle_single)
                                    else -> stringResource(R.string.cycles_count, preset.targetCycles)
                                }
                                Text(
                                    text = "${stringResource(R.string.phases_count, preset.phases.size)} · $cycleSummary",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = IndustrialColors.TextSecondary
                                )
                            }

                            // Reorder buttons
                            Row {
                                IconButton(
                                    onClick = { onMovePreset(preset.id, true) },
                                    enabled = index > 0
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowUpward,
                                        contentDescription = stringResource(R.string.action_move_up),
                                        tint = if (index > 0) IndustrialColors.TextSecondary else IndustrialColors.TextMuted.copy(alpha = 0.35f)
                                    )
                                }
                                IconButton(
                                    onClick = { onMovePreset(preset.id, false) },
                                    enabled = index < presets.lastIndex
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowDownward,
                                        contentDescription = stringResource(R.string.action_move_down),
                                        tint = if (index < presets.lastIndex) IndustrialColors.TextSecondary else IndustrialColors.TextMuted.copy(alpha = 0.35f)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Phase summary chips
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            preset.phases.forEach { phase ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(IndustrialColors.SurfaceElevated)
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(phase.colorTag.toColor())
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = phase.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = IndustrialColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = TimerMath.formatDurationSeconds(phase.durationSeconds),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontFamily = FontFamily.Monospace,
                                            color = phase.colorTag.toColor()
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Action row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { onSelectPreset(preset) }) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.action_load))
                            }

                            Row {
                                IconButton(onClick = { onEditPreset(preset) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = stringResource(R.string.action_edit),
                                        tint = IndustrialColors.TextPrimary
                                    )
                                }
                                IconButton(onClick = { onDuplicatePreset(preset) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = stringResource(R.string.action_duplicate),
                                        tint = IndustrialColors.TextSecondary
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (presets.size <= 1) {
                                            scope.launch { snackbarHostState.showSnackbar(cannotDeleteMsg) }
                                        } else {
                                            presetToDelete = preset
                                        }
                                    }
                                ) {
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
        }
    }

    presetToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { presetToDelete = null },
            containerColor = IndustrialColors.Surface,
            title = { Text(stringResource(R.string.delete_preset_title)) },
            text = { Text(stringResource(R.string.delete_preset_message, target.name)) },
            confirmButton = {
                Button(
                    onClick = {
                        presetToDelete = null
                        onDeletePreset(target) {
                            scope.launch { snackbarHostState.showSnackbar(cannotDeleteMsg) }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = IndustrialColors.Danger)
                ) {
                    Text(stringResource(R.string.action_delete), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { presetToDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun BadgePill(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.18f))
            .border(1.dp, color.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            fontWeight = FontWeight.Bold
        )
    }
}
