package com.wifipulse.analyzer

import com.wifipulse.analyzer.domain.ApScanMerger
import com.wifipulse.analyzer.domain.ChannelAnalyzer
import com.wifipulse.analyzer.model.ChannelWidth
import com.wifipulse.analyzer.model.SignalSample
import com.wifipulse.analyzer.model.SignalStabilityMetrics
import com.wifipulse.analyzer.model.StabilityLevel
import com.wifipulse.analyzer.model.WifiAccessPoint
import com.wifipulse.analyzer.model.WifiBand
import com.wifipulse.analyzer.model.WifiStandard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun `6GHz frequency and PSC channel mapping works accurately`() {
        assertEquals(WifiBand.BAND_6_GHZ, WifiBand.fromFrequencyMhz(6135))
        assertEquals(37, WifiBand.frequencyToChannel(6135))
        assertEquals(6135, WifiBand.BAND_6_GHZ.channelToFrequencyMhz(37))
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

    @Test
    fun `scan merger accumulates partial batches and marks missing APs as retained`() {
        val scan1 = listOf(
            makeAp("AA:01", WifiBand.BAND_2_4_GHZ, 1, 1, ChannelWidth.WIDTH_20_MHZ, -50),
            makeAp("AA:02", WifiBand.BAND_2_4_GHZ, 6, 6, ChannelWidth.WIDTH_20_MHZ, -62)
        )
        val afterScan1 = ApScanMerger.merge(existing = emptyList(), incoming = scan1)
        assertEquals(2, afterScan1.size)
        assertTrue(afterScan1.all { it.isSeenInLatestScan })

        // Second scan misses AA:01, updates AA:02, and discovers AA:03
        val scan2 = listOf(
            makeAp("aa:02", WifiBand.BAND_2_4_GHZ, 6, 6, ChannelWidth.WIDTH_20_MHZ, -58),
            makeAp("AA:03", WifiBand.BAND_2_4_GHZ, 11, 11, ChannelWidth.WIDTH_20_MHZ, -70)
        )
        val afterScan2 = ApScanMerger.merge(existing = afterScan1, incoming = scan2)
        assertEquals(3, afterScan2.size)

        val ap1 = afterScan2.first { it.bssid.equals("AA:01", ignoreCase = true) }
        val ap2 = afterScan2.first { it.bssid.equals("AA:02", ignoreCase = true) }
        val ap3 = afterScan2.first { it.bssid.equals("AA:03", ignoreCase = true) }

        assertFalse("Missed AP should be retained with isSeenInLatestScan=false", ap1.isSeenInLatestScan)
        assertEquals(-50, ap1.rssiDbm)
        assertTrue("Updated AP should be marked fresh", ap2.isSeenInLatestScan)
        assertEquals(-58, ap2.rssiDbm)
        assertTrue("Newly discovered AP should be marked fresh", ap3.isSeenInLatestScan)

        // Empty scan result should not wipe accumulated APs
        val afterEmpty = ApScanMerger.merge(existing = afterScan2, incoming = emptyList())
        assertEquals(3, afterEmpty.size)
        assertTrue(afterEmpty.none { it.isSeenInLatestScan })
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
