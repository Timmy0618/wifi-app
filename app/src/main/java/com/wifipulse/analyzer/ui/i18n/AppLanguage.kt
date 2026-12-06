package com.wifipulse.analyzer.ui.i18n

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.wifipulse.analyzer.R
import com.wifipulse.analyzer.model.ApSortOption
import com.wifipulse.analyzer.model.ChannelRating
import com.wifipulse.analyzer.model.CongestionLevel
import com.wifipulse.analyzer.model.StabilityLevel
import com.wifipulse.analyzer.model.WifiAccessPoint
import com.wifipulse.analyzer.model.WifiBand
import com.wifipulse.analyzer.model.WifiStandard
import java.util.Locale

enum class AppLanguage(val code: String, @param:StringRes val labelRes: Int) {
    SYSTEM("system", R.string.lang_system),
    ZH_TW("zh-TW", R.string.lang_zh_tw),
    ENGLISH("en", R.string.lang_en);

    fun toLocale(): Locale? = when (this) {
        SYSTEM -> null
        ZH_TW -> Locale.forLanguageTag("zh-Hant-TW")
        ENGLISH -> Locale.ENGLISH
    }

    companion object {
        private const val PREFS_NAME = "wifi_pulse_prefs"
        private const val KEY_LANGUAGE = "app_language"

        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: SYSTEM

        fun load(context: Context): AppLanguage {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return fromCode(prefs.getString(KEY_LANGUAGE, SYSTEM.code))
        }

        fun save(context: Context, language: AppLanguage) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LANGUAGE, language.code)
                .apply()
        }
    }
}

/**
 * Provides a localized Context, Configuration, and Resources subtree so every `stringResource(...)`
 * call updates immediately without restarting the Activity or interrupting live Wi-Fi monitoring.
 */
@Composable
fun ProvideAppLanguage(
    language: AppLanguage,
    content: @Composable () -> Unit
) {
    val baseContext = LocalContext.current
    val baseConfig = LocalConfiguration.current

    val (localizedContext, localizedConfig) = remember(language, baseConfig) {
        val targetLocale = language.toLocale()
        if (targetLocale == null) {
            baseContext to baseConfig
        } else {
            val newConfig = Configuration(baseConfig).apply {
                setLocale(targetLocale)
                setLocales(LocaleList(targetLocale))
            }
            val newContext = baseContext.createConfigurationContext(newConfig)
            newContext to newConfig
        }
    }

    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedConfig,
        LocalResources provides localizedContext.resources
    ) {
        key(language) {
            content()
        }
    }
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
fun WifiStandard.localizedShortLabel(): String = when (this) {
    WifiStandard.UNKNOWN -> stringResource(R.string.wifi_standard_unknown)
    else -> shortLabel
}

@Composable
fun WifiAccessPoint.localizedSsid(): String =
    ssid.ifBlank { stringResource(R.string.ap_hidden_ssid) }

@Composable
fun ChannelRating.localizedReason(): String {
    if (coChannelCount == 0 && overlappingCount == 0) {
        return when {
            band == WifiBand.BAND_2_4_GHZ && isPreferred -> stringResource(R.string.reason_clean_24_preferred)
            band == WifiBand.BAND_5_GHZ && isDfs -> stringResource(R.string.reason_clean_5_dfs)
            band == WifiBand.BAND_6_GHZ -> stringResource(R.string.reason_clean_6_psc)
            else -> stringResource(R.string.reason_clean_generic)
        }
    }

    val parts = mutableListOf<String>()
    if (coChannelCount > 0) parts += stringResource(R.string.reason_co_channel, coChannelCount)
    if (overlappingCount > 0) parts += stringResource(R.string.reason_overlapping, overlappingCount)
    if (strongestInterfererDbm != null) parts += stringResource(R.string.reason_strongest, strongestInterfererDbm)
    if (band == WifiBand.BAND_2_4_GHZ && !isPreferred) parts += stringResource(R.string.reason_non_standard_24)
    if (band == WifiBand.BAND_5_GHZ && isDfs) parts += stringResource(R.string.reason_dfs)
    return parts.joinToString(" · ")
}
