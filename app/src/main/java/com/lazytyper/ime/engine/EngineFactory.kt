package com.lazytyper.ime.engine

import android.content.Context
import android.util.Log
import java.io.File

/**
 * Picks the best available engine at runtime:
 *  1. real [ChewingEngine] when the native library + libchewing data are present;
 *  2. otherwise the pure-Kotlin [PinyinEngine], backed by the bundled
 *     `assets/pinyin_dict.json` syllable -> Hanzi table;
 *  3. [StubEngine] only if the dictionary asset cannot be read.
 *
 * The native path stays stubbed until libchewing (a Rust/Cargo C-API project) is
 * cross-compiled for the Android ABIs; see docs/adr/0003-pinyin-engine.md.
 */
object EngineFactory {
    private const val TAG = "EngineFactory"
    private const val DICT_ASSET = "pinyin_dict.json"

    fun create(context: Context): ImeEngine {
        val dataDir = chewingDataDir(context)
        ChewingEngine.tryCreate(dataDir.absolutePath)?.let { return it }
        return createPinyinEngine(context) ?: StubEngine()
    }

    private fun createPinyinEngine(context: Context): PinyinEngine? =
        try {
            val json = context.assets.open(DICT_ASSET).bufferedReader().use { it.readText() }
            PinyinEngine(PinyinDictionary.fromJson(json))
        } catch (e: java.io.IOException) {
            Log.w(TAG, "pinyin dictionary asset missing; falling back to stub", e)
            null
        }

    private fun chewingDataDir(context: Context): File = File(context.filesDir, "chewing").apply { mkdirs() }
}
