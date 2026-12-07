package com.wifipulse.analyzer.model

import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

enum class ChannelWidth(val mhz: Int, val label: String) {
    WIDTH_20_MHZ(20, "20 MHz"),
    WIDTH_40_MHZ(40, "40 MHz"),
    WIDTH_80_MHZ(80, "80 MHz"),
    WIDTH_160_MHZ(160, "160 MHz"),
    WIDTH_80_PLUS_80_MHZ(160, "80+80 MHz"),
    WIDTH_320_MHZ(320, "320 MHz");

    val halfWidthMhz: Float get() = mhz / 2f
}

enum class WifiStandard(val shortLabel: String?) {
    LEGACY("Legacy"),
    WIFI_4("Wi-Fi 4"),
    WIFI_5("Wi-Fi 5"),
    WIFI_6("Wi-Fi 6"),
    WIFI_6E("Wi-Fi 6E"),
    WIFI_7("Wi-Fi 7"),
    UNKNOWN(null)
}

/**
 * Single source of truth for RSSI quality percentage (0..100) and BSSID normalization.
 */
object SignalMetrics {
    fun qualityPercent(rssiDbm: Int): Int = when {
        rssiDbm >= -50 -> 100
        rssiDbm <= -100 -> 0
        else -> 2 * (rssiDbm + 100)
    }

    fun normalizeBssid(bssid: String): String = bssid.lowercase(Locale.US)
}

data class WifiAccessPoint(
    val bssid: String,
    val ssid: String,
    val band: WifiBand,
    val primaryFrequencyMhz: Int,
    val centerFrequencyMhz: Int,
    val primaryChannel: Int,
    val centerChannel: Int,
    val channelWidth: ChannelWidth,
    val rssiDbm: Int,
    val standard: WifiStandard,
    val security: String,
    val timestampMs: Long,
    val isConnected: Boolean = false,
    val isSeenInLatestScan: Boolean = true
) {
    val normalizedBssid: String
        get() = SignalMetrics.normalizeBssid(bssid)

    val effectiveHalfWidthMhz: Float
        get() = band.effectiveHalfWidthMhz(channelWidth)

    /**
     * Effective frequency span [startFrequencyMhz, endFrequencyMhz] occupied by this AP.
     */
    val startFrequencyMhz: Float
        get() = centerFrequencyMhz - channelWidth.halfWidthMhz

    val endFrequencyMhz: Float
        get() = centerFrequencyMhz + channelWidth.halfWidthMhz

    val signalQualityPercent: Int
        get() = SignalMetrics.qualityPercent(rssiDbm)

    /**
     * Free-space path loss rough distance estimate in meters.
     */
    val estimatedDistanceMeters: Double
        get() {
            val exp = (27.55 - (20.0 * log10(primaryFrequencyMhz.toDouble())) + abs(rssiDbm)) / 20.0
            return 10.0.pow(exp)
        }
}

/**
 * Connected Wi-Fi telemetry. [ssid] is null when Android reports `<unknown ssid>` and blank when hidden;
 * [ipAddress] is null when no IPv4 address is assigned.
 */
data class CurrentConnectionInfo(
    val ssid: String?,
    val bssid: String,
    val ipAddress: String?,
    val rssiDbm: Int,
    val linkSpeedMbps: Int,
    val txLinkSpeedMbps: Int?,
    val rxLinkSpeedMbps: Int?,
    val frequencyMhz: Int,
    val band: WifiBand,
    val channel: Int,
    val channelWidth: ChannelWidth,
    val standard: WifiStandard
) {
    val normalizedBssid: String
        get() = SignalMetrics.normalizeBssid(bssid)

    val signalQualityPercent: Int
        get() = SignalMetrics.qualityPercent(rssiDbm)
}

enum class CongestionLevel {
    EXCELLENT,
    GOOD,
    MODERATE,
    CONGESTED
}

enum class CleanChannelHighlight {
    PREFERRED_24_GHZ,
    DFS_5_GHZ,
    PSC_6_GHZ,
    GENERIC
}

/**
 * Semantic diagnosis emitted by [com.wifipulse.analyzer.domain.analysis.ChannelAnalyzer] so
 * UI presentation formats it into the active locale without duplicating domain rules.
 */
sealed interface ChannelDiagnosis {
    data class Clean(val highlight: CleanChannelHighlight) : ChannelDiagnosis

    data class Interfered(
        val coChannelCount: Int,
        val overlappingCount: Int,
        val strongestInterfererDbm: Int?,
        val isNonStandard24Ghz: Boolean,
        val isDfs5Ghz: Boolean
    ) : ChannelDiagnosis
}

data class ChannelRating(
    val channel: Int,
    val band: WifiBand,
    val frequencyMhz: Int,
    val score: Int,
    val stars: Float,
    val congestionLevel: CongestionLevel,
    val coChannelCount: Int,
    val overlappingCount: Int,
    val strongestInterfererDbm: Int?,
    val interferenceWeight: Double,
    val isDfs: Boolean,
    val isPreferred: Boolean,
    val isRecommended: Boolean = false,
    val diagnosis: ChannelDiagnosis
)

data class SignalSample(
    val timestampMs: Long,
    val rssiDbm: Int
)

enum class StabilityLevel {
    VERY_STABLE,
    STABLE,
    FLUCTUATING,
    UNSTABLE
}

data class SignalStabilityMetrics(
    val avgDbm: Double,
    val minDbm: Int,
    val maxDbm: Int,
    val stdDevDbm: Double,
    val sampleCount: Int,
    val level: StabilityLevel
) {
    val rangeDbm: Int get() = maxDbm - minDbm

    companion object {
        fun fromSamples(samples: List<SignalSample>): SignalStabilityMetrics? {
            if (samples.isEmpty()) return null
            val values = samples.map { it.rssiDbm }
            val avg = values.average()
            val min = values.min()
            val max = values.max()
            val variance = values.map { (it - avg) * (it - avg) }.average()
            val stdDev = sqrt(variance)

            val level = when {
                stdDev <= 1.8 && (max - min) <= 6 -> StabilityLevel.VERY_STABLE
                stdDev <= 3.5 && (max - min) <= 12 -> StabilityLevel.STABLE
                stdDev <= 6.0 -> StabilityLevel.FLUCTUATING
                else -> StabilityLevel.UNSTABLE
            }

            return SignalStabilityMetrics(
                avgDbm = avg,
                minDbm = min,
                maxDbm = max,
                stdDevDbm = stdDev,
                sampleCount = samples.size,
                level = level
            )
        }
    }
}

enum class ApSortOption {
    SIGNAL_DESC,
    CHANNEL_ASC,
    SSID_ASC
}
