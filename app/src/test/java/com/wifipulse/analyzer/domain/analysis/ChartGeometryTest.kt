package com.wifipulse.analyzer.domain.analysis

import com.wifipulse.analyzer.model.ChannelWidth
import com.wifipulse.analyzer.model.SignalSample
import com.wifipulse.analyzer.model.WifiAccessPoint
import com.wifipulse.analyzer.model.WifiBand
import com.wifipulse.analyzer.model.WifiStandard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartGeometryTest {

    @Test
    fun `2_4GHz 20MHz curve uses 22MHz spectral mask and sorts weakest behind strongest`() {
        val weak = makeAp("AA:01", WifiBand.BAND_2_4_GHZ, 6, 6, ChannelWidth.WIDTH_20_MHZ, -80)
        val strong = makeAp("AA:02", WifiBand.BAND_2_4_GHZ, 6, 6, ChannelWidth.WIDTH_20_MHZ, -40)
        val best = ChannelAnalyzer.getBestChannel(WifiBand.BAND_2_4_GHZ, listOf(weak, strong))

        val projection = ChartGeometry.buildChannelGraph(
            band = WifiBand.BAND_2_4_GHZ,
            accessPoints = listOf(strong, weak),
            recommendedChannel = best
        )

        assertEquals(2, projection.curves.size)
        assertEquals("AA:01", projection.curves[0].ap.bssid)
        assertEquals("AA:02", projection.curves[1].ap.bssid)

        // Ch 6 = 2437 MHz, ±11 MHz => [2426, 2448] inside [2400, 2484]
        val expectedStart = (2426f - 2400f) / (2484f - 2400f)
        val expectedEnd = (2448f - 2400f) / (2484f - 2400f)
        assertEquals(expectedStart, projection.curves[0].startXFraction, 0.001f)
        assertEquals(expectedEnd, projection.curves[0].endXFraction, 0.001f)
        assertEquals(ChartGeometry.BELL_STEPS + 1, projection.curves[0].points.size)
        assertNotNull(projection.recommendedSpan)
    }

    @Test
    fun `6GHz recommended highlight span uses 35MHz half-span`() {
        val best = ChannelAnalyzer.getBestChannel(WifiBand.BAND_6_GHZ, emptyList())!!
        val projection = ChartGeometry.buildChannelGraph(
            band = WifiBand.BAND_6_GHZ,
            accessPoints = emptyList(),
            recommendedChannel = best
        )

        val span = projection.recommendedSpan!!
        val expectedWidth = (70f) / (WifiBand.BAND_6_GHZ.chartMaxFreqMhz - WifiBand.BAND_6_GHZ.chartMinFreqMhz)
        assertEquals(expectedWidth, span.endXFraction - span.startXFraction, 0.002f)
    }

    @Test
    fun `signal trend clamps to 60 second window and resolves normalized BSSID keys`() {
        val ap = makeAp("AA:BB:CC:00:00:01", WifiBand.BAND_5_GHZ, 149, 155, ChannelWidth.WIDTH_80_MHZ, -50)
        val now = 100_000L
        val history = mapOf(
            "aa:bb:cc:00:00:01" to listOf(
                SignalSample(now - 90_000L, -90), // outside 60s window
                SignalSample(now - 30_000L, -60),
                SignalSample(now, -40)
            )
        )

        val projection = ChartGeometry.buildSignalTrend(
            trackedAccessPoints = listOf(ap),
            signalHistory = history,
            referenceTimestampMs = now
        )

        assertEquals(1, projection.series.size)
        val pts = projection.series.first().points
        assertEquals(2, pts.size)
        assertEquals(0.5f, pts[0].x, 0.001f)
        assertEquals(0.5f, pts[0].y, 0.001f) // -60 dBm is midpoint of [-100, -20]
        assertEquals(1.0f, pts[1].x, 0.001f)
        assertTrue(pts[1].y < pts[0].y) // stronger signal is higher (smaller Y)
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
