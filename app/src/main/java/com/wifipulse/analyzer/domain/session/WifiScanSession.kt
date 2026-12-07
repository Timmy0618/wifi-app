package com.wifipulse.analyzer.domain.session

import com.wifipulse.analyzer.domain.analysis.ChannelAnalyzer
import com.wifipulse.analyzer.model.ApSortOption
import com.wifipulse.analyzer.model.AppLanguage
import com.wifipulse.analyzer.model.CurrentConnectionInfo
import com.wifipulse.analyzer.model.SignalMetrics
import com.wifipulse.analyzer.model.SignalSample
import com.wifipulse.analyzer.model.WifiAccessPoint
import com.wifipulse.analyzer.model.WifiBand
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Deep pure-Kotlin Wi-Fi monitoring & scan session engine.
 *
 * Owns AP retention merging, consistent BSSID normalization, 60s/90s signal history windowing,
 * 1 Hz live RSSI tracking, throttle-flicker suppression, scan timeout recovery, polling cadence,
 * and seamless switching between hardware and demo [WifiScanSource] adapters.
 */
class WifiScanSession(
    private val hardwareSource: WifiScanSource,
    private val demoSource: WifiScanSource,
    private val languageStore: LanguagePreferenceStore,
    private val scope: CoroutineScope,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val _state = MutableStateFlow(
        WifiSessionState(appLanguage = languageStore.load()).withDerivedProjections()
    )
    val state: StateFlow<WifiSessionState> = _state.asStateFlow()

    private var pollingJob: Job? = null
    private var liveRssiJob: Job? = null
    private var broadcastJob: Job? = null
    private var scanJob: Job? = null
    private var scanTimeoutJob: Job? = null
    private var isForeground = false

    private val activeSource: WifiScanSource
        get() = if (_state.value.isDemoMode) demoSource else hardwareSource

    init {
        refreshSystemFlags()
        observeActiveSourceBroadcasts()
    }

    fun onPermissionResult(granted: Boolean) {
        val wasGranted = _state.value.hasPermissions
        updateState { it.copy(hasPermissions = granted) }
        refreshSystemFlags()
        if (granted) {
            val recentlyUpdated = clockMs() - _state.value.lastUpdatedMs < PERMISSION_DEBOUNCE_MS
            if (!wasGranted || !recentlyUpdated) {
                performScan(isManual = false)
            }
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
        languageStore.save(language)
        updateState { it.copy(appLanguage = language) }
    }

    fun selectBand(band: WifiBand) {
        updateState { current ->
            val bandAps = current.allAccessPoints.filter { it.band == band }
            val hasTrackedInBand = current.trackedBssids.any { id ->
                bandAps.any { it.normalizedBssid == id }
            }
            val nextTracked = if (hasTrackedInBand) {
                current.trackedBssids
            } else {
                bandAps.take(DEFAULT_TRACKED_COUNT).map { it.normalizedBssid }.toSet()
            }
            current.copy(
                selectedBand = band,
                selectedGraphBssid = null,
                trackedBssids = nextTracked
            )
        }
    }

    fun toggleDemoMode() {
        val nextDemo = !_state.value.isDemoMode
        cancelActiveScanJobs()
        updateState {
            it.copy(
                isDemoMode = nextDemo,
                isScanning = false,
                isThrottled = false,
                allAccessPoints = emptyList(),
                currentConnection = null,
                channelRatingsByBand = emptyMap(),
                signalHistory = emptyMap(),
                connectedSignalHistory = emptyList(),
                trackedBssids = emptySet(),
                selectedGraphBssid = null,
                hasCompletedInitialScan = false,
                lastUpdatedMs = 0L
            )
        }
        observeActiveSourceBroadcasts()
        refreshNow()
        startPollingIfNeeded()
    }

    /** Clears all accumulated APs for the current location and starts a fresh scan. */
    fun clearAccumulatedAps() {
        cancelActiveScanJobs()
        updateState {
            it.copy(
                isScanning = false,
                allAccessPoints = emptyList(),
                channelRatingsByBand = emptyMap(),
                signalHistory = emptyMap(),
                trackedBssids = emptySet(),
                selectedGraphBssid = null,
                hasCompletedInitialScan = false
            )
        }
        performScan(isManual = true)
    }

    fun toggleAutoScan() {
        val next = !_state.value.isAutoScanEnabled
        updateState { it.copy(isAutoScanEnabled = next) }
        if (next) {
            startPollingIfNeeded()
        } else {
            pollingJob?.cancel()
            liveRssiJob?.cancel()
        }
    }

    fun toggleExcludeConnectedAp() {
        updateState { current ->
            val nextExclude = !current.excludeConnectedApInScore
            val excludeBssid = if (nextExclude) current.currentConnection?.normalizedBssid else null
            current.copy(
                excludeConnectedApInScore = nextExclude,
                channelRatingsByBand = ChannelAnalyzer.analyzeAllBands(
                    accessPoints = current.allAccessPoints,
                    excludeBssid = excludeBssid
                )
            )
        }
    }

    fun updateSearchQuery(query: String) {
        updateState { it.copy(searchQuery = query) }
    }

    fun updateSortOption(option: ApSortOption) {
        updateState { it.copy(sortOption = option) }
    }

    fun selectGraphAp(bssid: String?) {
        val normalized = bssid?.let(SignalMetrics::normalizeBssid)
        updateState {
            it.copy(selectedGraphBssid = if (it.selectedGraphBssid == normalized) null else normalized)
        }
    }

    fun toggleTrackedAp(bssid: String) {
        val normalized = SignalMetrics.normalizeBssid(bssid)
        updateState { current ->
            val updated = if (normalized in current.trackedBssids) {
                current.trackedBssids - normalized
            } else {
                current.trackedBssids + normalized
            }
            current.copy(trackedBssids = updated)
        }
    }

    fun refreshNow() {
        performScan(isManual = true)
    }

    fun close() {
        cancelActiveScanJobs()
        pollingJob?.cancel()
        liveRssiJob?.cancel()
        broadcastJob?.cancel()
    }

    private fun performScan(isManual: Boolean) {
        val source = activeSource
        refreshSystemFlags()
        if (source.requiresPermissions && !_state.value.hasPermissions) return

        scanJob?.cancel()
        scanJob = scope.launch {
            if (source.supportsFullScanOnRealtimeTick) {
                if (isManual && source.manualScanDelayMs > 0L) {
                    updateState { it.copy(isScanning = true) }
                    delay(source.manualScanDelayMs)
                }
                val snapshot = withContext(workDispatcher) {
                    source.triggerScan()
                    source.readSnapshot()
                }
                applyScanSnapshot(snapshot, throttled = false, clearScanning = true)
                return@launch
            }

            updateState { it.copy(isScanning = true) }

            val (scanStarted, snapshot) = withContext(workDispatcher) {
                val started = source.triggerScan()
                started to source.readSnapshot()
            }

            if (scanStarted) {
                if (snapshot.accessPoints.isNotEmpty() || snapshot.currentConnection != null) {
                    applyScanSnapshot(snapshot, throttled = false, clearScanning = false)
                }
                scheduleScanTimeout(source)
            } else {
                scanTimeoutJob?.cancel()
                applyScanSnapshot(snapshot, throttled = true, clearScanning = true)
            }
        }
    }

    private fun scheduleScanTimeout(source: WifiScanSource) {
        scanTimeoutJob?.cancel()
        scanTimeoutJob = scope.launch {
            delay(SCAN_TIMEOUT_MS)
            if (_state.value.isScanning && activeSource === source && canScan(source)) {
                val snapshot = withContext(workDispatcher) { source.readSnapshot() }
                applyScanSnapshot(
                    snapshot = snapshot,
                    throttled = _state.value.isThrottled,
                    clearScanning = true
                )
            }
        }
    }

    private fun refreshSystemFlags() {
        val flags = activeSource.readSystemFlags()
        updateState {
            it.copy(
                isWifiEnabled = flags.isWifiEnabled,
                isLocationEnabled = flags.isLocationEnabled
            )
        }
    }

    private fun observeActiveSourceBroadcasts() {
        broadcastJob?.cancel()
        val source = activeSource
        broadcastJob = scope.launch {
            source.observeScanResults().collect { updated ->
                if (activeSource === source && canScan(source)) {
                    scanTimeoutJob?.cancel()
                    val snapshot = withContext(workDispatcher) { source.readSnapshot() }
                    // Only clear isThrottled when fresh scan results arrive (updated == true);
                    // preserving isThrottled on updated == false prevents banner flicker.
                    val nextThrottled = if (updated) false else _state.value.isThrottled
                    applyScanSnapshot(snapshot, throttled = nextThrottled, clearScanning = true)
                }
            }
        }
    }

    private fun startPollingIfNeeded() {
        pollingJob?.cancel()
        liveRssiJob?.cancel()
        if (!isForeground || !_state.value.isAutoScanEnabled) return

        liveRssiJob = scope.launch {
            while (isActive) {
                delay(REALTIME_RSSI_INTERVAL_MS)
                val current = _state.value
                val source = activeSource
                if (!current.isAutoScanEnabled || !canScan(source)) continue

                if (source.supportsFullScanOnRealtimeTick) {
                    val snapshot = withContext(workDispatcher) {
                        source.triggerScan()
                        source.readSnapshot()
                    }
                    applyScanSnapshot(snapshot, throttled = false, clearScanning = false)
                } else {
                    sampleConnectedRssiRealtime(source)
                }
            }
        }

        pollingJob = scope.launch {
            while (isActive) {
                val intervalMs = if (_state.value.isThrottled) {
                    THROTTLED_SCAN_INTERVAL_MS
                } else {
                    NORMAL_SCAN_INTERVAL_MS
                }
                delay(intervalMs)
                val current = _state.value
                val source = activeSource
                if (current.isAutoScanEnabled && !source.supportsFullScanOnRealtimeTick && canScan(source)) {
                    performScan(isManual = false)
                }
            }
        }
    }

    private suspend fun sampleConnectedRssiRealtime(source: WifiScanSource) {
        val conn = withContext(workDispatcher) { source.readCurrentConnection() } ?: return
        val now = clockMs()
        val cutoffMs = now - CONNECTED_HISTORY_WINDOW_MS
        val connKey = conn.normalizedBssid

        updateState { current ->
            val updatedConnectedHistory = appendSample(
                existing = current.connectedSignalHistory,
                sample = SignalSample(now, conn.rssiDbm),
                cutoffMs = cutoffMs
            )

            val updatedHistory = current.signalHistory.toMutableMap()
            updatedHistory[connKey] = appendSample(
                existing = updatedHistory[connKey].orEmpty(),
                sample = SignalSample(now, conn.rssiDbm),
                cutoffMs = cutoffMs
            )

            val previousConnKey = current.currentConnection?.normalizedBssid
            val roamed = previousConnKey != null && previousConnKey != connKey

            val updatedAps = current.allAccessPoints.map { ap ->
                when (ap.normalizedBssid) {
                    connKey -> ap.copy(
                        rssiDbm = conn.rssiDbm,
                        timestampMs = now,
                        isConnected = true,
                        isSeenInLatestScan = true
                    )
                    else -> if (ap.isConnected) ap.copy(isConnected = false) else ap
                }
            }

            val updatedRatings = if (roamed && current.excludeConnectedApInScore) {
                ChannelAnalyzer.analyzeAllBands(updatedAps, excludeBssid = connKey)
            } else {
                current.channelRatingsByBand
            }

            current.copy(
                currentConnection = conn,
                allAccessPoints = updatedAps,
                channelRatingsByBand = updatedRatings,
                signalHistory = updatedHistory,
                connectedSignalHistory = updatedConnectedHistory,
                lastUpdatedMs = now
            )
        }
    }

    private suspend fun applyScanSnapshot(
        snapshot: ScanSnapshot,
        throttled: Boolean,
        clearScanning: Boolean
    ) {
        val now = clockMs()
        val conn = snapshot.currentConnection
        val mergedAps = mergeAccessPoints(
            existing = _state.value.allAccessPoints,
            incoming = snapshot.accessPoints,
            connectedBssid = conn?.normalizedBssid
        )
        val excludeBssid = if (_state.value.excludeConnectedApInScore) conn?.normalizedBssid else null
        val ratingsByBand = withContext(workDispatcher) {
            ChannelAnalyzer.analyzeAllBands(mergedAps, excludeBssid)
        }

        updateState { current ->
            val updatedHistory = current.signalHistory.toMutableMap()
            val apCutoffMs = now - AP_HISTORY_WINDOW_MS

            for (ap in snapshot.accessPoints) {
                val key = ap.normalizedBssid
                updatedHistory[key] = appendSample(
                    existing = updatedHistory[key].orEmpty(),
                    sample = SignalSample(now, ap.rssiDbm),
                    cutoffMs = apCutoffMs
                )
            }

            val updatedConnectedHistory = if (conn != null) {
                appendSample(
                    existing = current.connectedSignalHistory,
                    sample = SignalSample(now, conn.rssiDbm),
                    cutoffMs = now - CONNECTED_HISTORY_WINDOW_MS
                )
            } else {
                emptyList()
            }

            val bandAps = mergedAps.filter { it.band == current.selectedBand }
            val tracked = if (current.trackedBssids.isEmpty() && bandAps.isNotEmpty()) {
                bandAps.take(DEFAULT_TRACKED_COUNT).map { it.normalizedBssid }.toSet()
            } else {
                current.trackedBssids
            }

            current.copy(
                allAccessPoints = mergedAps,
                currentConnection = conn,
                channelRatingsByBand = ratingsByBand,
                signalHistory = updatedHistory,
                connectedSignalHistory = updatedConnectedHistory,
                trackedBssids = tracked,
                isWifiEnabled = snapshot.isWifiEnabled,
                isLocationEnabled = snapshot.isLocationEnabled,
                isScanning = if (clearScanning) false else current.isScanning,
                hasCompletedInitialScan = current.hasCompletedInitialScan || clearScanning || mergedAps.isNotEmpty(),
                isThrottled = throttled,
                lastUpdatedMs = now
            )
        }
    }

    private fun canScan(source: WifiScanSource): Boolean =
        !source.requiresPermissions || _state.value.hasPermissions

    private fun cancelActiveScanJobs() {
        scanJob?.cancel()
        scanTimeoutJob?.cancel()
    }

    private inline fun updateState(crossinline transform: (WifiSessionState) -> WifiSessionState) {
        _state.update { current -> transform(current).withDerivedProjections() }
    }

    companion object {
        const val REALTIME_RSSI_INTERVAL_MS = 1_000L
        const val NORMAL_SCAN_INTERVAL_MS = 15_000L
        const val THROTTLED_SCAN_INTERVAL_MS = 30_000L
        const val SCAN_TIMEOUT_MS = 6_000L
        const val PERMISSION_DEBOUNCE_MS = 5_000L
        const val CONNECTED_HISTORY_WINDOW_MS = 60_000L
        const val AP_HISTORY_WINDOW_MS = 90_000L
        const val MAX_HISTORY_SAMPLES = 65
        const val DEFAULT_TRACKED_COUNT = 4

        internal fun mergeAccessPoints(
            existing: List<WifiAccessPoint>,
            incoming: List<WifiAccessPoint>,
            connectedBssid: String?
        ): List<WifiAccessPoint> {
            val normalizedConnected = connectedBssid?.let(SignalMetrics::normalizeBssid)
            val merged = LinkedHashMap<String, WifiAccessPoint>(existing.size + incoming.size)

            for (ap in existing) {
                val key = ap.normalizedBssid
                merged[key] = ap.copy(
                    isConnected = normalizedConnected != null && key == normalizedConnected,
                    isSeenInLatestScan = false
                )
            }

            for (ap in incoming) {
                val key = ap.normalizedBssid
                merged[key] = ap.copy(
                    isConnected = normalizedConnected != null && key == normalizedConnected,
                    isSeenInLatestScan = true
                )
            }

            return merged.values.sortedByDescending { it.rssiDbm }
        }

        private fun appendSample(
            existing: List<SignalSample>,
            sample: SignalSample,
            cutoffMs: Long
        ): List<SignalSample> = (existing.filter { it.timestampMs >= cutoffMs } + sample)
            .takeLast(MAX_HISTORY_SAMPLES)
    }
}
