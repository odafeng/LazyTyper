package com.lazytyper.ime.engine

import android.util.Log

/**
 * Real engine backed by native libchewing via the JNI bridge in cpp/chewing_jni.cpp.
 *
 * libchewing needs its data directory on the filesystem; [tryCreate] receives the
 * path the caller extracted from assets. If the native library is missing or
 * initialisation fails (e.g. STUB build, missing data), [tryCreate] returns null and
 * the caller falls back to [StubEngine].
 */
class ChewingEngine private constructor(private var handle: Long) : ImeEngine {
    override val composing: String
        get() = nativeBopomofo(handle)

    override val candidates: List<String>
        get() = nativeCandidates(handle).toList()

    override fun pushKey(asciiKey: Char) {
        nativePush(handle, asciiKey.code)
    }

    override fun backspace() {
        nativeBackspace(handle)
    }

    override fun selectCandidate(index: Int): String {
        nativeSelect(handle, index)
        return nativeCommit(handle)
    }

    override fun reset() {
        // Re-create the context is overkill; clearing is done by committing/backspacing.
        // Left as a no-op for the bridge; revisit when wiring real session reset.
    }

    fun release() {
        if (handle != 0L) {
            nativeFree(handle)
            handle = 0L
        }
    }

    // --- JNI surface (implemented in cpp/chewing_jni.cpp) ---
    private external fun nativeBopomofo(handle: Long): String

    private external fun nativeCandidates(handle: Long): Array<String>

    private external fun nativePush(
        handle: Long,
        key: Int,
    )

    private external fun nativeBackspace(handle: Long)

    private external fun nativeSelect(
        handle: Long,
        index: Int,
    )

    private external fun nativeCommit(handle: Long): String

    private external fun nativeFree(handle: Long)

    private external fun nativeNew(dataPath: String): Long

    companion object {
        private const val TAG = "ChewingEngine"

        @Volatile
        private var libraryLoaded = false

        private fun ensureLibrary(): Boolean {
            if (libraryLoaded) return true
            return try {
                System.loadLibrary("lazytyper")
                libraryLoaded = true
                true
            } catch (e: UnsatisfiedLinkError) {
                Log.w(TAG, "native lib not available, falling back to stub", e)
                false
            }
        }

        /** Returns a working native engine, or null to signal fallback. */
        fun tryCreate(dataPath: String): ChewingEngine? {
            if (!ensureLibrary()) return null
            val instance = ChewingEngine(0L)
            val handle = instance.nativeNew(dataPath)
            if (handle == 0L) {
                Log.w(TAG, "nativeNew returned 0 (stub build or init failure); using stub")
                return null
            }
            instance.handle = handle
            return instance
        }
    }
}
