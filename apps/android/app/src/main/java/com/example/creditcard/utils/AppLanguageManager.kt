package com.example.creditcard.utils

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

enum class AppLanguage(
    val id: String,
    val languageTag: String
) {
    SYSTEM("system", ""),
    ZH("zh", "zh-CN"),
    EN("en", "en");

    companion object {
        fun fromId(value: String?): AppLanguage =
            entries.firstOrNull { it.id == value } ?: SYSTEM

        fun fromLanguageTag(tag: String?): AppLanguage {
            val normalized = tag?.trim()?.lowercase(Locale.ROOT).orEmpty()
            return when {
                normalized.startsWith("zh") -> ZH
                normalized.startsWith("en") -> EN
                else -> SYSTEM
            }
        }
    }
}

object AppLanguageManager {
    private const val PREFS_NAME = "credit_card_language_prefs"
    private const val KEY_LANGUAGE = "app_language"

    private val _currentLanguage = MutableStateFlow(AppLanguage.SYSTEM)
    val currentLanguage: StateFlow<AppLanguage> = _currentLanguage

    fun init(context: Context) {
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val localeManager = context.getSystemService(LocaleManager::class.java)
            val locales = runCatching { localeManager?.applicationLocales }.getOrNull()
            if (locales == null || locales.isEmpty) {
                AppLanguage.SYSTEM
            } else {
                AppLanguage.fromLanguageTag(locales[0]?.toLanguageTag())
            }
        } else {
            loadSaved(context)
        }
        _currentLanguage.value = resolved
        save(context, resolved)
    }

    fun setLanguage(context: Context, language: AppLanguage) {
        val previous = _currentLanguage.value
        _currentLanguage.value = language
        save(context, language)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val localeManager = context.getSystemService(LocaleManager::class.java)
            val targetLocales = if (language == AppLanguage.SYSTEM) {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList.forLanguageTags(language.languageTag)
            }
            runCatching { localeManager?.applicationLocales = targetLocales }
        } else if (previous != language) {
            context.findActivity()?.recreate()
        }
    }

    fun resetToSystem(context: Context) {
        setLanguage(context, AppLanguage.SYSTEM)
    }

    fun wrapContext(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return base
        }
        val saved = loadSaved(base)
        if (saved == AppLanguage.SYSTEM) {
            return base
        }
        val locale = Locale.forLanguageTag(saved.languageTag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    private fun loadSaved(context: Context): AppLanguage {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return AppLanguage.fromId(prefs.getString(KEY_LANGUAGE, AppLanguage.SYSTEM.id))
    }

    private fun save(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, language.id)
            .apply()
    }

    private fun Context.findActivity(): Activity? {
        var current: Context? = this
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return current as? Activity
    }
}
