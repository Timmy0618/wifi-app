package com.wifipulse.analyzer.data.preferences

import android.content.Context
import com.wifipulse.analyzer.domain.session.LanguagePreferenceStore
import com.wifipulse.analyzer.model.AppLanguage

/**
 * SharedPreferences adapter behind [LanguagePreferenceStore].
 */
class SharedPrefsLanguageStore(context: Context) : LanguagePreferenceStore {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun load(): AppLanguage =
        AppLanguage.fromCode(prefs.getString(KEY_LANGUAGE, AppLanguage.SYSTEM.code))

    override fun save(language: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.code).apply()
    }

    companion object {
        private const val PREFS_NAME = "wifi_pulse_prefs"
        private const val KEY_LANGUAGE = "app_language"
    }
}
