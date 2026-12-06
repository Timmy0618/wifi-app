package com.wifipulse.analyzer.ui.components

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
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

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(250.dp)
    ) {
        val leftPad = 44.dp.toPx()
        val rightPad = 18.dp.toPx()
        val topPad = 16.dp.toPx()
        val bottomPad = 28.dp.toPx()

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

        val yPaint = Paint().apply {
            isAntiAlias = true
            color = labelColor.toArgb()
            textSize = 10.5.dp.toPx()
            textAlign = Paint.Align.RIGHT
        }

        val xPaint = Paint().apply {
            isAntiAlias = true
            color = labelColor.toArgb()
            textSize = 10.dp.toPx()
            textAlign = Paint.Align.CENTER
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
                y + 3.5.dp.toPx(),
                yPaint
            )
        }

        val timeLabels = listOf(-60 to "-60s", -40 to "-40s", -20 to "-20s", 0 to nowLabel)
        val baseY = topPad + chartHeight
        for ((secOffset, label) in timeLabels) {
            val x = timeToX(latestTimestamp + secOffset * 1000L)
            drawContext.canvas.nativeCanvas.drawText(label, x, baseY + 18.dp.toPx(), xPaint)
        }

        for (ap in trackedAccessPoints) {
            val samples = signalHistory[ap.bssid]
                .orEmpty()
                .filter { it.timestampMs >= startTimestamp }
            if (samples.isEmpty()) continue

            val color = SignalColors.forBssid(ap.bssid)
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
