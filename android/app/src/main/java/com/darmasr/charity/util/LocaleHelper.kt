package com.darmasr.charity.util

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import android.view.View
import java.util.Locale

/**
 * Helper for managing app locale (English/Arabic)
 *
 * FIXED: Added proper RTL layout direction support
 *
 * USAGE:
 * 1. In your MainActivity, override attachBaseContext:
 *    override fun attachBaseContext(newBase: Context) {
 *        super.attachBaseContext(LocaleHelper.onAttach(newBase))
 *    }
 *
 * 2. To toggle language (from Compose):
 *    val activity = context.findActivity()
 *    activity?.let { LocaleHelper.toggleLanguage(it) }
 *
 * 3. To check current language:
 *    LocaleHelper.isArabic(context)
 */
object LocaleHelper {

    const val LANG_ENGLISH = "en"
    const val LANG_ARABIC = "ar"
    private const val PREF_NAME = "language_pref"
    private const val KEY_LANGUAGE = "selected_language"

    /**
     * Call this in attachBaseContext of your Activity
     * This is REQUIRED for language switching to work
     */
    fun onAttach(context: Context): Context {
        val lang = getPersistedLanguage(context)
        return updateResources(context, lang)
    }

    /**
     * Get the currently saved language code
     */
    fun getPersistedLanguage(context: Context): String {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_LANGUAGE, LANG_ARABIC) ?: LANG_ARABIC
    }

    /**
     * Check if current language is Arabic
     */
    fun isArabic(context: Context): Boolean {
        return getPersistedLanguage(context) == LANG_ARABIC
    }

    /**
     * Get current language display name
     */
    fun getCurrentLanguageName(context: Context): String {
        return if (isArabic(context)) "العربية" else "English"
    }

    /**
     * Get layout direction based on current language
     * Returns View.LAYOUT_DIRECTION_RTL for Arabic, LTR for English
     */
    fun getLayoutDirection(context: Context): Int {
        return if (isArabic(context)) {
            View.LAYOUT_DIRECTION_RTL
        } else {
            View.LAYOUT_DIRECTION_LTR
        }
    }

    /**
     * Set the app locale and return updated context
     */
    fun setLocale(context: Context, language: String): Context {
        persistLanguage(context, language)
        return updateResources(context, language)
    }

    /**
     * Toggle between Arabic and English
     * Uses activity.recreate() for clean restart
     */
    fun toggleLanguage(activity: Activity) {
        val currentLang = getPersistedLanguage(activity)
        val newLang = if (currentLang == LANG_ARABIC) LANG_ENGLISH else LANG_ARABIC

        // Save new language preference
        persistLanguage(activity, newLang)

        // Recreate activity to apply new locale
        activity.recreate()
    }

    /**
     * Set specific language and recreate activity
     */
    fun setLanguage(activity: Activity, language: String) {
        val currentLang = getPersistedLanguage(activity)
        if (currentLang != language) {
            persistLanguage(activity, language)
            activity.recreate()
        }
    }

    /**
     * Save language preference to SharedPreferences
     */
    private fun persistLanguage(context: Context, language: String) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_LANGUAGE, language).apply()
    }

    /**
     * Update context resources with new locale
     * FIXED: Now properly sets layout direction for RTL languages
     */
    private fun updateResources(context: Context, language: String): Context {
        val locale = Locale(language)
        Locale.setDefault(locale)

        val config = Configuration(context.resources.configuration)

        // ✅ FIX: Set layout direction based on language
        val layoutDirection = if (language == LANG_ARABIC) {
            View.LAYOUT_DIRECTION_RTL
        } else {
            View.LAYOUT_DIRECTION_LTR
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            config.setLocale(locale)
            config.setLocales(LocaleList(locale))
            // ✅ FIX: Explicitly set layout direction
            config.setLayoutDirection(locale)
            context.createConfigurationContext(config)
        } else {
            @Suppress("DEPRECATION")
            config.locale = locale
            // ✅ FIX: Set layout direction for older APIs
            config.setLayoutDirection(locale)
            @Suppress("DEPRECATION")
            context.resources.updateConfiguration(config, context.resources.displayMetrics)
            context
        }
    }
}