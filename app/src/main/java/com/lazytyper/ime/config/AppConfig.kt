package com.lazytyper.ime.config

import android.content.Context
import com.lazytyper.ime.BuildConfig

/**
 * Reads/writes the user-supplied AI backend settings (backend URL + APP token) from
 * SharedPreferences. No Anthropic key ever lives in the app — only the URL of the user's
 * own backend and the bearer token that backend expects.
 *
 * When the user hasn't entered a value, each getter falls back to the build-time default baked
 * into [BuildConfig] from the gitignored `secrets.properties` (empty on CI / the public repo), so
 * a personal single-user build works out of the box and survives reinstalls without re-typing the
 * token — while the in-app settings still override the baked default.
 *
 * [backendUrl] is normalised (trailing slash trimmed). [isConfigured] is true only when both
 * values resolve to non-empty, so callers can degrade gracefully when nothing is set yet.
 */
class AppConfig(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var backendUrl: String
        get() =
            prefs.getString(KEY_URL, "").orEmpty().trim()
                .ifEmpty { BuildConfig.BACKEND_URL }.trim().trimEnd('/')
        set(value) {
            prefs.edit().putString(KEY_URL, value.trim()).apply()
        }

    var appToken: String
        get() =
            prefs.getString(KEY_TOKEN, "").orEmpty().trim()
                .ifEmpty { BuildConfig.APP_TOKEN }.trim()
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

    /**
     * Compact on-device "style profile" distilled from the user's imported chat history (frequent
     * words, particles, names, register, a few example lines). Sent with each voice-refine request
     * so the cloud model corrects in the user's own tone. Empty until a history import builds it.
     */
    var voiceStyle: String
        get() = prefs.getString(KEY_VOICE_STYLE, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_VOICE_STYLE, value).apply()
        }

    /**
     * User-defined custom words, one per line as `pinyin 詞` (e.g. `wutong 無痛`). Merged into the
     * Pinyin dictionary at engine-build time so they lead their key and join sentence decoding. The
     * raw text is kept verbatim so the settings editor round-trips exactly what the user typed; the
     * engine re-parses it. Empty by default.
     */
    var customWords: String
        get() = prefs.getString(KEY_CUSTOM_WORDS, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_CUSTOM_WORDS, value).apply()
        }

    /**
     * Name of the selected accent-colour preset (an `AccentTheme` enum constant). Empty until the
     * user picks one; the theme layer maps empty/unknown back to the gold default.
     */
    var accentName: String
        get() = prefs.getString(KEY_ACCENT, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_ACCENT, value).apply()
        }

    /**
     * Fingerprint of the baked-in seed-learning assets last imported (see
     * [com.lazytyper.ime.learn.SeedLearning]); empty until the first import.
     */
    var seedFingerprint: String
        get() = prefs.getString(KEY_SEED_FINGERPRINT, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_SEED_FINGERPRINT, value).apply()
        }

    val isConfigured: Boolean
        get() = backendUrl.isNotEmpty() && appToken.isNotEmpty()

    private companion object {
        const val PREFS = "lazytyper_ai"
        const val KEY_URL = "backend_url"
        const val KEY_TOKEN = "app_token"
        const val KEY_AUTO_POLISH = "auto_polish"
        const val KEY_VOICE_STYLE = "voice_style"
        const val KEY_CUSTOM_WORDS = "custom_words"
        const val KEY_ACCENT = "accent_theme"
        const val KEY_SEED_FINGERPRINT = "seed_fingerprint"
    }
}
