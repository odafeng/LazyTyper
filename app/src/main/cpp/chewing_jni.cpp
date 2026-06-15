// JNI bridge between Kotlin (com.lazytyper.ime.engine.ChewingEngine) and libchewing.
//
// Two build modes (see app/src/main/cpp/CMakeLists.txt):
//   * HAVE_CHEWING=1  -> real libchewing is linked; calls go through chewing.h.
//   * (default stub)  -> libchewing submodule absent; nativeNew() returns 0 so the
//                        Kotlin side falls back to StubEngine. Keeps the app buildable
//                        and the keyboard testable before the native lib is wired.
//
// The HAVE_CHEWING branch is the integration seam: validate each call against the
// exact libchewing version you vendor before relying on it (API is stable but the
// candidate-enumeration calls in particular should be smoke-tested on device).

#include <jni.h>
#include <string>

#if HAVE_CHEWING
#include <chewing.h>
#endif

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_lazytyper_ime_engine_ChewingEngine_nativeNew(
    JNIEnv *env, jobject /*thiz*/, jstring dataPath) {
#if HAVE_CHEWING
    const char *path = env->GetStringUTFChars(dataPath, nullptr);
    ChewingContext *ctx = chewing_new2(path, nullptr, nullptr, nullptr);
    env->ReleaseStringUTFChars(dataPath, path);
    if (ctx != nullptr) {
        chewing_set_maxChiSymbolLen(ctx, 16);
        // Hanyu Pinyin: typed latin letters convert to Hanzi candidates.
        chewing_set_KBType(ctx, KB_HANYU_PINYIN);
    }
    return reinterpret_cast<jlong>(ctx);
#else
    (void) env;
    (void) dataPath;
    return 0; // signal "no native engine" -> Kotlin uses StubEngine
#endif
}

JNIEXPORT void JNICALL
Java_com_lazytyper_ime_engine_ChewingEngine_nativeFree(
    JNIEnv * /*env*/, jobject /*thiz*/, jlong handle) {
#if HAVE_CHEWING
    if (handle != 0) {
        chewing_delete(reinterpret_cast<ChewingContext *>(handle));
    }
#else
    (void) handle;
#endif
}

JNIEXPORT void JNICALL
Java_com_lazytyper_ime_engine_ChewingEngine_nativePush(
    JNIEnv * /*env*/, jobject /*thiz*/, jlong handle, jint key) {
#if HAVE_CHEWING
    chewing_handle_Default(reinterpret_cast<ChewingContext *>(handle), key);
#else
    (void) handle;
    (void) key;
#endif
}

JNIEXPORT void JNICALL
Java_com_lazytyper_ime_engine_ChewingEngine_nativeBackspace(
    JNIEnv * /*env*/, jobject /*thiz*/, jlong handle) {
#if HAVE_CHEWING
    chewing_handle_Backspace(reinterpret_cast<ChewingContext *>(handle));
#else
    (void) handle;
#endif
}

JNIEXPORT jstring JNICALL
Java_com_lazytyper_ime_engine_ChewingEngine_nativeBopomofo(
    JNIEnv *env, jobject /*thiz*/, jlong handle) {
#if HAVE_CHEWING
    char *s = chewing_bopomofo_String_static(reinterpret_cast<ChewingContext *>(handle));
    return env->NewStringUTF(s == nullptr ? "" : s);
#else
    (void) handle;
    return env->NewStringUTF("");
#endif
}

JNIEXPORT jstring JNICALL
Java_com_lazytyper_ime_engine_ChewingEngine_nativeCommit(
    JNIEnv *env, jobject /*thiz*/, jlong handle) {
#if HAVE_CHEWING
    auto *ctx = reinterpret_cast<ChewingContext *>(handle);
    if (chewing_commit_Check(ctx) == 0) {
        return env->NewStringUTF("");
    }
    char *s = chewing_commit_String(ctx);
    jstring out = env->NewStringUTF(s == nullptr ? "" : s);
    if (s != nullptr) {
        chewing_free(s);
    }
    return out;
#else
    (void) handle;
    return env->NewStringUTF("");
#endif
}

JNIEXPORT jobjectArray JNICALL
Java_com_lazytyper_ime_engine_ChewingEngine_nativeCandidates(
    JNIEnv *env, jobject /*thiz*/, jlong handle) {
    jclass stringClass = env->FindClass("java/lang/String");
#if HAVE_CHEWING
    auto *ctx = reinterpret_cast<ChewingContext *>(handle);
    int total = chewing_cand_TotalChoice(ctx);
    if (total < 0) {
        total = 0;
    }
    jobjectArray arr = env->NewObjectArray(total, stringClass, nullptr);
    chewing_cand_Enumerate(ctx);
    for (int i = 0; i < total && chewing_cand_hasNext(ctx); i++) {
        char *s = chewing_cand_String(ctx);
        env->SetObjectArrayElement(arr, i, env->NewStringUTF(s == nullptr ? "" : s));
        if (s != nullptr) {
            chewing_free(s);
        }
    }
    return arr;
#else
    (void) handle;
    return env->NewObjectArray(0, stringClass, nullptr);
#endif
}

JNIEXPORT void JNICALL
Java_com_lazytyper_ime_engine_ChewingEngine_nativeSelect(
    JNIEnv * /*env*/, jobject /*thiz*/, jlong handle, jint index) {
#if HAVE_CHEWING
    chewing_cand_choose_by_index(reinterpret_cast<ChewingContext *>(handle), index);
#else
    (void) handle;
    (void) index;
#endif
}

} // extern "C"
