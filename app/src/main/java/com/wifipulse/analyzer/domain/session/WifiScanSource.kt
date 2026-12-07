package com.wifipulse.analyzer.domain.session

import com.wifipulse.analyzer.model.AppLanguage
import com.wifipulse.analyzer.model.CurrentConnectionInfo
import com.wifipulse.analyzer.model.WifiAccessPoint
import kotlinx.coroutines.flow.Flow

data class ScanSnapshot(
    val accessPoints: List<WifiAccessPoint>,
    val currentConnection: CurrentConnectionInfo?,
    val isWifiEnabled: Boolean = true,
    val isLocationEnabled: Boolean = true
)

data class SystemFlags(
    val isWifiEnabled: Boolean,
    val isLocationEnabled: Boolean
)

/**
 * Seam between the pure-Kotlin scan session engine and a Wi-Fi telemetry provider
 * (Android hardware adapter, Demo adapter, or in-memory test fake).
 */
interface WifiScanSource {
    val requiresPermissions: Boolean
    val supportsFullScanOnRealtimeTick: Boolean
    val manualScanDelayMs: Long get() = 0L

    fun readSystemFlags(): SystemFlags

    /**
     * Triggers an active scan. Returns false when throttled by the platform.
     */
    fun triggerScan(): Boolean

    /**
     * Emits true when fresh scan results arrive, or false when a throttled/cached broadcast fires.
     */
    fun observeScanResults(): Flow<Boolean>

    fun readSnapshot(): ScanSnapshot

    fun readCurrentConnection(): CurrentConnectionInfo?
}

/**
 * Local-substitutable seam for persisting the selected [AppLanguage].
 */
interface LanguagePreferenceStore {
    fun load(): AppLanguage
    fun save(language: AppLanguage)
}
