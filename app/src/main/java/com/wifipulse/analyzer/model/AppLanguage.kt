package com.wifipulse.analyzer.model

import java.util.Locale

enum class AppLanguage(val code: String) {
    SYSTEM("system"),
    ZH_TW("zh-TW"),
    ENGLISH("en");

    fun toLocale(): Locale? = when (this) {
        SYSTEM -> null
        ZH_TW -> Locale.forLanguageTag("zh-Hant-TW")
        ENGLISH -> Locale.ENGLISH
    }

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: SYSTEM
    }
}
