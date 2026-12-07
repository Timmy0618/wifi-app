package com.wifipulse.analyzer.domain.analysis

import com.wifipulse.analyzer.model.ChannelDiagnosis
import com.wifipulse.analyzer.model.ChannelWidth
import com.wifipulse.analyzer.model.CleanChannelHighlight
import com.wifipulse.analyzer.model.SignalSample
import com.wifipulse.analyzer.model.SignalStabilityMetrics
import com.wifipulse.analyzer.model.StabilityLevel
import com.wifipulse.analyzer.model.WifiAccessPoint
import com.wifipulse.analyzer.model.WifiBand
import com.wifipulse.analyzer.model.WifiStandard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelAnalyzerTest {

    @Test
    fun `2_4GHz recommends clean non-overlapping channel 11 when 1 and 6 are crowded`() {
        val aps = listOf(
            makeAp("00:01", WifiBand.BAND_2_4_GHZ, 1, 1, ChannelWidth.WIDTH_20_MHZ, -48),
            makeAp("00:02", WifiBand.BAND_2_4_GHZ, 1, 1, ChannelWidth.WIDTH_20_MHZ, -55),
            makeAp("00:03", WifiBand.BAND_2_4_GHZ, 6, 6, ChannelWidth.WIDTH_20_MHZ, -50),
            makeAp("00:04", WifiBand.BAND_2_4_GHZ, 6, 6, ChannelWidth.WIDTH_20_MHZ, -62)
        )

        val best = ChannelAnalyzer.getBestChannel(WifiBand.BAND_2_4_GHZ, aps)
        assertNotNull(best)
        assertEquals(11, best!!.channel)
        assertTrue(best.score >= 95)
        assertEquals(
            ChannelDiagnosis.Clean(CleanChannelHighlight.PREFERRED_24_GHZ),
            best.diagnosis
        )
    }

    @Test
    fun `5GHz penalizes channels overlapped by an 80 MHz AP on 36-48`() {
        val aps = listOf(
            // 80 MHz bonded AP centered at Ch 42 covers Ch 36, 40, 44, 48
            makeAp("11:01", WifiBand.BAND_5_GHZ, 36, 42, ChannelWidth.WIDTH_80_MHZ, -45)
        )

        val ratings = ChannelAnalyzer.analyzeBand(WifiBand.BAND_5_GHZ, aps)
        val ch44 = ratings.first { it.channel == 44 }
        val ch149 = ratings.first { it.channel == 149 }

        assertTrue("Ch 44 should detect overlapping 80 MHz AP", ch44.overlappingCount >= 1)
        assertTrue("Clean Ch 149 should outscore overlapped Ch 44", ch149.score > ch44.score)
        assertEquals(0, ch149.coChannelCount)
        assertEquals(0, ch149.overlappingCount)
        assertTrue(ch44.diagnosis is ChannelDiagnosis.Interfered)
        assertEquals(ChannelDiagnosis.Clean(CleanChannelHighlight.GENERIC), ch149.diagnosis)
    }

    @Test
    fun `excluding connected BSSID prevents self-interference penalty`() {
        val myBssid = "AA:BB:CC:DD:EE:FF"
        val aps = listOf(
            makeAp(myBssid, WifiBand.BAND_2_4_GHZ, 6, 6, ChannelWidth.WIDTH_20_MHZ, -38),
            makeAp("00:11", WifiBand.BAND_2_4_GHZ, 1, 1, ChannelWidth.WIDTH_20_MHZ, -52),
            makeAp("00:22", WifiBand.BAND_2_4_GHZ, 11, 11, ChannelWidth.WIDTH_20_MHZ, -54)
        )

        val best = ChannelAnalyzer.getBestChannel(
            band = WifiBand.BAND_2_4_GHZ,
            accessPoints = aps,
            excludeBssid = myBssid
        )
        assertNotNull(best)
        assertEquals(6, best!!.channel)
        assertEquals(100, best.score)
    }

    @Test
    fun `6GHz frequency and PSC channel mapping emits PSC diagnosis`() {
        assertEquals(WifiBand.BAND_6_GHZ, WifiBand.fromFrequencyMhz(6135))
        assertEquals(37, WifiBand.frequencyToChannel(6135))
        assertEquals(6135, WifiBand.BAND_6_GHZ.channelToFrequencyMhz(37))

        val best6g = ChannelAnalyzer.getBestChannel(WifiBand.BAND_6_GHZ, emptyList())
        assertNotNull(best6g)
        assertEquals(ChannelDiagnosis.Clean(CleanChannelHighlight.PSC_6_GHZ), best6g!!.diagnosis)
    }

    @Test
    fun `signal stability metrics classify steady vs jittery signals accurately`() {
        val steady = listOf(-45, -46, -45, -44, -45).mapIndexed { i, dbm ->
            SignalSample(i * 1000L, dbm)
        }
        val steadyMetrics = SignalStabilityMetrics.fromSamples(steady)
        assertNotNull(steadyMetrics)
        assertEquals(StabilityLevel.VERY_STABLE, steadyMetrics!!.level)

        val jittery = listOf(-42, -68, -48, -74, -45).mapIndexed { i, dbm ->
            SignalSample(i * 1000L, dbm)
        }
        val jitteryMetrics = SignalStabilityMetrics.fromSamples(jittery)
        assertNotNull(jitteryMetrics)
        assertEquals(StabilityLevel.UNSTABLE, jitteryMetrics!!.level)
    }

    private fun makeAp(
        bssid: String,
        band: WifiBand,
        primaryCh: Int,
        centerCh: Int,
        width: ChannelWidth,
        rssi: Int
    ): WifiAccessPoint = WifiAccessPoint(
        bssid = bssid,
        ssid = "AP_$bssid",
        band = band,
        primaryFrequencyMhz = band.channelToFrequencyMhz(primaryCh),
        centerFrequencyMhz = band.channelToFrequencyMhz(centerCh),
        primaryChannel = primaryCh,
        centerChannel = centerCh,
        channelWidth = width,
        rssiDbm = rssi,
        standard = WifiStandard.WIFI_6,
        security = "WPA3",
        timestampMs = 0L
    )
}
