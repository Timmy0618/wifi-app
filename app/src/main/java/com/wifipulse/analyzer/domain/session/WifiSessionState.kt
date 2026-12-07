package com.wifipulse.analyzer.domain.session

import com.wifipulse.analyzer.model.ApSortOption
import com.wifipulse.analyzer.model.AppLanguage
import com.wifipulse.analyzer.model.ChannelRating
import com.wifipulse.analyzer.model.CurrentConnectionInfo
import com.wifipulse.analyzer.model.SignalSample
import com.wifipulse.analyzer.model.SignalStabilityMetrics
import com.wifipulse.analyzer.model.WifiAccessPoint
import com.wifipulse.analyzer.model.WifiBand
import java.util.Locale

enum class StatusBanner {
    NONE,
    WIFI_DISABLED,
    LOCATION_DISABLED,
    THROTTLED
}

/**
 * Immutable session state with pre-computed screen projections so Composables read flat values
 * without duplicating filtering, sorting, stability math, or banner priority logic.
 */
data class WifiSessionState(
    val selectedBand: WifiBand = WifiBand.BAND_2_4_GHZ,
    val allAccessPoints: List<WifiAccessPoint> = emptyList(),
    val currentConnection: CurrentConnectionInfo? = null,
    val channelRatingsByBand: Map<WifiBand, List<ChannelRating>> = emptyMap(),
    val signalHistory: Map<String, List<SignalSample>> = emptyMap(),
    val connectedSignalHistory: List<SignalSample> = emptyList(),
    val trackedBssids: Set<String> = emptySet(),
    val excludeConnectedApInScore: Boolean = true,
    val isScanning: Boolean = false,
    val hasCompletedInitialScan: Boolean = false,
    val isAutoScanEnabled: Boolean = true,
    val isDemoMode: Boolean = false,
    val isThrottled: Boolean = false,
    val isWifiEnabled: Boolean = true,
    val isLocationEnabled: Boolean = true,
    val hasPermissions: Boolean = false,
    val lastUpdatedMs: Long = 0L,
    val searchQuery: String = "",
    val sortOption: ApSortOption = ApSortOption.SIGNAL_DESC,
    val selectedGraphBssid: String? = null,
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
    // Pre-computed projections
    val statusBanner: StatusBanner = StatusBanner.NONE,
    val isAwaitingScan: Boolean = true,
    val bandCounts: Map<WifiBand, Int> = emptyMap(),
    val bandAccessPoints: List<WifiAccessPoint> = emptyList(),
    val retainedBandApCount: Int = 0,
    val legendAccessPoints: List<WifiAccessPoint> = emptyList(),
    val filteredSortedBandAps: List<WifiAccessPoint> = emptyList(),
    val sortedBandRatings: List<ChannelRating> = emptyList(),
    val bestChannelForSelectedBand: ChannelRating? = null,
    val trackedBandAccessPoints: List<WifiAccessPoint> = emptyList(),
    val connectedStability: SignalStabilityMetrics? = null
) {
    fun countForBand(band: WifiBand): Int = bandCounts[band] ?: 0

    internal fun withDerivedProjections(): WifiSessionState {
        val banner = when {
            isDemoMode -> StatusBanner.NONE
            !isWifiEnabled -> StatusBanner.WIFI_DISABLED
            !isLocationEnabled -> StatusBanner.LOCATION_DISABLED
            isThrottled -> StatusBanner.THROTTLED
            else -> StatusBanner.NONE
        }
        val awaiting = isScanning || (!hasCompletedInitialScan && isAutoScanEnabled)
        val counts = WifiBand.entries.associateWith { band ->
            allAccessPoints.count { it.band == band }
        }
        val bandAps = allAccessPoints.filter { it.band == selectedBand }
        val retainedCount = bandAps.count { !it.isSeenInLatestScan }
        val legendAps = bandAps.sortedWith(
            compareBy<WifiAccessPoint> { it.primaryChannel }.thenBy { it.normalizedBssid }
        )

        val trimmedQuery = searchQuery.trim()
        val filtered = if (trimmedQuery.isEmpty()) {
            bandAps
        } else {
            bandAps.filter { ap ->
                ap.ssid.contains(trimmedQuery, ignoreCase = true) ||
                    ap.bssid.contains(trimmedQuery, ignoreCase = true) ||
                    ap.primaryChannel.toString() == trimmedQuery
            }
        }
        val filteredSorted = when (sortOption) {
            ApSortOption.SIGNAL_DESC -> filtered.sortedByDescending { it.rssiDbm }
            ApSortOption.CHANNEL_ASC -> filtered.sortedWith(
                compareBy<WifiAccessPoint> { it.primaryChannel }.thenByDescending { it.rssiDbm }
            )
            ApSortOption.SSID_ASC -> filtered.sortedWith(
                compareBy<WifiAccessPoint> { it.ssid.isBlank() }
                    .thenBy { it.ssid.lowercase(Locale.ROOT) }
                    .thenBy { it.normalizedBssid }
            )
        }

        val bandRatings = channelRatingsByBand[selectedBand].orEmpty()
        val sortedRatings = bandRatings.sortedWith(
            compareByDescending<ChannelRating> { it.isRecommended }
                .thenByDescending { it.score }
                .thenBy { it.channel }
        )
        val bestChannel = sortedRatings.firstOrNull { it.isRecommended }
        val trackedBandAps = bandAps.filter { it.normalizedBssid in trackedBssids }
        val stability = SignalStabilityMetrics.fromSamples(connectedSignalHistory)

        return copy(
            statusBanner = banner,
            isAwaitingScan = awaiting,
            bandCounts = counts,
            bandAccessPoints = bandAps,
            retainedBandApCount = retainedCount,
            legendAccessPoints = legendAps,
            filteredSortedBandAps = filteredSorted,
            sortedBandRatings = sortedRatings,
            bestChannelForSelectedBand = bestChannel,
            trackedBandAccessPoints = trackedBandAps,
            connectedStability = stability
        )
    }
}
