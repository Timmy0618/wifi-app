package com.wifipulse.analyzer.domain

import com.wifipulse.analyzer.model.WifiAccessPoint
import java.util.Locale

/**
 * Pure Kotlin merger that accumulates Wi-Fi access points across partial Android scans
 * at the current location until the user explicitly clears the session.
 *
 * - APs present in [incoming] are updated with fresh RSSI/channel data and marked [WifiAccessPoint.isSeenInLatestScan] = true.
 * - Previously seen APs missing from [incoming] are retained with [WifiAccessPoint.isSeenInLatestScan] = false
 *   so channel graphs and scores do not flicker when Android returns partial scan batches.
 */
object ApScanMerger {

    fun merge(
        existing: List<WifiAccessPoint>,
        incoming: List<WifiAccessPoint>,
        connectedBssid: String? = null
    ): List<WifiAccessPoint> {
        val merged = LinkedHashMap<String, WifiAccessPoint>(existing.size + incoming.size)

        for (ap in existing) {
            val key = normalizeBssid(ap.bssid)
            val isConnected = connectedBssid != null && ap.bssid.equals(connectedBssid, ignoreCase = true)
            merged[key] = ap.copy(
                isConnected = isConnected,
                isSeenInLatestScan = false
            )
        }

        for (ap in incoming) {
            val key = normalizeBssid(ap.bssid)
            val isConnected = connectedBssid != null && ap.bssid.equals(connectedBssid, ignoreCase = true)
            merged[key] = ap.copy(
                isConnected = isConnected,
                isSeenInLatestScan = true
            )
        }

        return merged.values.sortedByDescending { it.rssiDbm }
    }

    private fun normalizeBssid(bssid: String): String = bssid.lowercase(Locale.US)
}
