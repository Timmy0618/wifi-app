package com.wifipulse.analyzer.model

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow

enum class ChannelWidth(val mhz: Int, val label: String) {
    WIDTH_20_MHZ(20, "20 MHz"),
    WIDTH_40_MHZ(40, "40 MHz"),
    WIDTH_80_MHZ(80, "80 MHz"),
    WIDTH_160_MHZ(160, "160 MHz"),
    WIDTH_80_PLUS_80_MHZ(160, "80+80 MHz"),
    WIDTH_320_MHZ(320, "320 MHz");

    val halfWidthMhz: Float get() = mhz / 2f
}

enum class WifiStandard(val label: String, val shortLabel: String) {
    LEGACY("802.11a/b/g", "Legacy"),
    WIFI_4("Wi-Fi 4 (802.11n)", "Wi-Fi 4"),
    WIFI_5("Wi-Fi 5 (802.11ac)", "Wi-Fi 5"),
    WIFI_6("Wi-Fi 6 (802.11ax)", "Wi-Fi 6"),
    WIFI_6E("Wi-Fi 6E (6 GHz)", "Wi-Fi 6E"),
    WIFI_7("Wi-Fi 7 (802.11be)", "Wi-Fi 7"),
    UNKNOWN("未知標準", "未知")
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
    val displaySsid: String
        get() = ssid.ifBlank { "<隱藏網路>" }

    /**
     * Effective frequency span [startMhz, endMhz] occupied by this AP.
     */
    val startFrequencyMhz: Float
        get() = centerFrequencyMhz - channelWidth.halfWidthMhz

    val endFrequencyMhz: Float
        get() = centerFrequencyMhz + channelWidth.halfWidthMhz

    /**
     * Normalized signal quality percentage (0..100).
     */
    val signalQualityPercent: Int
        get() = when {
            rssiDbm >= -50 -> 100
            rssiDbm <= -100 -> 0
            else -> 2 * (rssiDbm + 100)
        }

    /**
     * Free-space path loss rough distance estimate in meters.
     */
    val estimatedDistanceMeters: Double
        get() {
            val exp = (27.55 - (20.0 * log10(primaryFrequencyMhz.toDouble())) + abs(rssiDbm)) / 20.0
            return 10.0.pow(exp)
        }
}

data class CurrentConnectionInfo(
    val ssid: String,
    val bssid: String,
    val ipAddress: String,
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
    val signalQualityPercent: Int
        get() = when {
            rssiDbm >= -50 -> 100
            rssiDbm <= -100 -> 0
            else -> 2 * (rssiDbm + 100)
        }
}

enum class CongestionLevel(val label: String) {
    EXCELLENT("極佳"),
    GOOD("良好"),
    MODERATE("普通"),
    CONGESTED("壅塞")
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
    val reason: String = ""
)

data class SignalSample(
    val timestampMs: Long,
    val rssiDbm: Int
)

enum class StabilityLevel(val label: String, val description: String) {
    VERY_STABLE("極穩定", "訊號幾乎無抖動，非常適合視訊會議與遊戲"),
    STABLE("良好穩定", "訊號穩定，日常串流與連線流暢"),
    FLUCTUATING("輕微波動", "有輕微起伏，可能存在干擾或距離稍遠"),
    UNSTABLE("不穩定", "訊號大幅震盪，建議切換頻道或靠近路由器")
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
            val stdDev = kotlin.math.sqrt(variance)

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

enum class ApSortOption(val label: String) {
    SIGNAL_DESC("訊號強度"),
    CHANNEL_ASC("頻道編號"),
    SSID_ASC("名稱 A–Z")
}
