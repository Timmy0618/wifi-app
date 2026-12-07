package com.wifipulse.analyzer.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.wifipulse.analyzer.R
import com.wifipulse.analyzer.domain.session.StatusBanner
import com.wifipulse.analyzer.model.ApSortOption
import com.wifipulse.analyzer.model.AppLanguage
import com.wifipulse.analyzer.model.ChannelDiagnosis
import com.wifipulse.analyzer.model.ChannelRating
import com.wifipulse.analyzer.model.CleanChannelHighlight
import com.wifipulse.analyzer.model.CongestionLevel
import com.wifipulse.analyzer.model.CurrentConnectionInfo
import com.wifipulse.analyzer.model.StabilityLevel
import com.wifipulse.analyzer.model.WifiAccessPoint
import com.wifipulse.analyzer.model.WifiStandard

@Composable
fun AppLanguage.localizedLabel(): String = when (this) {
    AppLanguage.SYSTEM -> stringResource(R.string.lang_system)
    AppLanguage.ZH_TW -> stringResource(R.string.lang_zh_tw)
    AppLanguage.ENGLISH -> stringResource(R.string.lang_en)
}

@Composable
fun StatusBanner.localizedMessage(): String? = when (this) {
    StatusBanner.NONE -> null
    StatusBanner.WIFI_DISABLED -> stringResource(R.string.warn_wifi_disabled)
    StatusBanner.LOCATION_DISABLED -> stringResource(R.string.warn_location_disabled)
    StatusBanner.THROTTLED -> stringResource(R.string.warn_throttled)
}

@Composable
fun CongestionLevel.localizedLabel(): String = when (this) {
    CongestionLevel.EXCELLENT -> stringResource(R.string.congestion_excellent)
    CongestionLevel.GOOD -> stringResource(R.string.congestion_good)
    CongestionLevel.MODERATE -> stringResource(R.string.congestion_moderate)
    CongestionLevel.CONGESTED -> stringResource(R.string.congestion_congested)
}

@Composable
fun StabilityLevel.localizedLabel(): String = when (this) {
    StabilityLevel.VERY_STABLE -> stringResource(R.string.stability_very_stable)
    StabilityLevel.STABLE -> stringResource(R.string.stability_stable)
    StabilityLevel.FLUCTUATING -> stringResource(R.string.stability_fluctuating)
    StabilityLevel.UNSTABLE -> stringResource(R.string.stability_unstable)
}

@Composable
fun StabilityLevel.localizedDescription(): String = when (this) {
    StabilityLevel.VERY_STABLE -> stringResource(R.string.stability_very_stable_desc)
    StabilityLevel.STABLE -> stringResource(R.string.stability_stable_desc)
    StabilityLevel.FLUCTUATING -> stringResource(R.string.stability_fluctuating_desc)
    StabilityLevel.UNSTABLE -> stringResource(R.string.stability_unstable_desc)
}

@Composable
fun ApSortOption.localizedLabel(): String = when (this) {
    ApSortOption.SIGNAL_DESC -> stringResource(R.string.sort_signal)
    ApSortOption.CHANNEL_ASC -> stringResource(R.string.sort_channel)
    ApSortOption.SSID_ASC -> stringResource(R.string.sort_ssid)
}

@Composable
fun WifiStandard.localizedShortLabel(): String =
    shortLabel ?: stringResource(R.string.wifi_standard_unknown)

@Composable
fun WifiAccessPoint.localizedSsid(): String =
    ssid.ifBlank { stringResource(R.string.ap_hidden_ssid) }

@Composable
fun CurrentConnectionInfo.localizedSsid(): String = when {
    ssid == null -> stringResource(R.string.conn_unknown_ssid)
    ssid.isBlank() -> stringResource(R.string.ap_hidden_ssid)
    else -> ssid
}

@Composable
fun CurrentConnectionInfo.localizedIpAddress(): String =
    ipAddress ?: stringResource(R.string.common_unknown)

@Composable
fun ChannelRating.localizedReason(): String = diagnosis.localizedText()

@Composable
fun ChannelDiagnosis.localizedText(): String = when (this) {
    is ChannelDiagnosis.Clean -> when (highlight) {
        CleanChannelHighlight.PREFERRED_24_GHZ -> stringResource(R.string.reason_clean_24_preferred)
        CleanChannelHighlight.DFS_5_GHZ -> stringResource(R.string.reason_clean_5_dfs)
        CleanChannelHighlight.PSC_6_GHZ -> stringResource(R.string.reason_clean_6_psc)
        CleanChannelHighlight.GENERIC -> stringResource(R.string.reason_clean_generic)
    }
    is ChannelDiagnosis.Interfered -> buildList {
        if (coChannelCount > 0) add(stringResource(R.string.reason_co_channel, coChannelCount))
        if (overlappingCount > 0) add(stringResource(R.string.reason_overlapping, overlappingCount))
        if (strongestInterfererDbm != null) add(stringResource(R.string.reason_strongest, strongestInterfererDbm))
        if (isNonStandard24Ghz) add(stringResource(R.string.reason_non_standard_24))
        if (isDfs5Ghz) add(stringResource(R.string.reason_dfs))
    }.joinToString(" · ")
}
