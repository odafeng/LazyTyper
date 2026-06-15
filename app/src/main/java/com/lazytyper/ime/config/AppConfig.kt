package com.lazytyper.ime.config

import android.content.Context

/**
 * Reads/writes the user-supplied AI backend settings (backend URL + APP token) from
 * SharedPreferences. No Anthropic key ever lives in the app — only the URL of the user's
 * own backend and the bearer token that backend expects.
 *
 * [backendUrl] is normalised (trailing slash trimmed). [isConfigured] is true only when
 * both values are present, so callers can degrade gracefully when the user hasn't filled
 * the settings in yet.
 */
class AppConfig(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var backendUrl: String
        get() = prefs.getString(KEY_URL, "").orEmpty().trim().trimEnd('/')
        set(value) {
            prefs.edit().putString(KEY_URL, value.trim()).apply()
        }

    var appToken: String
        get() = prefs.getString(KEY_TOKEN, "").orEmpty().trim()
        set(value) {
            prefs.edit().putString(KEY_TOKEN, value.trim()).apply()
        }

    /**
     * Optional Typeless-style auto-polish of voice transcripts. Default FALSE so on-device
     * dictation stays free — only when this is ON (and the backend is configured) is each
     * final transcript sent through the AI refiner before being committed.
     */
    var autoPolish: Boolean
        get() = prefs.getBoolean(KEY_AUTO_POLISH, false)
        set(value) {
            prefs.edit().putBoolean(KEY_AUTO_POLISH, value).apply()
        }

    val isConfigured: Boolean
        get() = backendUrl.isNotEmpty() && appToken.isNotEmpty()

    private companion object {
        const val PREFS = "lazytyper_ai"
        const val KEY_URL = "backend_url"
        const val KEY_TOKEN = "app_token"
        const val KEY_AUTO_POLISH = "auto_polish"
    }
}
