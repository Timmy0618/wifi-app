package com.wifipulse.analyzer.domain

import com.wifipulse.analyzer.model.ChannelRating
import com.wifipulse.analyzer.model.CongestionLevel
import com.wifipulse.analyzer.model.WifiAccessPoint
import com.wifipulse.analyzer.model.WifiBand
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure domain engine that evaluates FCC Wi-Fi channels per frequency band
 * and recommends the cleanest channel based on signal strength (dBm) and spectral overlap.
 */
object ChannelAnalyzer {

    /**
     * Analyzes every FCC channel in [band] and returns ratings sorted by channel number,
     * with the single best channel marked [ChannelRating.isRecommended] = true.
     *
     * @param band Target frequency band (2.4 GHz, 5 GHz, or 6 GHz).
     * @param accessPoints All scanned APs (automatically filtered to [band]).
     * @param excludeBssid Optional BSSID of the user's own connected AP so self-interference is ignored.
     */
    fun analyzeBand(
        band: WifiBand,
        accessPoints: List<WifiAccessPoint>,
        excludeBssid: String? = null
    ): List<ChannelRating> {
        val bandAps = accessPoints.filter { ap ->
            ap.band == band && (excludeBssid == null || !ap.bssid.equals(excludeBssid, ignoreCase = true))
        }

        val rawRatings = band.fccChannels.map { channel ->
            evaluateChannel(band = band, channel = channel, bandAps = bandAps)
        }

        val bestChannel = rawRatings
            .sortedWith(
                compareByDescending<ChannelRating> { it.score }
                    .thenBy { it.isDfs }
                    .thenByDescending { it.isPreferred }
                    .thenBy { it.coChannelCount + it.overlappingCount }
            )
            .firstOrNull()
            ?.channel

        return rawRatings.map { rating ->
            if (rating.channel == bestChannel) {
                rating.copy(isRecommended = true)
            } else {
                rating
            }
        }
    }

    fun getBestChannel(
        band: WifiBand,
        accessPoints: List<WifiAccessPoint>,
        excludeBssid: String? = null
    ): ChannelRating? {
        return analyzeBand(band, accessPoints, excludeBssid).firstOrNull { it.isRecommended }
    }

    private fun evaluateChannel(
        band: WifiBand,
        channel: Int,
        bandAps: List<WifiAccessPoint>
    ): ChannelRating {
        val candFreqMhz = band.channelToFrequencyMhz(channel)
        val candStartMhz = candFreqMhz - 10f
        val candEndMhz = candFreqMhz + 10f

        var coChannelCount = 0
        var overlappingCount = 0
        var strongestInterfererDbm: Int? = null
        var totalInterference = 0.0

        for (ap in bandAps) {
            val overlapFactor = computeOverlapFactor(
                band = band,
                candChannel = channel,
                candFreqMhz = candFreqMhz,
                candStartMhz = candStartMhz,
                candEndMhz = candEndMhz,
                ap = ap
            )

            if (overlapFactor > 0.0) {
                val isCoChannel = ap.primaryChannel == channel || ap.centerChannel == channel
                if (isCoChannel) {
                    coChannelCount++
                } else {
                    overlappingCount++
                }

                if (strongestInterfererDbm == null || ap.rssiDbm > strongestInterfererDbm) {
                    strongestInterfererDbm = ap.rssiDbm
                }

                // Convert RSSI (-100..-25 dBm) into exponential interference weight
                val clampedRssi = ap.rssiDbm.coerceIn(-100, -20)
                val powerWeight = 10.0.pow((clampedRssi + 95.0) / 18.0)
                totalInterference += powerWeight * overlapFactor
            }
        }

        // Convert interference sum into a smooth 0..100 score
        val interferencePenalty = if (totalInterference <= 0.0) {
            0.0
        } else {
            // Logarithmic compression so single faint AP barely hurts, while multiple strong APs drop sharply
            (ln(1.0 + totalInterference * 0.45) * 16.5).coerceAtMost(95.0)
        }

        val isDfs = band.isDfsChannel(channel)
        val isPreferred = band.isPreferredChannel(channel)

        val structuralAdjustment = when (band) {
            // Favor canonical non-overlapping channels 1, 6, 11 in 2.4 GHz
            WifiBand.BAND_2_4_GHZ -> if (isPreferred) 0.0 else -8.0
            // Slight tie-breaker preference for non-DFS channels in 5 GHz (no radar wait)
            WifiBand.BAND_5_GHZ -> if (isDfs) -4.0 else 0.0
            WifiBand.BAND_6_GHZ -> 0.0
        }

        val finalScore = (100.0 - interferencePenalty + structuralAdjustment)
            .roundToInt()
            .coerceIn(5, 100)

        val stars = ((finalScore / 20.0) * 2.0).roundToInt() / 2.0f

        val congestionLevel = when {
            finalScore >= 82 -> CongestionLevel.EXCELLENT
            finalScore >= 62 -> CongestionLevel.GOOD
            finalScore >= 40 -> CongestionLevel.MODERATE
            else -> CongestionLevel.CONGESTED
        }

        val reason = buildReason(
            band = band,
            coChannelCount = coChannelCount,
            overlappingCount = overlappingCount,
            strongestInterfererDbm = strongestInterfererDbm,
            isDfs = isDfs,
            isPreferred = isPreferred
        )

        return ChannelRating(
            channel = channel,
            band = band,
            frequencyMhz = candFreqMhz,
            score = finalScore,
            stars = stars.coerceIn(0.5f, 5.0f),
            congestionLevel = congestionLevel,
            coChannelCount = coChannelCount,
            overlappingCount = overlappingCount,
            strongestInterfererDbm = strongestInterfererDbm,
            interferenceWeight = totalInterference,
            isDfs = isDfs,
            isPreferred = isPreferred,
            reason = reason
        )
    }

