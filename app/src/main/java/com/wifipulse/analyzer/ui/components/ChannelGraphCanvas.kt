package com.wifipulse.analyzer.ui.components

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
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
import com.wifipulse.analyzer.model.ChannelRating
import com.wifipulse.analyzer.model.SignalMetrics
import com.wifipulse.analyzer.model.WifiAccessPoint
import com.wifipulse.analyzer.model.WifiBand
import com.wifipulse.analyzer.ui.i18n.localizedSsid
import com.wifipulse.analyzer.ui.theme.SignalColors

/**
 * Thin Compose Canvas renderer for parabolic Wi-Fi channel overlap curves.
 * All RF frequency bounds and bell-curve coordinates are computed by [ChartGeometry].
 */
@Composable
fun ChannelGraphCanvas(
    band: WifiBand,
    accessPoints: List<WifiAccessPoint>,
    recommendedChannel: ChannelRating?,
    selectedBssid: String?,
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val signal = SignalColors
    val recommendedColor = signal.excellent
    val hiddenSsidLabel = stringResource(R.string.ap_hidden_ssid)
    val description = stringResource(
        R.string.cd_channel_graph,
        band.displayName,
        chartApSummary(accessPoints) +
            (recommendedChannel?.let { " " + stringResource(R.string.cd_channel_graph_best, it.channel) } ?: "")
    )
    val projection = remember(band, accessPoints, recommendedChannel) {
        ChartGeometry.buildChannelGraph(
            band = band,
            accessPoints = accessPoints,
            recommendedChannel = recommendedChannel
        )
    }
    val normalizedSelected = remember(selectedBssid) {
        selectedBssid?.let(SignalMetrics::normalizeBssid)
    }

    val axisPaint = remember { Paint().apply { isAntiAlias = true; textAlign = Paint.Align.RIGHT } }
    val xAxisPaint = remember { Paint().apply { isAntiAlias = true; textAlign = Paint.Align.CENTER } }
    val labelPaint = remember { Paint().apply { isAntiAlias = true; textAlign = Paint.Align.CENTER } }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(270.dp)
            .semantics { contentDescription = description }
    ) {
        axisPaint.color = labelColor.toArgb()
        axisPaint.textSize = 10.5.sp.toPx()
        xAxisPaint.color = labelColor.toArgb()
        xAxisPaint.textSize = 10.5.sp.toPx()
        labelPaint.textSize = 10.sp.toPx()

        val leftPad = maxOf(44.dp.toPx(), axisPaint.measureText("-100") + 14.dp.toPx())
        val rightPad = 16.dp.toPx()
        val topPad = 12.dp.toPx() + labelPaint.textSize
        val bottomPad = 16.dp.toPx() + xAxisPaint.textSize

        val chartWidth = (size.width - leftPad - rightPad).coerceAtLeast(1f)
        val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
        val baseY = topPad + chartHeight

        fun xPx(xFraction: Float): Float = leftPad + xFraction * chartWidth
        fun yPx(yFraction: Float): Float = topPad + yFraction * chartHeight

        // 1. Horizontal dBm grid lines
        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
        for ((dbm, yFraction) in projection.dbmTicks) {
            val y = yPx(yFraction)
            drawLine(
                color = gridColor,
                start = Offset(leftPad, y),
                end = Offset(size.width - rightPad, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = if (dbm == -100) null else dashEffect
            )
            drawContext.canvas.nativeCanvas.drawText(
                "$dbm",
                leftPad - 8.dp.toPx(),
                y + axisPaint.textSize / 3f,
                axisPaint
            )
        }

        // 2. Highlight recommended best channel column
        projection.recommendedSpan?.let { span ->
            val x1 = xPx(span.startXFraction)
            val x2 = xPx(span.endXFraction)
            val cx = xPx(span.centerXFraction)
            drawRoundRect(
                color = recommendedColor.copy(alpha = 0.13f),
                topLeft = Offset(x1, topPad),
                size = Size((x2 - x1).coerceAtLeast(8f), chartHeight),
                cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
            )
            drawLine(
                color = recommendedColor.copy(alpha = 0.7f),
                start = Offset(cx, topPad),
                end = Offset(cx, baseY),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
            )
            labelPaint.color = recommendedColor.toArgb()
            labelPaint.isFakeBoldText = true
            drawContext.canvas.nativeCanvas.drawText(
                "★ Ch ${span.channel}",
                cx,
                topPad - 6.dp.toPx(),
                labelPaint
            )
        }

        // 3. Draw AP bell curves
        val retainedDashEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
        for (curve in projection.curves) {
            val ap = curve.ap
            val color = signal.forBssid(ap.normalizedBssid)
            val isSelected = normalizedSelected == ap.normalizedBssid
            val isHighlighted = normalizedSelected == null || isSelected
            val isRetained = !ap.isSeenInLatestScan
            val baseStrokeAlpha = if (isHighlighted) 0.95f else 0.22f
            val baseFillAlpha = if (isSelected) 0.34f else if (isHighlighted) 0.18f else 0.05f
            val strokeAlpha = if (isRetained && !isSelected) baseStrokeAlpha * 0.62f else baseStrokeAlpha
            val fillAlpha = if (isRetained && !isSelected) baseFillAlpha * 0.5f else baseFillAlpha

            val strokePath = Path()
            val fillPath = Path()
            curve.points.forEachIndexed { index, pt ->
                val x = xPx(pt.x)
                val y = yPx(pt.y)
                if (index == 0) {
                    strokePath.moveTo(x, y)
                    fillPath.moveTo(x, baseY)
                    fillPath.lineTo(x, y)
                } else {
                    strokePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(xPx(curve.endXFraction), baseY)
            fillPath.close()

            val peakY = yPx(curve.peakYFraction)
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(color.copy(alpha = fillAlpha), Color.Transparent),
                    startY = peakY,
                    endY = baseY
                )
            )
            drawPath(
                path = strokePath,
                color = color.copy(alpha = strokeAlpha),
                style = Stroke(
                    width = if (isSelected || ap.isConnected) 3.dp.toPx() else 2.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = if (isRetained) retainedDashEffect else null
                )
            )

            if (isHighlighted && (isSelected || ap.rssiDbm >= -82 || accessPoints.size <= 8)) {
                val resolvedSsid = ap.ssid.ifBlank { hiddenSsidLabel }
                val labelText = if (resolvedSsid.length > 13) {
                    resolvedSsid.take(12) + "…"
                } else {
                    resolvedSsid
                }
                labelPaint.color = color.copy(alpha = strokeAlpha).toArgb()
                labelPaint.isFakeBoldText = isSelected || ap.isConnected
                drawContext.canvas.nativeCanvas.drawText(
                    labelText,
                    xPx(curve.peakXFraction).coerceIn(leftPad + 28.dp.toPx(), size.width - rightPad - 28.dp.toPx()),
                    (peakY - 5.dp.toPx()).coerceAtLeast(topPad + 10.dp.toPx()),
                    labelPaint
                )
            }
        }

        // 4. X-axis channel tick labels; thin every other tick at large font scales
        val tickSpacing = projection.channelTicks.zipWithNext { a, b ->
            xPx(b.xFraction) - xPx(a.xFraction)
        }.minOrNull() ?: Float.MAX_VALUE
        val widestLabel = projection.channelTicks.maxOf { xAxisPaint.measureText("${it.channel}") } + 4.dp.toPx()
        val labelStep = if (tickSpacing < widestLabel) 2 else 1
        projection.channelTicks.forEachIndexed { index, tick ->
            val x = xPx(tick.xFraction)
            drawLine(
                color = gridColor,
                start = Offset(x, baseY),
                end = Offset(x, baseY + 5.dp.toPx()),
                strokeWidth = 1.dp.toPx()
            )
            if (index % labelStep == 0) {
                drawContext.canvas.nativeCanvas.drawText(
                    "${tick.channel}",
                    x,
                    baseY + 8.dp.toPx() + xAxisPaint.textSize,
                    xAxisPaint
                )
            }
        }
    }
}

/** TalkBack summary of the APs a chart draws, e.g. "Home, channel 6, -52 dBm; …". */
@Composable
internal fun chartApSummary(accessPoints: List<WifiAccessPoint>): String =
    if (accessPoints.isEmpty()) {
        stringResource(R.string.cd_chart_no_data)
    } else {
        accessPoints.sortedByDescending { it.rssiDbm }.map {
            stringResource(R.string.cd_chart_ap_item, it.localizedSsid(), it.primaryChannel, it.rssiDbm)
        }.joinToString("; ")
    }
