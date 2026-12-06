package com.wifipulse.analyzer.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wifipulse.analyzer.data.WifiScannerRepository
import com.wifipulse.analyzer.domain.ChannelAnalyzer
import com.wifipulse.analyzer.model.ApSortOption
import com.wifipulse.analyzer.model.ChannelRating
import com.wifipulse.analyzer.model.CurrentConnectionInfo
import com.wifipulse.analyzer.model.SignalSample
import com.wifipulse.analyzer.model.SignalStabilityMetrics
import com.wifipulse.analyzer.model.WifiAccessPoint
import com.wifipulse.analyzer.model.WifiBand
import com.wifipulse.analyzer.ui.i18n.AppLanguage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class WifiAnalyzerUiState(
    val selectedBand: WifiBand = WifiBand.BAND_2_4_GHZ,
    val allAccessPoints: List<WifiAccessPoint> = emptyList(),
    val currentConnection: CurrentConnectionInfo? = null,
    val channelRatingsByBand: Map<WifiBand, List<ChannelRating>> = emptyMap(),
    val signalHistory: Map<String, List<SignalSample>> = emptyMap(),
    val connectedSignalHistory: List<SignalSample> = emptyList(),
    val trackedBssids: Set<String> = emptySet(),
    val excludeConnectedApInScore: Boolean = true,
    val isScanning: Boolean = false,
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
    val appLanguage: AppLanguage = AppLanguage.SYSTEM
) {
    val bandAccessPoints: List<WifiAccessPoint>
        get() = allAccessPoints.filter { it.band == selectedBand }

    val filteredSortedBandAps: List<WifiAccessPoint>
        get() {
            val base = bandAccessPoints.filter { ap ->
                searchQuery.isBlank() ||
                    ap.displaySsid.contains(searchQuery, ignoreCase = true) ||
                    ap.bssid.contains(searchQuery, ignoreCase = true) ||
                    ap.primaryChannel.toString() == searchQuery.trim()
            }
            return when (sortOption) {
                ApSortOption.SIGNAL_DESC -> base.sortedByDescending { it.rssiDbm }
                ApSortOption.CHANNEL_ASC -> base.sortedWith(compareBy<WifiAccessPoint> { it.primaryChannel }.thenByDescending { it.rssiDbm })
                ApSortOption.SSID_ASC -> base.sortedBy { it.displaySsid.lowercase() }
            }
        }

    val currentBandRatings: List<ChannelRating>
        get() = channelRatingsByBand[selectedBand] ?: emptyList()

    val bestChannelForSelectedBand: ChannelRating?
        get() = currentBandRatings.firstOrNull { it.isRecommended }

    val connectedStability: SignalStabilityMetrics?
        get() = SignalStabilityMetrics.fromSamples(connectedSignalHistory)

    fun countForBand(band: WifiBand): Int = allAccessPoints.count { it.band == band }
}

class WifiAnalyzerViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = WifiScannerRepository(application)

    private val _uiState = MutableStateFlow(
        WifiAnalyzerUiState(appLanguage = AppLanguage.load(application))
    )
    val uiState: StateFlow<WifiAnalyzerUiState> = _uiState.asStateFlow()

    private var pollingJob: Job? = null
    private var liveRssiJob: Job? = null
    private var broadcastJob: Job? = null
    private var demoTick = 0
    private var isForeground = false

    init {
        refreshSystemFlags()
        observeScanBroadcasts()
    }

    fun onPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasPermissions = granted) }
        refreshSystemFlags()
        if (granted) {
            refreshNow()
            startPollingIfNeeded()
        }
    }

    /** Scanning only runs while the UI is visible; Android throttles background scans anyway. */
    fun onForegroundChanged(foreground: Boolean) {
        isForeground = foreground
        if (foreground) {
            startPollingIfNeeded()
        } else {
            pollingJob?.cancel()
            liveRssiJob?.cancel()
        }
    }

    fun setLanguage(language: AppLanguage) {
        AppLanguage.save(getApplication(), language)
        _uiState.update { it.copy(appLanguage = language) }
    }

    fun selectBand(band: WifiBand) {
        _uiState.update { state ->
            val bandAps = state.allAccessPoints.filter { it.band == band }
            val defaultTracked = bandAps.take(4).map { it.bssid }.toSet()
            state.copy(
                selectedBand = band,
                selectedGraphBssid = null,
                trackedBssids = if (state.trackedBssids.any { id -> bandAps.any { it.bssid == id } }) {
                    state.trackedBssids
                } else {
                    defaultTracked
                }
            )
        }
    }

    fun toggleDemoMode() {
        val nextDemo = !_uiState.value.isDemoMode
        _uiState.update {
            it.copy(
                isDemoMode = nextDemo,
                isThrottled = false,
                signalHistory = emptyMap(),
                connectedSignalHistory = emptyList(),
                trackedBssids = emptySet(),
                selectedGraphBssid = null
            )
        }
        refreshNow()
        startPollingIfNeeded()
    }

    fun toggleAutoScan() {
        val next = !_uiState.value.isAutoScanEnabled
        _uiState.update { it.copy(isAutoScanEnabled = next) }
        if (next) {
            startPollingIfNeeded()
        } else {
            pollingJob?.cancel()
            liveRssiJob?.cancel()
        }
    }

    fun toggleExcludeConnectedAp() {
        _uiState.update { state ->
            val nextExclude = !state.excludeConnectedApInScore
            state.copy(
                excludeConnectedApInScore = nextExclude,
                channelRatingsByBand = computeAllBandRatings(
                    aps = state.allAccessPoints,
                    excludeBssid = if (nextExclude) state.currentConnection?.bssid else null
                )
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun updateSortOption(option: ApSortOption) {
        _uiState.update { it.copy(sortOption = option) }
    }

    fun selectGraphAp(bssid: String?) {
        _uiState.update {
            it.copy(selectedGraphBssid = if (it.selectedGraphBssid == bssid) null else bssid)
        }
    }

    fun toggleTrackedAp(bssid: String) {
        _uiState.update { state ->
            val updated = if (bssid in state.trackedBssids) {
                state.trackedBssids - bssid
            } else {
                state.trackedBssids + bssid
            }
            state.copy(trackedBssids = updated)
        }
    }

    fun refreshNow() {
        refreshSystemFlags()
        val state = _uiState.value
        if (state.isDemoMode) {
            demoTick++
            val (aps, conn) = repository.generateDemoScan(demoTick)
            applyScanResults(aps, conn, throttled = false)
            return
        }

        if (!state.hasPermissions) return

        _uiState.update { it.copy(isScanning = true) }
        val scanStarted = repository.triggerScan()
        val cached = repository.getCachedScanResults()
        val conn = repository.getCurrentConnectionInfo()
        applyScanResults(cached, conn, throttled = !scanStarted)
    }

    private fun refreshSystemFlags() {
        _uiState.update {
            it.copy(
                isWifiEnabled = repository.isWifiEnabled(),
                isLocationEnabled = repository.isLocationEnabled()
            )
        }
    }

    private fun observeScanBroadcasts() {
        broadcastJob?.cancel()
        broadcastJob = viewModelScope.launch {
            repository.observeScanBroadcasts().collect {
                if (!_uiState.value.isDemoMode && _uiState.value.hasPermissions) {
                    val aps = repository.getCachedScanResults()
                    val conn = repository.getCurrentConnectionInfo()
                    applyScanResults(aps, conn, throttled = false)
                }
            }
        }
    }

    private fun startPollingIfNeeded() {
        pollingJob?.cancel()
        liveRssiJob?.cancel()
        if (!isForeground || !_uiState.value.isAutoScanEnabled) return

        // High-frequency 1 Hz real-time RSSI monitor for the currently connected Wi-Fi (no Android scan throttle)
        liveRssiJob = viewModelScope.launch {
            while (isActive) {
                delay(1_000L)
                val state = _uiState.value
                if (!state.isAutoScanEnabled) continue

                if (state.isDemoMode) {
                    demoTick++
                    val (aps, conn) = repository.generateDemoScan(demoTick)
                    applyScanResults(aps, conn, throttled = false)
                } else if (state.hasPermissions) {
                    sampleConnectedRssiRealtime()
                }
            }
        }

        // Background full-band AP scan loop (real hardware only; demo mode already updates at 1 Hz above)
        pollingJob = viewModelScope.launch {
            while (isActive) {
                delay(8_000L)
                val state = _uiState.value
                if (state.isAutoScanEnabled && !state.isDemoMode && state.hasPermissions) {
                    refreshNow()
                }
            }
        }
    }

    private fun sampleConnectedRssiRealtime() {
        val conn = repository.getCurrentConnectionInfo() ?: return
        val now = System.currentTimeMillis()
        val cutoffMs = now - 60_000L

        _uiState.update { state ->
            val updatedConnectedHistory = (state.connectedSignalHistory.filter { it.timestampMs >= cutoffMs } +
                SignalSample(now, conn.rssiDbm)).takeLast(65)

            val updatedHistory = state.signalHistory.toMutableMap()
            val apHistory = updatedHistory[conn.bssid].orEmpty().filter { it.timestampMs >= cutoffMs }
            updatedHistory[conn.bssid] = (apHistory + SignalSample(now, conn.rssiDbm)).takeLast(65)

            val updatedAps = state.allAccessPoints.map { ap ->
                if (ap.bssid.equals(conn.bssid, ignoreCase = true)) {
                    ap.copy(rssiDbm = conn.rssiDbm, timestampMs = now, isConnected = true)
                } else {
                    ap
                }
            }

            state.copy(
                currentConnection = conn,
                allAccessPoints = updatedAps,
                signalHistory = updatedHistory,
                connectedSignalHistory = updatedConnectedHistory,
                lastUpdatedMs = now
            )
        }
    }

    private fun applyScanResults(
        aps: List<WifiAccessPoint>,
        conn: CurrentConnectionInfo?,
        throttled: Boolean
    ) {
        val now = System.currentTimeMillis()
        _uiState.update { state ->
            val updatedHistory = state.signalHistory.toMutableMap()
            val cutoffMs = now - 90_000L // keep last 90 seconds of samples

            for (ap in aps) {
                val existing = updatedHistory[ap.bssid].orEmpty()
                    .filter { it.timestampMs >= cutoffMs }
                updatedHistory[ap.bssid] = (existing + SignalSample(now, ap.rssiDbm)).takeLast(65)
            }

            val updatedConnectedHistory = if (conn != null) {
                val connCutoff = now - 60_000L
                (state.connectedSignalHistory.filter { it.timestampMs >= connCutoff } +
                    SignalSample(now, conn.rssiDbm)).takeLast(65)
            } else {
                emptyList()
            }

            val bandAps = aps.filter { it.band == state.selectedBand }
            val tracked = if (state.trackedBssids.isEmpty() && bandAps.isNotEmpty()) {
                bandAps.take(4).map { it.bssid }.toSet()
            } else {
                state.trackedBssids
            }

            val excludeBssid = if (state.excludeConnectedApInScore) conn?.bssid else null

            state.copy(
                allAccessPoints = aps,
                currentConnection = conn,
                channelRatingsByBand = computeAllBandRatings(aps, excludeBssid),
                signalHistory = updatedHistory,
                connectedSignalHistory = updatedConnectedHistory,
                trackedBssids = tracked,
                isScanning = false,
                isThrottled = throttled,
                lastUpdatedMs = now
            )
        }
    }

    private fun computeAllBandRatings(
        aps: List<WifiAccessPoint>,
        excludeBssid: String?
    ): Map<WifiBand, List<ChannelRating>> {
        return WifiBand.entries.associateWith { band ->
            ChannelAnalyzer.analyzeBand(
                band = band,
                accessPoints = aps,
                excludeBssid = excludeBssid
            )
        }
    }

    override fun onCleared() {
        pollingJob?.cancel()
        liveRssiJob?.cancel()
        broadcastJob?.cancel()
        super.onCleared()
    }
}
