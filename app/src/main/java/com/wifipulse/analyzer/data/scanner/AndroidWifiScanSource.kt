package com.wifipulse.analyzer.data.scanner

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
import com.wifipulse.analyzer.domain.session.ScanSnapshot
import com.wifipulse.analyzer.domain.session.SystemFlags
import com.wifipulse.analyzer.domain.session.WifiScanSource
import com.wifipulse.analyzer.model.ChannelWidth
import com.wifipulse.analyzer.model.CurrentConnectionInfo
import com.wifipulse.analyzer.model.WifiAccessPoint
import com.wifipulse.analyzer.model.WifiBand
import com.wifipulse.analyzer.model.WifiStandard
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.net.Inet4Address

/**
 * Android hardware adapter behind [WifiScanSource].
 * Performs single-pass IPC when reading snapshots and emits strictly semantic models
 * with no localized placeholder strings.
 */
class AndroidWifiScanSource(private val context: Context) : WifiScanSource {

    override val requiresPermissions: Boolean = true
    override val supportsFullScanOnRealtimeTick: Boolean = false

    private val wifiManager: WifiManager =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    private val connectivityManager: ConnectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val locationManager: LocationManager =
        context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    override fun readSystemFlags(): SystemFlags = SystemFlags(
        isWifiEnabled = wifiManager.isWifiEnabled,
        isLocationEnabled = isLocationEnabled()
    )

    @Suppress("DEPRECATION")
    override fun triggerScan(): Boolean {
        return try {
            wifiManager.startScan()
        } catch (_: SecurityException) {
            false
        }
    }

    override fun observeScanResults(): Flow<Boolean> = callbackFlow {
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
    override fun readSnapshot(): ScanSnapshot {
        val now = System.currentTimeMillis()
        val rawResults = readRawScanResults()
        val connection = buildCurrentConnectionInfo(rawResults)
        val connectedBssid = connection?.bssid

        val accessPoints = rawResults.mapNotNull { sr ->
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

        val flags = readSystemFlags()
        return ScanSnapshot(
            accessPoints = accessPoints,
            currentConnection = connection,
            isWifiEnabled = flags.isWifiEnabled,
            isLocationEnabled = flags.isLocationEnabled
        )
    }

    @SuppressLint("MissingPermission")
    override fun readCurrentConnection(): CurrentConnectionInfo? =
        buildCurrentConnectionInfo(rawResults = null)

    @SuppressLint("MissingPermission")
    private fun readRawScanResults(): List<ScanResult> = try {
        wifiManager.scanResults ?: emptyList()
    } catch (_: SecurityException) {
        emptyList()
    }

    @SuppressLint("MissingPermission")
    private fun buildCurrentConnectionInfo(rawResults: List<ScanResult>?): CurrentConnectionInfo? {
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
        val semanticSsid: String? = if (rawSsid == "<unknown ssid>") null else rawSsid

        val freq = info.frequency
        val band = WifiBand.fromFrequencyMhz(freq)
        val channel = WifiBand.frequencyToChannel(freq)

        val linkProps = connectivityManager.getLinkProperties(activeNetwork)
        val ipAddress = linkProps?.linkAddresses
            ?.map { it.address }
            ?.filterIsInstance<Inet4Address>()
            ?.firstOrNull()
            ?.hostAddress

        val txSpeed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.txLinkSpeedMbps else null
        val rxSpeed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.rxLinkSpeedMbps else null
        val standard = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            mapWifiInfoStandard(info.wifiStandard, band)
        } else {
            WifiStandard.UNKNOWN
        }

        val scanList = rawResults ?: readRawScanResults()
        val matchedWidth = scanList
            .firstOrNull { it.BSSID.equals(bssid, ignoreCase = true) }
            ?.let { mapChannelWidth(it.channelWidth) }
            ?: ChannelWidth.WIDTH_20_MHZ

        return CurrentConnectionInfo(
            ssid = semanticSsid,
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

    private fun isLocationEnabled(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            locationManager.isLocationEnabled
        } else {
            @Suppress("DEPRECATION")
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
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
}
