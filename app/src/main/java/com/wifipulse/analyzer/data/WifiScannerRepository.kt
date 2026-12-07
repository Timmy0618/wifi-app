package com.wifipulse.analyzer.data

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.ScanResult
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import com.wifipulse.analyzer.model.ChannelWidth
import com.wifipulse.analyzer.model.CurrentConnectionInfo
import com.wifipulse.analyzer.model.WifiAccessPoint
import com.wifipulse.analyzer.model.WifiBand
import com.wifipulse.analyzer.model.WifiStandard
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.net.Inet4Address
import kotlin.math.sin
import kotlin.random.Random

class WifiScannerRepository(private val context: Context) {

    private val wifiManager: WifiManager =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    private val connectivityManager: ConnectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val locationManager: LocationManager =
        context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    fun isWifiEnabled(): Boolean = wifiManager.isWifiEnabled

    fun isLocationEnabled(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            locationManager.isLocationEnabled
        } else {
            @Suppress("DEPRECATION")
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
    }

    /**
     * Triggers an active Wi-Fi scan. Returns false when throttled by Android (4 scans / 2 min limit).
     */
    @Suppress("DEPRECATION")
    fun triggerScan(): Boolean {
        return try {
            wifiManager.startScan()
        } catch (_: SecurityException) {
            false
        }
    }