    private fun computeOverlapFactor(
        band: WifiBand,
        candChannel: Int,
        candFreqMhz: Int,
        candStartMhz: Float,
        candEndMhz: Float,
        ap: WifiAccessPoint
    ): Double {
        return when (band) {
            WifiBand.BAND_2_4_GHZ -> {
                val deltaMhz = abs(candFreqMhz - ap.centerFrequencyMhz).toDouble()
                val maskHalfWidth = ap.channelWidth.halfWidthMhz.toDouble() + 11.0
                when {
                    deltaMhz == 0.0 -> 1.0
                    deltaMhz < maskHalfWidth -> {
                        val linearOverlap = (1.0 - deltaMhz / maskHalfWidth).coerceIn(0.0, 1.0)
                        // Partial adjacent-channel overlap causes non-coordinated ACI noise
                        (linearOverlap * 1.15).coerceAtMost(1.0)
                    }
                    else -> 0.0
                }
            }
            WifiBand.BAND_5_GHZ, WifiBand.BAND_6_GHZ -> {
                val overlapStart = max(candStartMhz, ap.startFrequencyMhz)
                val overlapEnd = min(candEndMhz, ap.endFrequencyMhz)
                val overlapMhz = overlapEnd - overlapStart
                if (overlapMhz > 0f) {
                    val base = (overlapMhz / 20f).toDouble().coerceIn(0.0, 1.0)
                    if (ap.primaryChannel == candChannel) 1.0 else base * 0.85
                } else {
                    0.0
                }
            }
        }
    }

    private fun buildReason(
        band: WifiBand,
        coChannelCount: Int,
        overlappingCount: Int,
        strongestInterfererDbm: Int?,
        isDfs: Boolean,
        isPreferred: Boolean
    ): String {
        if (coChannelCount == 0 && overlappingCount == 0) {
            return when {
                band == WifiBand.BAND_2_4_GHZ && isPreferred -> "無同頻與鄰頻干擾，且為標準不重疊頻道"
                band == WifiBand.BAND_5_GHZ && isDfs -> "完全無干擾（DFS 雷達偵測頻道，需路由器支援）"
                band == WifiBand.BAND_6_GHZ -> "6 GHz PSC 優先掃描頻道，無鄰近網路干擾"
                else -> "完全無同頻與重疊干擾，環境極為乾淨"
            }
        }

        val parts = mutableListOf<String>()
        if (coChannelCount > 0) parts += "同頻 $coChannelCount 台"
        if (overlappingCount > 0) parts += "重疊干擾 $overlappingCount 台"
        if (strongestInterfererDbm != null) parts += "最強干擾 $strongestInterfererDbm dBm"
        if (band == WifiBand.BAND_2_4_GHZ && !isPreferred) parts += "非標準 1/6/11 頻道"
        if (band == WifiBand.BAND_5_GHZ && isDfs) parts += "DFS 頻道"
        return parts.joinToString(" · ")
    }
}
