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
import com.wifipulse.analyzer.domain.analysis.ChartGeometry
import com.wifipulse.analyzer.model.SignalSample
import com.wifipulse.analyzer.model.WifiAccessPoint
import com.wifipulse.analyzer.ui.theme.SignalColors

/**
 * Thin Compose Canvas renderer for the rolling 60-second dBm signal trend chart.
 * Time-window clamping and dBm projection are computed by [ChartGeometry].
 */
@Composable
fun SignalTrendCanvas(
    trackedAccessPoints: List<WifiAccessPoint>,
    signalHistory: Map<String, List<SignalSample>>,
    referenceTimestampMs: Long,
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
    val projection = remember(trackedAccessPoints, signalHistory, referenceTimestampMs) {
        ChartGeometry.buildSignalTrend(
            trackedAccessPoints = trackedAccessPoints,
            signalHistory = signalHistory,
            referenceTimestampMs = referenceTimestampMs
        )
    }

    val yPaint = remember { Paint().apply { isAntiAlias = true; textAlign = Paint.Align.RIGHT } }
    val xPaint = remember { Paint().apply { isAntiAlias = true; textAlign = Paint.Align.CENTER } }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(250.dp)
            .semantics { contentDescription = description }
    ) {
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
        val baseY = topPad + chartHeight

        fun xPx(xFraction: Float): Float = leftPad + xFraction * chartWidth
        fun yPx(yFraction: Float): Float = topPad + yFraction * chartHeight

        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
        for ((dbm, yFraction) in projection.dbmTicks) {
            val y = yPx(yFraction)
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

        for ((secOffset, xFraction) in projection.timeTicks) {
            val label = if (secOffset == 0) nowLabel else "${secOffset}s"
            drawContext.canvas.nativeCanvas.drawText(
                label,
                xPx(xFraction),
                baseY + 8.dp.toPx() + xPaint.textSize,
                xPaint
            )
        }

        for (series in projection.series) {
            val color = signal.forBssid(series.ap.normalizedBssid)
            val path = Path()
            series.points.forEachIndexed { index, pt ->
                val x = xPx(pt.x)
                val y = yPx(pt.y)
                if (index == 0) {
                    path.moveTo(x, y)
                } else {
                    val prev = series.points[index - 1]
                    val prevX = xPx(prev.x)
                    val prevY = yPx(prev.y)
                    val midX = (prevX + x) / 2f
                    path.cubicTo(midX, prevY, midX, y, x, y)
                }
            }

            if (series.points.size >= 2) {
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

            val last = series.points.last()
            val lastOffset = Offset(xPx(last.x), yPx(last.y))
            drawCircle(color = color.copy(alpha = 0.25f), radius = 8.dp.toPx(), center = lastOffset)
            drawCircle(color = color, radius = 4.dp.toPx(), center = lastOffset)
        }
    }
}
