package com.wifipulse.analyzer.domain.session

import com.wifipulse.analyzer.data.scanner.DemoWifiScanSource
import com.wifipulse.analyzer.model.AppLanguage
import com.wifipulse.analyzer.model.ChannelWidth
import com.wifipulse.analyzer.model.CurrentConnectionInfo
import com.wifipulse.analyzer.model.WifiAccessPoint
import com.wifipulse.analyzer.model.WifiBand
import com.wifipulse.analyzer.model.WifiStandard
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WifiScanSessionTest {

    @Test
    fun `partial scans retain missing APs and clear-and-rescan resets accumulated list`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val hardware = FakeHardwareScanSource()
        val session = createSession(hardware, dispatcher)

        hardware.snapshot = ScanSnapshot(
            accessPoints = listOf(
                makeAp("AA:01", WifiBand.BAND_2_4_GHZ, 1, -50),
                makeAp("AA:02", WifiBand.BAND_2_4_GHZ, 6, -62)
            ),
            currentConnection = null
        )
        session.onPermissionResult(true)
        runCurrent()
        hardware.emitBroadcast(updated = true)
        runCurrent()

        assertEquals(2, session.state.value.allAccessPoints.size)
        assertEquals(0, session.state.value.retainedBandApCount)

        // Second scan misses AA:01, updates aa:02 (lowercase!), and discovers AA:03
        hardware.snapshot = ScanSnapshot(
            accessPoints = listOf(
                makeAp("aa:02", WifiBand.BAND_2_4_GHZ, 6, -58),
                makeAp("AA:03", WifiBand.BAND_2_4_GHZ, 11, -70)
            ),
            currentConnection = null
        )
        session.refreshNow()
        runCurrent()
        hardware.emitBroadcast(updated = true)
        runCurrent()

        val aps = session.state.value.allAccessPoints
        assertEquals(3, aps.size)
        assertEquals(1, session.state.value.retainedBandApCount)
        assertFalse(aps.first { it.normalizedBssid == "aa:01" }.isSeenInLatestScan)
        assertTrue(aps.first { it.normalizedBssid == "aa:02" }.isSeenInLatestScan)
        assertEquals(-58, aps.first { it.normalizedBssid == "aa:02" }.rssiDbm)
        // Signal history keys are consistently normalized across uppercase/lowercase BSSIDs (no duplicate AA:02 key)
        assertTrue(session.state.value.signalHistory.containsKey("aa:02"))
        assertFalse(session.state.value.signalHistory.containsKey("AA:02"))
        assertEquals(-58, session.state.value.signalHistory["aa:02"]?.last()?.rssiDbm)

        // Clear and rescan drops retained APs and keeps only newly scanned APs
        hardware.snapshot = ScanSnapshot(
            accessPoints = listOf(makeAp("AA:03", WifiBand.BAND_2_4_GHZ, 11, -68)),
            currentConnection = null
        )
        session.clearAccumulatedAps()
        runCurrent()
        hardware.emitBroadcast(updated = true)
        runCurrent()

        assertEquals(1, session.state.value.allAccessPoints.size)
        assertEquals("aa:03", session.state.value.allAccessPoints.first().normalizedBssid)
        session.close()
    }

    @Test
    fun `throttled scan keeps throttle banner on updated=false broadcast and clears on updated=true`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val hardware = FakeHardwareScanSource(triggerResult = false)
        val session = createSession(hardware, dispatcher)

        hardware.snapshot = ScanSnapshot(
            accessPoints = listOf(makeAp("AA:01", WifiBand.BAND_2_4_GHZ, 6, -55)),
            currentConnection = null
        )
        session.onPermissionResult(true)
        runCurrent()

        assertTrue(session.state.value.isThrottled)
        assertEquals(StatusBanner.THROTTLED, session.state.value.statusBanner)
        assertFalse(session.state.value.isScanning)

        // Android emits updated=false while throttled: banner must NOT flicker off
        hardware.emitBroadcast(updated = false)
        runCurrent()
        assertTrue(session.state.value.isThrottled)
        assertEquals(StatusBanner.THROTTLED, session.state.value.statusBanner)

        // Fresh scan broadcast (updated=true) clears throttle state
        hardware.emitBroadcast(updated = true)
        runCurrent()
        assertFalse(session.state.value.isThrottled)
        assertEquals(StatusBanner.NONE, session.state.value.statusBanner)
        session.close()
    }

    @Test
    fun `scan timeout clears isScanning after 6 seconds when no broadcast arrives`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val hardware = FakeHardwareScanSource(triggerResult = true)
        val session = createSession(hardware, dispatcher)

        session.onPermissionResult(true)
        runCurrent()
        assertTrue(session.state.value.isScanning)

        advanceTimeBy(WifiScanSession.SCAN_TIMEOUT_MS + 100L)
        runCurrent()

        assertFalse(session.state.value.isScanning)
        assertTrue(session.state.value.hasCompletedInitialScan)
        session.close()
    }

    @Test
    fun `1Hz live RSSI monitor updates stability metrics and clears old isConnected on roaming`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val hardware = FakeHardwareScanSource(triggerResult = true)
        val conn1 = makeConnection("AA:01", -50)
        val conn2 = makeConnection("AA:02", -45)
        hardware.snapshot = ScanSnapshot(
            accessPoints = listOf(
                makeAp("AA:01", WifiBand.BAND_2_4_GHZ, 1, -50, isConnected = true),
                makeAp("AA:02", WifiBand.BAND_2_4_GHZ, 11, -60, isConnected = false)
            ),
            currentConnection = conn1
        )
        hardware.currentConnection = conn1

        val session = createSession(hardware, dispatcher)
        session.onPermissionResult(true)
        session.onForegroundChanged(true)
        runCurrent()
        hardware.emitBroadcast(updated = true)
        runCurrent()

        // Roam to AA:02 during 1 Hz polling
        hardware.currentConnection = conn2
        advanceTimeBy(1_000L)
        runCurrent()

        val state = session.state.value
        assertEquals("AA:02", state.currentConnection?.bssid)
        assertFalse(state.allAccessPoints.first { it.normalizedBssid == "aa:01" }.isConnected)
        assertTrue(state.allAccessPoints.first { it.normalizedBssid == "aa:02" }.isConnected)
        assertNotNull(state.connectedStability)
        assertEquals(-45, state.connectedSignalHistory.last().rssiDbm)
        assertTrue(state.connectedSignalHistory.size >= 2)
        session.close()
    }

    @Test
    fun `demo mode works without permissions and hides hardware warning banners`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val hardware = FakeHardwareScanSource(
            flags = SystemFlags(isWifiEnabled = false, isLocationEnabled = false)
        )
        val session = createSession(hardware, dispatcher)

        assertEquals(StatusBanner.WIFI_DISABLED, session.state.value.statusBanner)

        session.toggleDemoMode()
        advanceTimeBy(500L)
        runCurrent()

        val state = session.state.value
        assertTrue(state.isDemoMode)
        assertEquals(StatusBanner.NONE, state.statusBanner)
        assertTrue(state.allAccessPoints.isNotEmpty())
        assertNotNull(state.currentConnection)
        session.close()
    }

    @Test
    fun `language store seam persists selection without Android context`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = InMemoryLanguageStore(AppLanguage.ENGLISH)
        val session = createSession(FakeHardwareScanSource(), dispatcher, languageStore = store)

        assertEquals(AppLanguage.ENGLISH, session.state.value.appLanguage)

        session.setLanguage(AppLanguage.ZH_TW)
        assertEquals(AppLanguage.ZH_TW, session.state.value.appLanguage)
        assertEquals(AppLanguage.ZH_TW, store.load())
        session.close()
    }

    private fun kotlinx.coroutines.test.TestScope.createSession(
        hardware: WifiScanSource,
        dispatcher: kotlinx.coroutines.CoroutineDispatcher,
        languageStore: LanguagePreferenceStore = InMemoryLanguageStore()
    ): WifiScanSession = WifiScanSession(
        hardwareSource = hardware,
        demoSource = DemoWifiScanSource(
            clockMs = { testScheduler.currentTime },
            manualScanDelayMs = 0L
        ),
        languageStore = languageStore,
        scope = this,
        workDispatcher = dispatcher,
        clockMs = { testScheduler.currentTime }
    )

    private class FakeHardwareScanSource(
        var triggerResult: Boolean = true,
        var flags: SystemFlags = SystemFlags(isWifiEnabled = true, isLocationEnabled = true)
    ) : WifiScanSource {
        override val requiresPermissions: Boolean = true
        override val supportsFullScanOnRealtimeTick: Boolean = false

        var snapshot: ScanSnapshot = ScanSnapshot(emptyList(), null)
        var currentConnection: CurrentConnectionInfo? = null
        private val broadcasts = MutableSharedFlow<Boolean>(extraBufferCapacity = 4)

        override fun readSystemFlags(): SystemFlags = flags
        override fun triggerScan(): Boolean = triggerResult
        override fun observeScanResults(): Flow<Boolean> = broadcasts
        override fun readSnapshot(): ScanSnapshot = snapshot.copy(
            isWifiEnabled = flags.isWifiEnabled,
            isLocationEnabled = flags.isLocationEnabled
        )
        override fun readCurrentConnection(): CurrentConnectionInfo? = currentConnection

        suspend fun emitBroadcast(updated: Boolean) {
            broadcasts.emit(updated)
        }
    }

    private class InMemoryLanguageStore(
        private var current: AppLanguage = AppLanguage.SYSTEM
    ) : LanguagePreferenceStore {
        override fun load(): AppLanguage = current
        override fun save(language: AppLanguage) {
            current = language
        }
    }

    private fun makeAp(
        bssid: String,
        band: WifiBand,
        channel: Int,
        rssi: Int,
        isConnected: Boolean = false
    ): WifiAccessPoint = WifiAccessPoint(
        bssid = bssid,
        ssid = "Net_$bssid",
        band = band,
        primaryFrequencyMhz = band.channelToFrequencyMhz(channel),
        centerFrequencyMhz = band.channelToFrequencyMhz(channel),
        primaryChannel = channel,
        centerChannel = channel,
        channelWidth = ChannelWidth.WIDTH_20_MHZ,
        rssiDbm = rssi,
        standard = WifiStandard.WIFI_6,
        security = "WPA3",
        timestampMs = 0L,
        isConnected = isConnected
    )

    private fun makeConnection(bssid: String, rssi: Int): CurrentConnectionInfo = CurrentConnectionInfo(
        ssid = "Net_$bssid",
        bssid = bssid,
        ipAddress = "192.168.1.50",
        rssiDbm = rssi,
        linkSpeedMbps = 866,
        txLinkSpeedMbps = 866,
        rxLinkSpeedMbps = 780,
        frequencyMhz = WifiBand.BAND_2_4_GHZ.channelToFrequencyMhz(6),
        band = WifiBand.BAND_2_4_GHZ,
        channel = 6,
        channelWidth = ChannelWidth.WIDTH_20_MHZ,
        standard = WifiStandard.WIFI_6
    )
}
