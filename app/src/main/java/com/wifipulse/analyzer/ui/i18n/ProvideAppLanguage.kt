package com.wifipulse.analyzer.ui.i18n

import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import com.wifipulse.analyzer.model.AppLanguage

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
