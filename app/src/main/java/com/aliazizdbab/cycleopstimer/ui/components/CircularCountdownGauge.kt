package com.aliazizdbab.cycleopstimer.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aliazizdbab.cycleopstimer.ui.theme.IndustrialColors

@Composable
fun CircularCountdownGauge(
    formattedTime: String,
    phaseName: String,
    statusLabel: String,
    cycleLabel: String,
    phasePositionLabel: String,
    progressFraction: Float,
    accentColor: Color,
    isRunning: Boolean,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 220),
        label = "ringProgress"
    )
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

    Box(
        modifier = modifier
            .sizeIn(maxWidth = maxSize, maxHeight = maxSize)
            .aspectRatio(1f),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            val strokePx = strokeWidthDp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(inset, inset)

            // Outer subtle glow ring
            drawArc(
                color = animatedAccent.copy(alpha = if (isRunning) 0.16f else 0.08f),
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

            // Remaining progress sweep (starts full at 12 o'clock and sweeps down cleanly)
            val remainingSweep = (1f - animatedProgress).coerceIn(0f, 1f) * 360f
            drawArc(
                color = animatedAccent,
                startAngle = -90f,
                sweepAngle = remainingSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }

        Column(
            modifier = Modifier.padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Status Pill
            Box(
                modifier = Modifier
                    .background(
                        color = animatedAccent.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(999.dp)
                    )
                    .border(
                        width = 1.dp,
                        color = animatedAccent.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(999.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = animatedAccent,
                    fontWeight = FontWeight.ExtraBold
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
        }
    }
}
