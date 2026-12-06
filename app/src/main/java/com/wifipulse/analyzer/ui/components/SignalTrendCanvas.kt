package com.wifipulse.analyzer.ui.components

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wifipulse.analyzer.R
import com.wifipulse.analyzer.model.SignalSample
import com.wifipulse.analyzer.model.WifiAccessPoint
import com.wifipulse.analyzer.ui.theme.SignalColors

/**
 * Real-time dBm signal strength trend chart over a rolling 60-second window.
 */
@Composable
fun SignalTrendCanvas(
    trackedAccessPoints: List<WifiAccessPoint>,
    signalHistory: Map<String, List<SignalSample>>,
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val nowLabel = stringResource(R.string.trend_now)
    val signal = SignalColors
    val description = stringResource(
        R.string.cd_trend_chart,
        chartApSummary(trackedAccessPoints)
    )
    val yPaint = remember { Paint().apply { isAntiAlias = true; textAlign = Paint.Align.RIGHT } }
    val xPaint = remember { Paint().apply { isAntiAlias = true; textAlign = Paint.Align.CENTER } }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(250.dp)
            .semantics { contentDescription = description }
    ) {
        // Axis labels are in sp so they follow the system font size; pads grow with them.
        yPaint.color = labelColor.toArgb()
        yPaint.textSize = 10.5.sp.toPx()
        xPaint.color = labelColor.toArgb()
        xPaint.textSize = 10.sp.toPx()

        val leftPad = maxOf(44.dp.toPx(), yPaint.measureText("-100") + 14.dp.toPx())
        val rightPad = 18.dp.toPx()
        val topPad = 16.dp.toPx()
        val bottomPad = 14.dp.toPx() + xPaint.textSize

        val chartWidth = (size.width - leftPad - rightPad).coerceAtLeast(1f)
        val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)

        val minDbm = -100f
        val maxDbm = -20f
        val windowMs = 60_000L

        val latestTimestamp = signalHistory.values
            .flatten()
            .maxOfOrNull { it.timestampMs }
            ?: System.currentTimeMillis()
        val startTimestamp = latestTimestamp - windowMs

        fun timeToX(ts: Long): Float {
            val fraction = ((ts - startTimestamp).toFloat() / windowMs.toFloat()).coerceIn(0f, 1f)
            return leftPad + fraction * chartWidth
        }

        fun dbmToY(dbm: Float): Float {
            val fraction = ((dbm - minDbm) / (maxDbm - minDbm)).coerceIn(0f, 1f)
            return topPad + chartHeight * (1f - fraction)
        }

        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
        for (dbm in listOf(-20, -40, -60, -80, -100)) {
            val y = dbmToY(dbm.toFloat())
            drawLine(
                color = gridColor,
                start = Offset(leftPad, y),
                end = Offset(size.width - rightPad, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = if (dbm == -100) null else dash
            )
            drawContext.canvas.nativeCanvas.drawText(
                "$dbm",
                leftPad - 8.dp.toPx(),
                y + yPaint.textSize / 3f,
                yPaint
            )
        }

        val timeLabels = listOf(-60 to "-60s", -40 to "-40s", -20 to "-20s", 0 to nowLabel)
        val baseY = topPad + chartHeight
        for ((secOffset, label) in timeLabels) {
            val x = timeToX(latestTimestamp + secOffset * 1000L)
            drawContext.canvas.nativeCanvas.drawText(label, x, baseY + 8.dp.toPx() + xPaint.textSize, xPaint)
        }

        for (ap in trackedAccessPoints) {
            val samples = signalHistory[ap.bssid]
                .orEmpty()
                .filter { it.timestampMs >= startTimestamp }
            if (samples.isEmpty()) continue

            val color = signal.forBssid(ap.bssid)
            val path = Path()
            samples.forEachIndexed { index, sample ->
                val x = timeToX(sample.timestampMs)
                val y = dbmToY(sample.rssiDbm.toFloat())
                if (index == 0) {
                    path.moveTo(x, y)
                } else {
                    val prev = samples[index - 1]
                    val prevX = timeToX(prev.timestampMs)
                    val prevY = dbmToY(prev.rssiDbm.toFloat())
                    val midX = (prevX + x) / 2f
                    path.cubicTo(midX, prevY, midX, y, x, y)
                }
            }

            if (samples.size >= 2) {
                drawPath(
                    path = path,
                    color = color,
                    style = Stroke(
                        width = 2.6.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            val last = samples.last()
            val lastOffset = Offset(timeToX(last.timestampMs), dbmToY(last.rssiDbm.toFloat()))
            drawCircle(color = color.copy(alpha = 0.25f), radius = 8.dp.toPx(), center = lastOffset)
            drawCircle(color = color, radius = 4.dp.toPx(), center = lastOffset)
        }
    }
}
