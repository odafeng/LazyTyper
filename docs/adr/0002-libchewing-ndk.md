# 2. 以 libchewing (NDK/JNI) 作為注音轉換引擎

Status: Accepted

## Context

注音輸入法最困難的部分不是鍵盤 layout,而是「注音 → 漢字」的候選字轉換引擎
(詞庫 + 詞頻 + 斷詞)。自行從零打造品質難以接近成熟方案。

選項:

1. **libchewing(新酷音)**:台灣注音輸入法的事實標準開源引擎,C 撰寫,需透過
   NDK/JNI 整合,並隨附資料檔。內建使用者自訂詞庫與詞頻學習。
2. **自寫簡易詞頻轉換**:純 Kotlin,免 NDK,但選字準確度與使用體驗明顯較差。
3. **librime(中州韻)**:功能強大但更重、整合成本更高。

使用者明確要求一開始就採用 libchewing。

## Decision

採用 **libchewing**,以 git submodule 置於 `native/libchewing`,由 CMake
(`app/src/main/cpp/CMakeLists.txt`)在 NDK build 中編入,JNI shim 位於
`chewing_jni.cpp`,Kotlin 端封裝為 `ChewingEngine`。

為了讓專案在 submodule 尚未拉取/編譯前仍可建置與測試,引擎以 `ImeEngine` 介面抽象,
並提供純 Kotlin 的 `StubEngine` fallback:當 native 函式庫不存在或 `nativeNew()`
回傳 0 時,`EngineFactory` 自動退回 stub(僅回顯注音,不做轉換)。

libchewing 的使用者自訂詞庫(`chewing_userphrase_add`)是日後「餵語料學習個人化
選字」(Phase 4)的基礎。

## Consequences

正面:
- 直接取得成熟的注音轉換品質與詞頻學習,省下打造引擎的大量時間。
- Stub fallback 讓 Phase 1「能裝、能切換、能打字」可立即驗證,不被 native 編譯卡住。
- 個人化詞庫有現成 API 可接。

負面 / 取捨:
- 引入 NDK/JNI 與 C 依賴,build 變慢、跨 ABI 維護成本上升、debug 較困難。
- libchewing 需要資料檔,首次啟動要從 assets 解壓到 `filesDir`(尚未實作,Phase 1
  native wiring 的 TODO)。
- `chewing_jni.cpp` 中的候選列舉等呼叫需對照所 vendor 的 libchewing 版本實測驗證。
- libchewing 為 LGPL,需遵守授權(動態連結、提供對應原始碼)。
