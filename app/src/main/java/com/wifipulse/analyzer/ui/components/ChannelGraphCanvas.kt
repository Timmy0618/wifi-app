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
import com.wifipulse.analyzer.ui.i18n.localizedSsid
import com.wifipulse.analyzer.R
import com.wifipulse.analyzer.model.ChannelRating
import com.wifipulse.analyzer.model.WifiAccessPoint
import com.wifipulse.analyzer.model.WifiBand
import com.wifipulse.analyzer.ui.theme.SignalColors
import kotlin.math.PI
import kotlin.math.cos

/**
 * Custom Canvas rendering parabolic/bell Wi-Fi channel overlap curves separated by frequency band,
 * with a glowing highlight band for the #1 recommended channel.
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
    val axisPaint = remember { Paint().apply { isAntiAlias = true; textAlign = Paint.Align.RIGHT } }
    val xAxisPaint = remember { Paint().apply { isAntiAlias = true; textAlign = Paint.Align.CENTER } }
    val labelPaint = remember { Paint().apply { isAntiAlias = true; textAlign = Paint.Align.CENTER } }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(270.dp)
            .semantics { contentDescription = description }
    ) {
        // Labels are in sp so they follow the system font size; pads grow with them.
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

        val minDbm = -100f
        val maxDbm = -20f

        val (minFreq, maxFreq, tickChannels) = when (band) {
            WifiBand.BAND_2_4_GHZ -> Triple(
                2400f,
                2484f,
                listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11)
            )
            WifiBand.BAND_5_GHZ -> Triple(
                5165f,
                5845f,
                listOf(36, 48, 64, 100, 116, 132, 149, 165)
            )
            WifiBand.BAND_6_GHZ -> Triple(
                5940f,
                7125f,
                listOf(5, 37, 69, 101, 133, 165, 197, 229)
            )
        }

        fun freqToX(freqMhz: Float): Float {
            val fraction = ((freqMhz - minFreq) / (maxFreq - minFreq)).coerceIn(0f, 1f)
            return leftPad + fraction * chartWidth
        }

        fun dbmToY(dbm: Float): Float {
            val fraction = ((dbm - minDbm) / (maxDbm - minDbm)).coerceIn(0f, 1f)
            return topPad + chartHeight * (1f - fraction)
        }

        // 1. Horizontal dBm grid lines
        val dbmTicks = listOf(-20, -40, -60, -80, -100)
        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
        for (dbm in dbmTicks) {
            val y = dbmToY(dbm.toFloat())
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
        if (recommendedChannel != null) {
            val recCenter = recommendedChannel.frequencyMhz.toFloat()
            val halfSpan = if (band == WifiBand.BAND_6_GHZ) 35f else 11f
            val x1 = freqToX(recCenter - halfSpan)
            val x2 = freqToX(recCenter + halfSpan)
            drawRoundRect(
                color = recommendedColor.copy(alpha = 0.13f),
                topLeft = Offset(x1, topPad),
                size = Size((x2 - x1).coerceAtLeast(8f), chartHeight),
                cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
            )
            val cx = freqToX(recCenter)
            drawLine(
                color = recommendedColor.copy(alpha = 0.7f),
                start = Offset(cx, topPad),
                end = Offset(cx, topPad + chartHeight),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
            )
            labelPaint.color = recommendedColor.toArgb()
            labelPaint.isFakeBoldText = true
            drawContext.canvas.nativeCanvas.drawText(
                "★ Ch ${recommendedChannel.channel}",
                cx,
                topPad - 6.dp.toPx(),
                labelPaint
            )
        }

        // 3. Draw AP parabolic/cosine-bell curves
        val baseY = dbmToY(minDbm)
        val sortedAps = accessPoints.sortedBy { it.rssiDbm } // weakest behind, strongest in front
        val retainedDashEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)

        for (ap in sortedAps) {
            val color = signal.forBssid(ap.bssid)
            val isHighlighted = selectedBssid == null || selectedBssid == ap.bssid
            val isRetained = !ap.isSeenInLatestScan
            val baseStrokeAlpha = if (isHighlighted) 0.95f else 0.22f
            val baseFillAlpha = if (selectedBssid == ap.bssid) 0.34f else if (isHighlighted) 0.18f else 0.05f
            val strokeAlpha = if (isRetained && selectedBssid != ap.bssid) baseStrokeAlpha * 0.62f else baseStrokeAlpha
            val fillAlpha = if (isRetained && selectedBssid != ap.bssid) baseFillAlpha * 0.5f else baseFillAlpha

            val halfWidth = if (band == WifiBand.BAND_2_4_GHZ && ap.channelWidth.mhz == 20) {
                11f
            } else {
                ap.channelWidth.halfWidthMhz
            }

            val startFreq = (ap.centerFrequencyMhz - halfWidth).coerceAtLeast(minFreq)
            val endFreq = (ap.centerFrequencyMhz + halfWidth).coerceAtMost(maxFreq)
            if (endFreq <= startFreq) continue

            val startX = freqToX(startFreq)
            val endX = freqToX(endFreq)
            val peakY = dbmToY(ap.rssiDbm.toFloat())
            val heightPx = (baseY - peakY).coerceAtLeast(4f)

            val strokePath = Path()
            val fillPath = Path()
            val steps = 28

            for (i in 0..steps) {
                val t = i.toFloat() / steps.toFloat() // 0..1
                val x = startX + (endX - startX) * t
                // Raised-cosine / parabolic hybrid bell for crisp Wi-Fi spectral shape
                val bell = (0.5 * (1.0 - cos(2.0 * PI * t))).toFloat()
                val shaped = kotlin.math.sqrt(bell.toDouble()).toFloat()
                val y = baseY - heightPx * shaped
                if (i == 0) {
                    strokePath.moveTo(x, y)
                    fillPath.moveTo(x, baseY)
                    fillPath.lineTo(x, y)
                } else {
                    strokePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(endX, baseY)
            fillPath.close()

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
                    width = if (selectedBssid == ap.bssid || ap.isConnected) 3.dp.toPx() else 2.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = if (isRetained) retainedDashEffect else null
                )
            )

            // Draw SSID label at curve peak for prominent or selected APs
            if (isHighlighted && (selectedBssid == ap.bssid || ap.rssiDbm >= -82 || accessPoints.size <= 8)) {
                val resolvedSsid = ap.ssid.ifBlank { hiddenSsidLabel }
                val labelText = if (resolvedSsid.length > 13) {
                    resolvedSsid.take(12) + "…"
                } else {
                    resolvedSsid
                }
                labelPaint.color = color.copy(alpha = strokeAlpha).toArgb()
                labelPaint.isFakeBoldText = selectedBssid == ap.bssid || ap.isConnected
                val peakX = (startX + endX) / 2f
                drawContext.canvas.nativeCanvas.drawText(
                    labelText,
                    peakX.coerceIn(leftPad + 28.dp.toPx(), size.width - rightPad - 28.dp.toPx()),
                    (peakY - 5.dp.toPx()).coerceAtLeast(topPad + 10.dp.toPx()),
                    labelPaint
                )
            }
        }

        // 4. X-axis channel tick labels; at large font scales label every other tick so they never collide.
        val tickSpacing = tickChannels.zipWithNext { a, b ->
            freqToX(band.channelToFrequencyMhz(b).toFloat()) - freqToX(band.channelToFrequencyMhz(a).toFloat())
        }.minOrNull() ?: Float.MAX_VALUE
        val widestLabel = tickChannels.maxOf { xAxisPaint.measureText("$it") } + 4.dp.toPx()
        val labelStep = if (tickSpacing < widestLabel) 2 else 1
        tickChannels.forEachIndexed { index, ch ->
            val freq = band.channelToFrequencyMhz(ch).toFloat()
            val x = freqToX(freq)
            drawLine(
                color = gridColor,
                start = Offset(x, baseY),
                end = Offset(x, baseY + 5.dp.toPx()),
                strokeWidth = 1.dp.toPx()
            )
            if (index % labelStep == 0) {
                drawContext.canvas.nativeCanvas.drawText(
                    "$ch",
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
