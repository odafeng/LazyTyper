# LazyTyper

一個 Android 自訂鍵盤（IME），目標是「**打字 + 語音**輸入」並讓 **emoji 能在面板上直接用點的**。
打字主軸為**中文注音**，轉換引擎使用 [libchewing（新酷音）](https://github.com/chewing/libchewing)。

> Typeless 是 macOS 的 AI 語音聽寫工具；LazyTyper 借用其「語音 + AI 整理」的概念，
> 但落地形態是 Android 鍵盤。

## 路線圖

| Phase | 內容 | 狀態 |
|---|---|---|
| 1 | NDK/JNI 接 libchewing + 注音鍵盤 + 候選列 + commit | 🚧 骨架完成（stub fallback 可跑） |
| 2 | 可點按 Emoji 面板（分類 / grid / 最近使用） | ⬜ |
| 3 | 語音輸入（`SpeechRecognizer`） | ⬜ |
| 4 | 個人化：語料 → 自訂詞庫；Claude API 風格改寫 + emoji 建議 | ⬜ |

## 架構

```
app/src/main/
├── java/com/lazytyper/ime/
│   ├── LazyTyperService.kt      # InputMethodService（Compose 宿主）
│   ├── SettingsActivity.kt      # 引導啟用/切換輸入法、麥克風權限
│   ├── engine/                  # ImeEngine 介面 + ChewingEngine(native) + StubEngine
│   ├── keymap/BopomofoKeymap.kt # 標準（大千）注音 → ASCII 鍵位對照
│   └── ui/                      # CandidateBar / BopomofoKeyboard / KeyboardScreen
└── cpp/                         # CMake + JNI bridge to libchewing
```

設計要點：UI 透過 `ImeEngine` 介面與引擎解耦。`EngineFactory` 在執行期偵測 native
函式庫是否可用——可用則用 `ChewingEngine`，否則退回 `StubEngine`（僅回顯注音）。
詳見 [ADR 0001](docs/adr/0001-compose-in-ime.md)、[ADR 0002](docs/adr/0002-libchewing-ndk.md)。

## 開發環境設定

1. **用 Android Studio 開啟專案**（會自動產生 Gradle wrapper），或先安裝 Gradle 後執行 `gradle wrapper`。
2. 安裝 **NDK** 與 **CMake**（SDK Manager）。
3. 加入 libchewing 原始碼（啟用真正的注音轉換）：
   ```bash
   git submodule add https://github.com/chewing/libchewing.git native/libchewing
   git submodule update --init --recursive
   ```
   未加入前，native 會以 **STUB 模式**建置，鍵盤可運作但只回顯注音、不轉漢字。
4. 啟用 pre-commit：`pre-commit install`

## Phase 1 驗收方式

1. `Run` app → 開啟 `SettingsActivity`。
2. 「啟用 LazyTyper 輸入法」→ 系統設定中開啟。
3. 「切換到 LazyTyper」→ 選擇本鍵盤。
4. 到任一輸入框，點注音鍵 → 候選列出現注音串 → 按「空格／選字」commit 進文字框；
   「⌫」可刪字。
   - **接上 libchewing 後**：候選列會出現真正的候選漢字，選字後 commit 漢字。

## 品質檢查

```bash
gradle ktlintCheck   # 格式
gradle detekt        # 靜態分析
gradle :app:testDebugUnitTest   # 單元測試
gradle :app:lintDebug           # Android Lint
```
