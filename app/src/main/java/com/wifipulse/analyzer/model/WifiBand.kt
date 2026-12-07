package com.wifipulse.analyzer.model

/**
 * Wi-Fi frequency bands with US FCC channel tables, frequency conversions,
 * and spectral/chart geometry constants.
 */
enum class WifiBand(
    val displayName: String,
    val shortLabel: String,
    val minFreqMhz: Int,
    val maxFreqMhz: Int,
    val chartMinFreqMhz: Float,
    val chartMaxFreqMhz: Float,
    val chartTickChannels: List<Int>,
    val recommendedHighlightHalfSpanMhz: Float,
    val fccChannels: List<Int>,
    val dfsChannels: Set<Int> = emptySet(),
    val preferredChannels: Set<Int> = emptySet()
) {
    BAND_2_4_GHZ(
        displayName = "2.4 GHz",
        shortLabel = "2.4G",
        minFreqMhz = 2400,
        maxFreqMhz = 2500,
        chartMinFreqMhz = 2400f,
        chartMaxFreqMhz = 2484f,
        chartTickChannels = (1..11).toList(),
        recommendedHighlightHalfSpanMhz = 11f,
        fccChannels = (1..11).toList(),
        preferredChannels = setOf(1, 6, 11)
    ),
    BAND_5_GHZ(
        displayName = "5 GHz",
        shortLabel = "5G",
        minFreqMhz = 5150,
        maxFreqMhz = 5895,
        chartMinFreqMhz = 5165f,
        chartMaxFreqMhz = 5845f,
        chartTickChannels = listOf(36, 48, 64, 100, 116, 132, 149, 165),
        recommendedHighlightHalfSpanMhz = 11f,
        // FCC UNII-1 (36-48), UNII-2A DFS (52-64), UNII-2C DFS (100-144), UNII-3 (149-165)
        fccChannels = listOf(
            36, 40, 44, 48,
            52, 56, 60, 64,
            100, 104, 108, 112, 116, 120, 124, 128, 132, 136, 140, 144,
            149, 153, 157, 161, 165
        ),
        dfsChannels = setOf(
            52, 56, 60, 64,
            100, 104, 108, 112, 116, 120, 124, 128, 132, 136, 140, 144
        ),
        preferredChannels = setOf(36, 40, 44, 48, 149, 153, 157, 161, 165)
    ),
    BAND_6_GHZ(
        displayName = "6 GHz",
        shortLabel = "6G",
        minFreqMhz = 5925,
        maxFreqMhz = 7125,
        chartMinFreqMhz = 5940f,
        chartMaxFreqMhz = 7125f,
        chartTickChannels = listOf(5, 37, 69, 101, 133, 165, 197, 229),
        recommendedHighlightHalfSpanMhz = 35f,
        // FCC 6 GHz PSC (Preferred Scanning Channels, spaced every 80 MHz)
        fccChannels = listOf(5, 21, 37, 53, 69, 85, 101, 117, 133, 149, 165, 181, 197, 213, 229),
        preferredChannels = setOf(5, 21, 37, 53, 69, 85, 101, 117, 133, 149, 165, 181, 197, 213, 229)
    );

    fun isDfsChannel(channel: Int): Boolean = channel in dfsChannels

    fun isPreferredChannel(channel: Int): Boolean = channel in preferredChannels

    fun channelToFrequencyMhz(channel: Int): Int = when (this) {
        BAND_2_4_GHZ -> if (channel == 14) 2484 else 2407 + channel * 5
        BAND_5_GHZ -> 5000 + channel * 5
        BAND_6_GHZ -> if (channel == 2) 5935 else 5950 + channel * 5
    }

    /**
     * Effective spectral half-width in MHz for overlap scoring and curve rendering.
     * In 2.4 GHz, a nominal 20 MHz channel occupies a 22 MHz DSSS/OFDM mask (±11 MHz).
     */
    fun effectiveHalfWidthMhz(channelWidth: ChannelWidth): Float =
        if (this == BAND_2_4_GHZ && channelWidth == ChannelWidth.WIDTH_20_MHZ) {
            11f
        } else {
            channelWidth.halfWidthMhz
        }

    companion object {
        const val MIN_SIGNAL_DBM = -100f
        const val MAX_SIGNAL_DBM = -20f
        val SIGNAL_DBM_TICKS = listOf(-20, -40, -60, -80, -100)

        fun fromFrequencyMhz(freqMhz: Int): WifiBand = when {
            freqMhz in 2400..2500 -> BAND_2_4_GHZ
            freqMhz in 4900..5899 -> BAND_5_GHZ
            freqMhz in 5925..7125 -> BAND_6_GHZ
            else -> BAND_2_4_GHZ
        }

        fun frequencyToChannel(freqMhz: Int): Int = when {
            freqMhz == 2484 -> 14
            freqMhz in 2412..2472 -> (freqMhz - 2407) / 5
            freqMhz in 5160..5885 -> (freqMhz - 5000) / 5
            freqMhz == 5935 -> 2
            freqMhz in 5955..7115 -> (freqMhz - 5950) / 5
            else -> 0
        }
    }
}
