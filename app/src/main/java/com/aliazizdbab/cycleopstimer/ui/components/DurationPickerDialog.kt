package com.aliazizdbab.cycleopstimer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aliazizdbab.cycleopstimer.R
import com.aliazizdbab.cycleopstimer.ui.theme.IndustrialColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DurationPickerDialog(
    initialSeconds: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val safeInitial = initialSeconds.coerceAtLeast(1L)
    var hours by remember { mutableIntStateOf((safeInitial / 3600L).toInt().coerceIn(0, 99)) }
    var minutes by remember { mutableIntStateOf(((safeInitial % 3600L) / 60L).toInt().coerceIn(0, 59)) }
    var seconds by remember { mutableIntStateOf((safeInitial % 60L).toInt().coerceIn(0, 59)) }

    val totalSeconds = (hours * 3600L) + (minutes * 60L) + seconds

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = IndustrialColors.Surface,
        title = {
            Text(
                text = stringResource(R.string.duration_picker_title),
                style = MaterialTheme.typography.titleLarge,
                color = IndustrialColors.TextPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TimeUnitStepper(
                            label = stringResource(R.string.hours_short),
                            value = hours,
                            max = 99,
                            onValueChange = { hours = it }
                        )
                        Text(
                            text = ":",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = IndustrialColors.TextSecondary
                        )
                        TimeUnitStepper(
                            label = stringResource(R.string.minutes_short),
                            value = minutes,
                            max = 59,
                            onValueChange = { minutes = it }
                        )
                        Text(
                            text = ":",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = IndustrialColors.TextSecondary
                        )
                        TimeUnitStepper(
                            label = stringResource(R.string.seconds_short),
                            value = seconds,
                            max = 59,
                            onValueChange = { seconds = it }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Quick industrial presets
                val quickPresets = listOf(
                    "30s" to 30L,
                    "1m" to 60L,
                    "5m" to 300L,
                    "10m" to 600L,
                    "15m" to 900L,
                    "30m" to 1800L,
                    "1h" to 3600L
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickPresets.forEach { (label, secs) ->
                        AssistChip(
                            onClick = {
                                hours = (secs / 3600L).toInt()
                                minutes = ((secs % 3600L) / 60L).toInt()
                                seconds = (secs % 60L).toInt()
                            },
                            label = { Text(label, fontFamily = FontFamily.Monospace) },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = IndustrialColors.SurfaceElevated,
                                labelColor = IndustrialColors.TextPrimary
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(totalSeconds.coerceAtLeast(1L)) },
                enabled = totalSeconds >= 1L
            ) {
                Text(stringResource(R.string.apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
private fun TimeUnitStepper(
    label: String,
    value: Int,
    max: Int,
    onValueChange: (Int) -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .background(IndustrialColors.SurfaceElevated, RoundedCornerShape(12.dp))
            .border(1.dp, IndustrialColors.Border, RoundedCornerShape(12.dp))
            .padding(vertical = 4.dp, horizontal = 4.dp)
            .width(74.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = IndustrialColors.TextSecondary
        )
        IconButton(onClick = { onValueChange(if (value >= max) 0 else value + 1) }) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = IndustrialColors.TextPrimary)
        }
        OutlinedTextField(
            value = value.toString().padStart(2, '0'),
            onValueChange = { raw ->
                val digits = raw.filter { it.isDigit() }.takeLast(2)
                val parsed = digits.toIntOrNull() ?: 0
                onValueChange(parsed.coerceIn(0, max))
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.titleLarge.copy(
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Center,
                color = IndustrialColors.TextPrimary
            ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(64.dp)
        )
        IconButton(onClick = { onValueChange(if (value <= 0) max else value - 1) }) {
            Icon(Icons.Rounded.Remove, contentDescription = null, tint = IndustrialColors.TextPrimary)
        }
    }
}