    /**
     * Observes system SCAN_RESULTS_AVAILABLE_ACTION broadcasts.
     */
    fun observeScanBroadcasts(): Flow<Boolean> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val updated = intent?.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, false) ?: false
                trySend(updated)
            }
        }
        val filter = IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(receiver, filter)
        }
        awaitClose {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: IllegalArgumentException) {
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun getCachedScanResults(): List<WifiAccessPoint> {
        val now = System.currentTimeMillis()
        val connectedBssid = getCurrentConnectionInfo()?.bssid
        val results = try {
            wifiManager.scanResults ?: emptyList()
        } catch (_: SecurityException) {
            emptyList()
        }

        return results.mapNotNull { sr ->
            val bssid = sr.BSSID ?: return@mapNotNull null
            val primaryFreq = sr.frequency
            val band = WifiBand.fromFrequencyMhz(primaryFreq)
            val width = mapChannelWidth(sr.channelWidth)
            val centerFreq = if (sr.centerFreq0 > 0) sr.centerFreq0 else primaryFreq
            val primaryChannel = WifiBand.frequencyToChannel(primaryFreq)
            val centerChannel = WifiBand.frequencyToChannel(centerFreq).takeIf { it > 0 } ?: primaryChannel

            val ssid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                sr.wifiSsid?.toString()?.trim('"') ?: ""
            } else {
                @Suppress("DEPRECATION")
                sr.SSID ?: ""
            }

            WifiAccessPoint(
                bssid = bssid,
                ssid = ssid,
                band = band,
                primaryFrequencyMhz = primaryFreq,
                centerFrequencyMhz = centerFreq,
                primaryChannel = primaryChannel,
                centerChannel = centerChannel,
                channelWidth = width,
                rssiDbm = sr.level,
                standard = mapWifiStandard(sr, band),
                security = parseSecurity(sr.capabilities ?: ""),
                timestampMs = now,
                isConnected = connectedBssid != null && bssid.equals(connectedBssid, ignoreCase = true)
            )
        }.sortedByDescending { it.rssiDbm }
    }

    @SuppressLint("MissingPermission")
    fun getCurrentConnectionInfo(): CurrentConnectionInfo? {
        val activeNetwork = connectivityManager.activeNetwork ?: return null
        val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return null
        if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return null

        val wifiInfo: WifiInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            capabilities.transportInfo as? WifiInfo
        } else {
            @Suppress("DEPRECATION")
            wifiManager.connectionInfo
        }

        val info = wifiInfo ?: return null
        val bssid = info.bssid ?: return null
        if (bssid == "02:00:00:00:00:00" && info.rssi <= -127) return null

        val rawSsid = info.ssid?.trim('"') ?: ""
        val ssid = if (rawSsid == "<unknown ssid>") "已連線 Wi-Fi" else rawSsid.ifBlank { "<隱藏網路>" }
        val freq = info.frequency
        val band = WifiBand.fromFrequencyMhz(freq)
        val channel = WifiBand.frequencyToChannel(freq)

        val linkProps = connectivityManager.getLinkProperties(activeNetwork)
        val ipAddress = linkProps?.linkAddresses
            ?.map { it.address }
            ?.filterIsInstance<Inet4Address>()
            ?.firstOrNull()
            ?.hostAddress ?: "未知"

        val txSpeed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.txLinkSpeedMbps else null
        val rxSpeed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.rxLinkSpeedMbps else null
        val standard = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            mapWifiInfoStandard(info.wifiStandard, band)
        } else {
            WifiStandard.UNKNOWN
        }

        // Match channel width from latest scan results if available
        val matchedWidth = try {
            wifiManager.scanResults
                ?.firstOrNull { it.BSSID.equals(bssid, ignoreCase = true) }
                ?.let { mapChannelWidth(it.channelWidth) }
        } catch (_: SecurityException) {
            null
        } ?: ChannelWidth.WIDTH_20_MHZ

        return CurrentConnectionInfo(
            ssid = ssid,
            bssid = bssid,
            ipAddress = ipAddress,
            rssiDbm = info.rssi,
            linkSpeedMbps = info.linkSpeed,
            txLinkSpeedMbps = txSpeed?.takeIf { it > 0 },
            rxLinkSpeedMbps = rxSpeed?.takeIf { it > 0 },
            frequencyMhz = freq,
            band = band,
            channel = channel,
            channelWidth = matchedWidth,
            standard = standard
        )
    }

    private fun mapChannelWidth(width: Int): ChannelWidth = when (width) {
        ScanResult.CHANNEL_WIDTH_20MHZ -> ChannelWidth.WIDTH_20_MHZ
        ScanResult.CHANNEL_WIDTH_40MHZ -> ChannelWidth.WIDTH_40_MHZ
        ScanResult.CHANNEL_WIDTH_80MHZ -> ChannelWidth.WIDTH_80_MHZ
        ScanResult.CHANNEL_WIDTH_160MHZ -> ChannelWidth.WIDTH_160_MHZ
        ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> ChannelWidth.WIDTH_80_PLUS_80_MHZ
        else -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                width == ScanResult.CHANNEL_WIDTH_320MHZ
            ) {
                ChannelWidth.WIDTH_320_MHZ
            } else {
                ChannelWidth.WIDTH_20_MHZ
            }
        }
    }

    private fun mapWifiStandard(sr: ScanResult, band: WifiBand): WifiStandard {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            mapWifiInfoStandard(sr.wifiStandard, band)
        } else {
            WifiStandard.UNKNOWN
        }
    }

    private fun mapWifiInfoStandard(standard: Int, band: WifiBand): WifiStandard {
        return when (standard) {
            ScanResult.WIFI_STANDARD_LEGACY -> WifiStandard.LEGACY
            ScanResult.WIFI_STANDARD_11N -> WifiStandard.WIFI_4
            ScanResult.WIFI_STANDARD_11AC -> WifiStandard.WIFI_5
            ScanResult.WIFI_STANDARD_11AX -> {
                if (band == WifiBand.BAND_6_GHZ) WifiStandard.WIFI_6E else WifiStandard.WIFI_6
            }
            else -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    standard == ScanResult.WIFI_STANDARD_11BE
                ) {
                    WifiStandard.WIFI_7
                } else {
                    WifiStandard.UNKNOWN
                }
            }
        }
    }

    private fun parseSecurity(capabilities: String): String {
        return when {
            capabilities.contains("SAE", ignoreCase = true) ||
                capabilities.contains("WPA3", ignoreCase = true) -> "WPA3"
            capabilities.contains("WPA2", ignoreCase = true) -> "WPA2"
            capabilities.contains("WPA", ignoreCase = true) -> "WPA"
            capabilities.contains("WEP", ignoreCase = true) -> "WEP"
            else -> "Open"
        }
    }

    /**
     * Generates realistic simulated 2.4 GHz, 5 GHz, and 6 GHz scan results with gentle RSSI drift
     * for emulator testing or previewing all bands when hardware lacks 6 GHz support.
     */
    fun generateDemoScan(tick: Int): Pair<List<WifiAccessPoint>, CurrentConnectionInfo> {
        val now = System.currentTimeMillis()
        val drift = { seed: Int ->
            (sin((tick + seed) * 0.65) * 3.0 + Random(tick * 31 + seed).nextInt(-2, 3)).toInt()
        }

        val aps = listOfNotNull(
            // 2.4 GHz (crowded Ch 1 & Ch 6, clean Ch 11)
            demoAp("AA:BB:CC:11:01:01", "Home_Fiber_2.4G", WifiBand.BAND_2_4_GHZ, 6, 6, ChannelWidth.WIDTH_20_MHZ, -44 + drift(1), WifiStandard.WIFI_6, "WPA3", now, false),
            demoAp("AA:BB:CC:11:01:02", "Neighbor_ASUS", WifiBand.BAND_2_4_GHZ, 1, 1, ChannelWidth.WIDTH_20_MHZ, -56 + drift(2), WifiStandard.WIFI_6, "WPA2", now, false),
            demoAp("AA:BB:CC:11:01:03", "TP-Link_4F", WifiBand.BAND_2_4_GHZ, 1, 3, ChannelWidth.WIDTH_40_MHZ, -63 + drift(3), WifiStandard.WIFI_4, "WPA2", now, false),
            demoAp("AA:BB:CC:11:01:04", "Cafe_Guest", WifiBand.BAND_2_4_GHZ, 6, 6, ChannelWidth.WIDTH_20_MHZ, -68 + drift(4), WifiStandard.WIFI_4, "Open", now, false),
            demoAp("AA:BB:CC:11:01:05", "SmartHome_IoT", WifiBand.BAND_2_4_GHZ, 5, 5, ChannelWidth.WIDTH_20_MHZ, -74 + drift(5), WifiStandard.WIFI_4, "WPA2", now, false),
            // Simulate intermittent distant AP missed on some scan passes
            if (tick == 1 || tick % 3 != 0) {
                demoAp("AA:BB:CC:11:01:06", "Chunghwa_2G", WifiBand.BAND_2_4_GHZ, 11, 11, ChannelWidth.WIDTH_20_MHZ, -84 + drift(6), WifiStandard.WIFI_4, "WPA2", now, false)
            } else {
                null
            },

            // 5 GHz (mixed 40/80/160 MHz widths)
            demoAp("AA:BB:CC:55:02:01", "Home_Fiber_5G", WifiBand.BAND_5_GHZ, 149, 155, ChannelWidth.WIDTH_80_MHZ, -41 + drift(7), WifiStandard.WIFI_6, "WPA3", now, true),
            demoAp("AA:BB:CC:55:02:02", "Neighbor_ASUS_5G", WifiBand.BAND_5_GHZ, 36, 42, ChannelWidth.WIDTH_80_MHZ, -59 + drift(8), WifiStandard.WIFI_6, "WPA3", now, false),
            demoAp("AA:BB:CC:55:02:03", "Mesh_Node_5G", WifiBand.BAND_5_GHZ, 44, 42, ChannelWidth.WIDTH_80_MHZ, -66 + drift(9), WifiStandard.WIFI_5, "WPA2", now, false),
            demoAp("AA:BB:CC:55:02:04", "Studio_Pro_5G", WifiBand.BAND_5_GHZ, 52, 58, ChannelWidth.WIDTH_80_MHZ, -71 + drift(10), WifiStandard.WIFI_6, "WPA3", now, false),
            if (tick == 1 || tick % 4 != 0) {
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

        return aps to connInfo
    }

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
    ): WifiAccessPoint {
        return WifiAccessPoint(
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
}
