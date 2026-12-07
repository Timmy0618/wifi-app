package com.wifipulse.analyzer.data.scanner

import com.wifipulse.analyzer.domain.session.ScanSnapshot
import com.wifipulse.analyzer.domain.session.SystemFlags
import com.wifipulse.analyzer.domain.session.WifiScanSource
import com.wifipulse.analyzer.model.ChannelWidth
import com.wifipulse.analyzer.model.CurrentConnectionInfo
import com.wifipulse.analyzer.model.WifiAccessPoint
import com.wifipulse.analyzer.model.WifiBand
import com.wifipulse.analyzer.model.WifiStandard
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure-Kotlin Demo adapter behind [WifiScanSource].
 * Generates realistic 2.4 GHz, 5 GHz, and 6 GHz scan snapshots with gentle RSSI drift
 * and intermittent distant APs for emulators or devices without 6 GHz hardware.
 */
class DemoWifiScanSource(
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    override val manualScanDelayMs: Long = 400L
) : WifiScanSource {

    override val requiresPermissions: Boolean = false
    override val supportsFullScanOnRealtimeTick: Boolean = true

    private var tick = 0

    override fun readSystemFlags(): SystemFlags = SystemFlags(
        isWifiEnabled = true,
        isLocationEnabled = true
    )

    override fun triggerScan(): Boolean {
        tick++
        return true
    }

    override fun observeScanResults(): Flow<Boolean> = emptyFlow()

    override fun readSnapshot(): ScanSnapshot {
        val currentTick = if (tick == 0) 1 else tick
        val now = clockMs()
        val drift = { seed: Int ->
            (sin((currentTick + seed) * 0.65) * 3.0 + Random(currentTick * 31 + seed).nextInt(-2, 3)).toInt()
        }

        val aps = listOfNotNull(
            // 2.4 GHz (crowded Ch 1 & Ch 6, clean Ch 11)
            demoAp("AA:BB:CC:11:01:01", "Home_Fiber_2.4G", WifiBand.BAND_2_4_GHZ, 6, 6, ChannelWidth.WIDTH_20_MHZ, -44 + drift(1), WifiStandard.WIFI_6, "WPA3", now, false),
            demoAp("AA:BB:CC:11:01:02", "Neighbor_ASUS", WifiBand.BAND_2_4_GHZ, 1, 1, ChannelWidth.WIDTH_20_MHZ, -56 + drift(2), WifiStandard.WIFI_6, "WPA2", now, false),
            demoAp("AA:BB:CC:11:01:03", "TP-Link_4F", WifiBand.BAND_2_4_GHZ, 1, 3, ChannelWidth.WIDTH_40_MHZ, -63 + drift(3), WifiStandard.WIFI_4, "WPA2", now, false),
            demoAp("AA:BB:CC:11:01:04", "Cafe_Guest", WifiBand.BAND_2_4_GHZ, 6, 6, ChannelWidth.WIDTH_20_MHZ, -68 + drift(4), WifiStandard.WIFI_4, "Open", now, false),
            demoAp("AA:BB:CC:11:01:05", "SmartHome_IoT", WifiBand.BAND_2_4_GHZ, 5, 5, ChannelWidth.WIDTH_20_MHZ, -74 + drift(5), WifiStandard.WIFI_4, "WPA2", now, false),
            if (currentTick == 1 || currentTick % 3 != 0) {
                demoAp("AA:BB:CC:11:01:06", "Chunghwa_2G", WifiBand.BAND_2_4_GHZ, 11, 11, ChannelWidth.WIDTH_20_MHZ, -84 + drift(6), WifiStandard.WIFI_4, "WPA2", now, false)
            } else {
                null
            },

            // 5 GHz (mixed 40/80/160 MHz widths)
            demoAp("AA:BB:CC:55:02:01", "Home_Fiber_5G", WifiBand.BAND_5_GHZ, 149, 155, ChannelWidth.WIDTH_80_MHZ, -41 + drift(7), WifiStandard.WIFI_6, "WPA3", now, true),
            demoAp("AA:BB:CC:55:02:02", "Neighbor_ASUS_5G", WifiBand.BAND_5_GHZ, 36, 42, ChannelWidth.WIDTH_80_MHZ, -59 + drift(8), WifiStandard.WIFI_6, "WPA3", now, false),
            demoAp("AA:BB:CC:55:02:03", "Mesh_Node_5G", WifiBand.BAND_5_GHZ, 44, 42, ChannelWidth.WIDTH_80_MHZ, -66 + drift(9), WifiStandard.WIFI_5, "WPA2", now, false),
            demoAp("AA:BB:CC:55:02:04", "Studio_Pro_5G", WifiBand.BAND_5_GHZ, 52, 58, ChannelWidth.WIDTH_80_MHZ, -71 + drift(10), WifiStandard.WIFI_6, "WPA3", now, false),
            if (currentTick == 1 || currentTick % 4 != 0) {
                demoAp("AA:BB:CC:55:02:05", "Office_5G_160", WifiBand.BAND_5_GHZ, 100, 114, ChannelWidth.WIDTH_160_MHZ, -77 + drift(11), WifiStandard.WIFI_6, "WPA3", now, false)
            } else {
                null
            },

            // 6 GHz (Wi-Fi 6E / Wi-Fi 7)
            demoAp("AA:BB:CC:66:03:01", "Home_WiFi7_6G", WifiBand.BAND_6_GHZ, 37, 47, ChannelWidth.WIDTH_160_MHZ, -48 + drift(12), WifiStandard.WIFI_7, "WPA3", now, false),
            demoAp("AA:BB:CC:66:03:02", "Lab_6E_Fast", WifiBand.BAND_6_GHZ, 69, 79, ChannelWidth.WIDTH_160_MHZ, -72 + drift(13), WifiStandard.WIFI_6E, "WPA3", now, false)
        )

        val connected = aps.first { it.isConnected }
        val connInfo = CurrentConnectionInfo(
            ssid = connected.ssid,
            bssid = connected.bssid,
            ipAddress = "192.168.1.108",
            rssiDbm = connected.rssiDbm,
            linkSpeedMbps = 1201,
            txLinkSpeedMbps = 1201,
            rxLinkSpeedMbps = 1081,
            frequencyMhz = connected.primaryFrequencyMhz,
            band = connected.band,
            channel = connected.primaryChannel,
            channelWidth = connected.channelWidth,
            standard = connected.standard
        )

        return ScanSnapshot(
            accessPoints = aps,
            currentConnection = connInfo,
            isWifiEnabled = true,
            isLocationEnabled = true
        )
    }

    override fun readCurrentConnection(): CurrentConnectionInfo? = readSnapshot().currentConnection

    private fun demoAp(
        bssid: String,
        ssid: String,
        band: WifiBand,
        primaryChannel: Int,
        centerChannel: Int,
        width: ChannelWidth,
        rssi: Int,
        standard: WifiStandard,
        security: String,
        timestampMs: Long,
        isConnected: Boolean
    ): WifiAccessPoint = WifiAccessPoint(
        bssid = bssid,
        ssid = ssid,
        band = band,
        primaryFrequencyMhz = band.channelToFrequencyMhz(primaryChannel),
        centerFrequencyMhz = band.channelToFrequencyMhz(centerChannel),
        primaryChannel = primaryChannel,
        centerChannel = centerChannel,
        channelWidth = width,
        rssiDbm = rssi.coerceIn(-98, -25),
        standard = standard,
        security = security,
        timestampMs = timestampMs,
        isConnected = isConnected
    )
}
