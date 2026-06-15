package com.lazytyper.ime.engine

import android.content.Context
import java.io.File

/**
 * Picks the best available engine at runtime: real [ChewingEngine] when the native
 * library + libchewing data are present, otherwise [StubEngine].
 *
 * TODO(Phase 1, native wiring): extract libchewing's data dir from assets into
 * [chewingDataDir] on first run before calling tryCreate. Until the submodule is
 * vendored this path stays empty and we fall back to the stub.
 */
object EngineFactory {
    fun create(context: Context): ImeEngine {
        val dataDir = chewingDataDir(context)
        return ChewingEngine.tryCreate(dataDir.absolutePath) ?: StubEngine()
    }

    private fun chewingDataDir(context: Context): File =
        File(context.filesDir, "chewing").apply { mkdirs() }
}
