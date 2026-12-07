package com.wifipulse.analyzer.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wifipulse.analyzer.data.preferences.SharedPrefsLanguageStore
import com.wifipulse.analyzer.data.scanner.AndroidWifiScanSource
import com.wifipulse.analyzer.data.scanner.DemoWifiScanSource
import com.wifipulse.analyzer.domain.session.WifiScanSession
import com.wifipulse.analyzer.domain.session.WifiSessionState
import com.wifipulse.analyzer.model.ApSortOption
import com.wifipulse.analyzer.model.AppLanguage
import com.wifipulse.analyzer.model.WifiBand
import kotlinx.coroutines.flow.StateFlow

/**
 * Thin Android lifecycle bridge that wires platform adapters into [WifiScanSession].
 */
class WifiAnalyzerViewModel(application: Application) : AndroidViewModel(application) {

    private val session = WifiScanSession(
        hardwareSource = AndroidWifiScanSource(application),
        demoSource = DemoWifiScanSource(),
        languageStore = SharedPrefsLanguageStore(application),
        scope = viewModelScope
    )

    val uiState: StateFlow<WifiSessionState> = session.state

    fun onPermissionResult(granted: Boolean) = session.onPermissionResult(granted)

    fun onForegroundChanged(foreground: Boolean) = session.onForegroundChanged(foreground)

    fun setLanguage(language: AppLanguage) = session.setLanguage(language)

    fun selectBand(band: WifiBand) = session.selectBand(band)

    fun toggleDemoMode() = session.toggleDemoMode()

    fun clearAccumulatedAps() = session.clearAccumulatedAps()

    fun toggleAutoScan() = session.toggleAutoScan()

    fun toggleExcludeConnectedAp() = session.toggleExcludeConnectedAp()

    fun updateSearchQuery(query: String) = session.updateSearchQuery(query)

    fun updateSortOption(option: ApSortOption) = session.updateSortOption(option)

    fun selectGraphAp(bssid: String?) = session.selectGraphAp(bssid)

    fun toggleTrackedAp(bssid: String) = session.toggleTrackedAp(bssid)

    fun refreshNow() = session.refreshNow()

    override fun onCleared() {
        session.close()
        super.onCleared()
    }
}
