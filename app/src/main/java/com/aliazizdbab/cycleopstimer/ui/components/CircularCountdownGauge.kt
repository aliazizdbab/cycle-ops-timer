package com.aliazizdbab.cycleopstimer.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aliazizdbab.cycleopstimer.R
import com.aliazizdbab.cycleopstimer.engine.TimerMath
import com.aliazizdbab.cycleopstimer.ui.theme.IndustrialColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToLong
import kotlin.math.sin

@Composable
fun CircularCountdownGauge(
    remainingMillis: Long,
    phaseDurationMillis: Long,
    phaseName: String,
    statusLabel: String,
    cycleLabel: String,
    phasePositionLabel: String,
    accentColor: Color,
    isRunning: Boolean,
    onAdjustRemainingMillis: (Long) -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val latestRemaining by rememberUpdatedState(remainingMillis)
    val latestDuration by rememberUpdatedState(phaseDurationMillis.coerceAtLeast(1_000L))
    val latestOnAdjust by rememberUpdatedState(onAdjustRemainingMillis)

    var isDragging by remember { mutableStateOf(false) }
    var dragStartMillis by remember { mutableLongStateOf(remainingMillis) }
    var dragFraction by remember { mutableFloatStateOf(1f) }
    var scrubbedMillis by remember { mutableLongStateOf(remainingMillis) }
    var lastHapticBucket by remember { mutableLongStateOf(-1L) }

    val liveRemainingFraction = if (phaseDurationMillis > 0L) {
        (remainingMillis.toFloat() / phaseDurationMillis.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val animatedLiveFraction by animateFloatAsState(
        targetValue = liveRemainingFraction,
        animationSpec = tween(durationMillis = 200),
        label = "ringRemaining"
    )

    val displayedRemainingFraction = if (isDragging) dragFraction else animatedLiveFraction
    val displayedMillis = if (isDragging) scrubbedMillis else remainingMillis
    val showHours = phaseDurationMillis >= 3600_000L
    val formattedTime = TimerMath.formatCountdown(displayedMillis, alwaysShowHours = showHours)

    val animatedAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(durationMillis = 300),
        label = "ringAccent"
    )

    val maxSize: Dp = if (compact) 250.dp else 330.dp
    val strokeWidthDp: Dp = if (compact) 14.dp else 18.dp
    val digitSize = when {
        formattedTime.length > 5 && compact -> 38.sp
        formattedTime.length > 5 -> 48.sp
        compact -> 50.sp
        else -> 66.sp
    }

    val deltaSecondsWhileDragging = ((scrubbedMillis - dragStartMillis) / 1000L)
    val effectiveStatusLabel = if (isDragging) {
        val sign = if (deltaSecondsWhileDragging >= 0L) "+" else "-"
        val absFormatted = TimerMath.formatDurationSeconds(abs(deltaSecondsWhileDragging))
        "${stringResource(R.string.status_adjusting)} ($sign$absFormatted)"
    } else {
        statusLabel
    }

    Box(
        modifier = modifier
            .sizeIn(maxWidth = maxSize, maxHeight = maxSize)
            .aspectRatio(1f),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp)
                .pointerInput(Unit) {
                    fun touchAngleClockwiseFromTop(pos: Offset): Float {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val rad = atan2(pos.y - cy, pos.x - cx)
                        val deg = (rad * 180.0 / PI).toFloat() + 90f
                        return ((deg % 360f) + 360f) % 360f
                    }

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val strokePx = strokeWidthDp.toPx()
                        val arcRadius = (minOf(size.width, size.height) - strokePx) / 2f
                        val dist = hypot(down.position.x - cx, down.position.y - cy)
                        val hitBand = maxOf(strokePx * 2.5f, 48.dp.toPx())

                        if (dist !in (arcRadius - hitBand)..(arcRadius + hitBand) || latestDuration < 2_000L) {
                            return@awaitEachGesture
                        }

                        down.consume()
                        isDragging = true
                        dragStartMillis = latestRemaining
                        val minFrac = (1_000f / latestDuration.toFloat()).coerceIn(0.001f, 1f)
                        dragFraction = (latestRemaining.toFloat() / latestDuration.toFloat()).coerceIn(minFrac, 1f)
                        scrubbedMillis = latestRemaining
                        var lastAngleDeg = touchAngleClockwiseFromTop(down.position)
                        lastHapticBucket = -1L
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)

                        val finished = drag(down.id) { change ->
                            change.consume()
                            val newAngle = touchAngleClockwiseFromTop(change.position)
                            var deltaDeg = newAngle - lastAngleDeg
                            if (deltaDeg > 180f) deltaDeg -= 360f
                            if (deltaDeg < -180f) deltaDeg += 360f
                            lastAngleDeg = newAngle

                            dragFraction = (dragFraction + (deltaDeg / 360f)).coerceIn(minFrac, 1f)
                            val rawMs = (dragFraction * latestDuration.toDouble()).roundToLong()
                            val snappedMs = snapMillisForDial(rawMs, latestDuration)
                            scrubbedMillis = snappedMs

                            val hapticStepMs = when {
                                latestDuration >= 20 * 60_000L -> 15_000L
                                latestDuration >= 5 * 60_000L -> 5_000L
                                else -> 1_000L
                            }
                            val bucket = snappedMs / hapticStepMs
                            if (bucket != lastHapticBucket) {
                                lastHapticBucket = bucket
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }

                        isDragging = false
                        if (finished) {
                            latestOnAdjust(scrubbedMillis)
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    }
                }
        ) {
            val strokePx = strokeWidthDp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(inset, inset)
            val arcRadius = arcSize.width / 2f
            val center = Offset(size.width / 2f, size.height / 2f)

            // Outer subtle glow ring
            drawArc(
                color = animatedAccent.copy(alpha = if (isDragging) 0.28f else if (isRunning) 0.16f else 0.08f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx + 10.dp.toPx(), cap = StrokeCap.Round)
            )

            // Track background
            drawArc(
                color = IndustrialColors.SurfaceElevated,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Remaining progress arc sweeping clockwise from 12 o'clock
            val remainingSweep = displayedRemainingFraction.coerceIn(0f, 1f) * 360f
            drawArc(
                color = animatedAccent,
                startAngle = -90f,
                sweepAngle = remainingSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Draggable rotary handle knob at the active arc tip
            val knobAngleRad = ((-90f + remainingSweep) * PI / 180.0)
            val knobCenter = Offset(
                x = center.x + (arcRadius * cos(knobAngleRad)).toFloat(),
                y = center.y + (arcRadius * sin(knobAngleRad)).toFloat()
            )
            if (isDragging) {
                drawCircle(
                    color = animatedAccent.copy(alpha = 0.35f),
                    radius = strokePx * 1.15f,
                    center = knobCenter
                )
            }
            drawCircle(
                color = Color.White,
                radius = if (isDragging) strokePx * 0.72f else strokePx * 0.56f,
                center = knobCenter
            )
            drawCircle(
                color = animatedAccent,
                radius = if (isDragging) strokePx * 0.42f else strokePx * 0.32f,
                center = knobCenter
            )
        }

        Column(
            modifier = Modifier.padding(horizontal = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Status / Adjusting Pill
            Box(
                modifier = Modifier
                    .background(
                        color = animatedAccent.copy(alpha = if (isDragging) 0.28f else 0.18f),
                        shape = RoundedCornerShape(999.dp)
                    )
                    .border(
                        width = if (isDragging) 1.5.dp else 1.dp,
                        color = animatedAccent.copy(alpha = if (isDragging) 0.95f else 0.6f),
                        shape = RoundedCornerShape(999.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    text = effectiveStatusLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isDragging) Color.White else animatedAccent,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.height(if (compact) 6.dp else 10.dp))

            // Keep digits strictly LTR even when UI is Arabic RTL so MM:SS never reverses
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = formattedTime,
                    fontSize = digitSize,
                    lineHeight = digitSize * 1.05f,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                    color = IndustrialColors.TextPrimary,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(if (compact) 4.dp else 8.dp))

            Text(
                text = phaseName,
                style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                color = animatedAccent,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "$cycleLabel · $phasePositionLabel",
                style = MaterialTheme.typography.bodyMedium,
                color = IndustrialColors.TextSecondary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (!compact) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.drag_ring_hint),
                    style = MaterialTheme.typography.labelMedium,
                    color = IndustrialColors.TextMuted,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun snapMillisForDial(rawMillis: Long, phaseDurationMillis: Long): Long {
    val clamped = rawMillis.coerceIn(1_000L, phaseDurationMillis)
    if (clamped >= phaseDurationMillis - 2_000L) return phaseDurationMillis
    if (clamped <= 15_000L) {
        return ((clamped + 500L) / 1_000L).coerceAtLeast(1L) * 1_000L
    }
    val stepMs = when {
        phaseDurationMillis >= 20 * 60_000L -> 10_000L
        phaseDurationMillis >= 5 * 60_000L -> 5_000L
        else -> 1_000L
    }
    val snapped = ((clamped + (stepMs / 2L)) / stepMs) * stepMs
    return snapped.coerceIn(1_000L, phaseDurationMillis)
}
