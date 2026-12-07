package com.wifipulse.analyzer.domain.analysis

import com.wifipulse.analyzer.model.ChannelRating
import com.wifipulse.analyzer.model.SignalSample
import com.wifipulse.analyzer.model.WifiAccessPoint
import com.wifipulse.analyzer.model.WifiBand
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sqrt

/**
 * Pure-Kotlin chart projection geometry for [com.wifipulse.analyzer.ui.components.ChannelGraphCanvas]
 * and [com.wifipulse.analyzer.ui.components.SignalTrendCanvas].
 *
 * All output coordinates are normalized to [0f..1f] where:
 * - x = 0f is left edge, x = 1f is right edge
 * - y = 0f is top (-20 dBm), y = 1f is bottom (-100 dBm)
 */
object ChartGeometry {

    const val TREND_WINDOW_MS = 60_000L
    const val BELL_STEPS = 28

    data class NormalizedPoint(val x: Float, val y: Float)

    data class ChannelTick(val channel: Int, val xFraction: Float)

    data class RecommendedSpan(
        val channel: Int,
        val startXFraction: Float,
        val endXFraction: Float,
        val centerXFraction: Float
    )

    data class ChannelCurveProjection(
        val ap: WifiAccessPoint,
        val startXFraction: Float,
        val endXFraction: Float,
        val peakXFraction: Float,
        val peakYFraction: Float,
        val points: List<NormalizedPoint>
    )

    data class ChannelGraphProjection(
        val band: WifiBand,
        val dbmTicks: List<Pair<Int, Float>>,
        val channelTicks: List<ChannelTick>,
        val recommendedSpan: RecommendedSpan?,
        val curves: List<ChannelCurveProjection>
    )

    data class TrendSeriesProjection(
        val ap: WifiAccessPoint,
        val points: List<NormalizedPoint>
    )

    data class SignalTrendProjection(
        val dbmTicks: List<Pair<Int, Float>>,
        val timeTicks: List<Pair<Int, Float>>,
        val series: List<TrendSeriesProjection>
    )

    fun dbmToYFraction(dbm: Float): Float {
        val fraction = ((dbm - WifiBand.MIN_SIGNAL_DBM) /
            (WifiBand.MAX_SIGNAL_DBM - WifiBand.MIN_SIGNAL_DBM)).coerceIn(0f, 1f)
        return 1f - fraction
    }

    fun frequencyToXFraction(band: WifiBand, freqMhz: Float): Float =
        ((freqMhz - band.chartMinFreqMhz) / (band.chartMaxFreqMhz - band.chartMinFreqMhz))
            .coerceIn(0f, 1f)

    fun buildChannelGraph(
        band: WifiBand,
        accessPoints: List<WifiAccessPoint>,
        recommendedChannel: ChannelRating?
    ): ChannelGraphProjection {
        val dbmTicks = WifiBand.SIGNAL_DBM_TICKS.map { dbm -> dbm to dbmToYFraction(dbm.toFloat()) }
        val channelTicks = band.chartTickChannels.map { ch ->
            ChannelTick(
                channel = ch,
                xFraction = frequencyToXFraction(band, band.channelToFrequencyMhz(ch).toFloat())
            )
        }

        val recommendedSpan = recommendedChannel?.let { rec ->
            val centerFreq = rec.frequencyMhz.toFloat()
            val halfSpan = band.recommendedHighlightHalfSpanMhz
            RecommendedSpan(
                channel = rec.channel,
                startXFraction = frequencyToXFraction(band, centerFreq - halfSpan),
                endXFraction = frequencyToXFraction(band, centerFreq + halfSpan),
                centerXFraction = frequencyToXFraction(band, centerFreq)
            )
        }

        // Weakest behind, strongest in front
        val sortedAps = accessPoints.sortedBy { it.rssiDbm }
        val curves = sortedAps.mapNotNull { ap ->
            val halfWidth = ap.effectiveHalfWidthMhz
            val startFreq = (ap.centerFrequencyMhz - halfWidth).coerceAtLeast(band.chartMinFreqMhz)
            val endFreq = (ap.centerFrequencyMhz + halfWidth).coerceAtMost(band.chartMaxFreqMhz)
            if (endFreq <= startFreq) return@mapNotNull null

            val startX = frequencyToXFraction(band, startFreq)
            val endX = frequencyToXFraction(band, endFreq)
            val peakY = dbmToYFraction(ap.rssiDbm.toFloat())
            val heightFraction = (1f - peakY).coerceAtLeast(0.01f)

            val points = (0..BELL_STEPS).map { i ->
                val t = i.toFloat() / BELL_STEPS.toFloat()
                val x = startX + (endX - startX) * t
                val bell = (0.5 * (1.0 - cos(2.0 * PI * t)))
                val shaped = sqrt(bell).toFloat()
                val y = 1f - heightFraction * shaped
                NormalizedPoint(x, y)
            }

            ChannelCurveProjection(
                ap = ap,
                startXFraction = startX,
                endXFraction = endX,
                peakXFraction = (startX + endX) / 2f,
                peakYFraction = peakY,
                points = points
            )
        }

        return ChannelGraphProjection(
            band = band,
            dbmTicks = dbmTicks,
            channelTicks = channelTicks,
            recommendedSpan = recommendedSpan,
            curves = curves
        )
    }

    fun buildSignalTrend(
        trackedAccessPoints: List<WifiAccessPoint>,
        signalHistory: Map<String, List<SignalSample>>,
        referenceTimestampMs: Long
    ): SignalTrendProjection {
        val latestTimestamp = signalHistory.values
            .asSequence()
            .flatten()
            .maxOfOrNull { it.timestampMs }
            ?: referenceTimestampMs
        val startTimestamp = latestTimestamp - TREND_WINDOW_MS

        fun timeToXFraction(ts: Long): Float =
            ((ts - startTimestamp).toFloat() / TREND_WINDOW_MS.toFloat()).coerceIn(0f, 1f)

        val dbmTicks = WifiBand.SIGNAL_DBM_TICKS.map { dbm -> dbm to dbmToYFraction(dbm.toFloat()) }
        val timeTicks = listOf(-60, -40, -20, 0).map { secOffset ->
            secOffset to timeToXFraction(latestTimestamp + secOffset * 1000L)
        }

        val series = trackedAccessPoints.mapNotNull { ap ->
            val samples = signalHistory[ap.normalizedBssid]
                .orEmpty()
                .filter { it.timestampMs >= startTimestamp }
            if (samples.isEmpty()) return@mapNotNull null

            val points = samples.map { sample ->
                NormalizedPoint(
                    x = timeToXFraction(sample.timestampMs),
                    y = dbmToYFraction(sample.rssiDbm.toFloat())
                )
            }
            TrendSeriesProjection(ap = ap, points = points)
        }

        return SignalTrendProjection(
            dbmTicks = dbmTicks,
            timeTicks = timeTicks,
            series = series
        )
    }
}
