# 中文空格改為「一聲／斷字」＋ 中文手寫輸入

日期：2026-07-26
狀態：草案（待實作）

## 背景

LazyTyper 是一款 Android IME，UI 用 Jetpack Compose、中文轉換走無聲調比對（注音經 `BopomofoPinyin.bufferToPinyin` 轉成無聲調拼音餵給引擎；拼音走 `PinyinEngine` 的 Viterbi 整句解碼）。目前兩個問題：

1. **中文空格會直接送出頂端候選字**（`PinyinPanel.onSpace`、`ZhuyinPanel.onSpace`，見 `KeyboardScreen.kt`）。這違反台灣使用者的大千鍵盤肌肉記憶——注音的空格慣例是「一聲（陰平）」。
2. **沒有手寫輸入**。遇到不知道讀音的字時，使用者完全無法輸入。

本 spec 涵蓋兩個**彼此獨立**的功能，實作時分成兩個 commit。

## 目標

- **A.** 中文（注音／拼音）空格鍵不再送出，改為「一聲／斷字」語意；送出改由點候選字或 Enter。
- **B.** 新增中文手寫輸入，入口以**長按**掛在「切換注音／拼音」那顆鍵上；辨識用 ML Kit Digital Ink（離線、免費、繁中）。

## 非目標

- 不改變引擎的無聲調比對本質（聲調記號只作音節分隔用，不做同音字消歧）。
- 不為手寫做多字連寫辨識（一次辨識一個字）。
- 不改動 `PinyinDictionary`（1158 行）的解碼核心。
- 不新增雲端手寫 API。

---

## 功能 A — 中文空格改為「一聲／斷字」

### A1. 注音（純一聲鍵，顯示明確 `ˉ` 記號）

**`BopomofoPinyin`（`keymap/BopomofoPinyin.kt`）**
- 把一聲記號 `ˉ`（U+02C9 MODIFIER LETTER MACRON）加進 `tones`：
  `val tones = "ˉˊˇˋ˙".toList()`
- 效果：`isTone('ˉ')` 為 true；`bufferToPinyin` 的 flush 條件 `isTone(c) || c == ' '` 會把 `ˉ` 當音節分隔符（`' '` 仍保留為分隔符，向後相容）。
- 更新 `tones` 與相關 KDoc 文字（目前寫「四個聲調記號」→ 改為含一聲共五個）。

**`ZhuyinPanel.onSpace`（`ui/KeyboardScreen.kt`）**
```
onSpace = {
    when {
        bopomofo.isEmpty() -> onCommit(" ")                    // 空 buffer：插入實體空白
        BopomofoPinyin.isSymbol(bopomofo.last()) -> {          // 尾字是注音符號：補一聲
            bopomofo += 'ˉ'
            syncEngine()
        }
        // 尾字已是聲調/分隔符：忽略（不重複補、也不送出）
    }
    tick++
}
```
- **送出改由**：點候選字（`CandidateBar.onSelect`，現有邏輯不動）或 Enter（`ZhuyinPanel.onEnter` 現有邏輯已是「有 composing 就送頂端候選字」，不動）。
- 顯示：composing 呈現 `ㄓㄨㄥˉㄨㄣˊ`，一聲與其他聲調記號視覺一致。

### A2. 拼音（斷字不送出，保留多個替代候選）

**`PinyinEngine`（`engine/PinyinEngine.kt`）** — 新增 `'` 硬分隔符支援
- 新增 `fun pushSeparator()`：往 `buffer` 補一個 `'`（僅在 buffer 非空、尾字非 `'` 時）。
- `composing`：不變（直接回傳 buffer，會含 `'`，如 `xi'an`）。
- `candidates`：
  - buffer **不含 `'`** → 走現有路徑，完全不變。
  - buffer **含 `'`** → 以 `'` 切段：
    - 前 n−1 段各取最佳解（index 0）串成「鎖定前綴」。
    - 最後一段取完整候選列。
    - 最終候選 = `鎖定前綴 + 最後一段每個候選`（例：`xi'an` → 西安、西按、西岸…）。
- `selectCandidate(index)`：
  - buffer 含 `'` → 提交 `鎖定前綴 + 最後一段候選[index]`，清空 buffer，並沿用現有 `onWordCommitted` 學習回饋（以最後一段候選作為學習詞）。
  - 不含 `'` → 現有邏輯不變。
- `backspace()`：不變（刪最後一字，若是 `'` 自然移除分隔符）。

**`PinyinPanel.onSpace`（`ui/KeyboardScreen.kt`）**
```
onSpace = {
    if (engine.composing.isEmpty()) {
        onCommit(" ")                 // 空 buffer：插入實體空白
    } else {
        engine.pushSeparator()        // 非空：補 '，不送出（尾字已是 ' 則 pushSeparator 內部忽略）
    }
    tick++
}
```
- **送出改由**：點候選字或 Enter（`PinyinPanel.onEnter` 現有邏輯不動）。

### A 的資料流

注音：符號/聲調/一聲 → append 到 `bopomofo` → `syncEngine()`（reset + 逐字 pushKey）→ 引擎產生候選 → 點候選/Enter 送出。
拼音：字母 → `engine.pushKey`；空格 → `engine.pushSeparator`（補 `'`）→ 候選以段解碼 → 點候選/Enter 送出。

### A 的錯誤/邊界處理

- 注音：連按空格、或聲調後按空格 → 尾字非注音符號 → 忽略，不產生連續 `ˉ`。
- 拼音：`'` 開頭（空 buffer 按空格）→ 走 `onCommit(" ")`，不會產生 leading `'`；連按空格 → 尾字為 `'` → `pushSeparator` 忽略。
- 兩者 Enter 於空 buffer 時維持插入換行（現有行為）。

### A 的測試

- `BopomofoPinyinTest`：
  - `isTone('ˉ')` == true。
  - `bufferToPinyin("ㄓㄨㄥˉㄨㄣˊ")` == `"zhongwen"`。
  - `bufferToPinyin("ㄋㄧˇㄏㄠˇ")` 既有案例仍通過（回歸）。
- `PinyinEngineTest`（新增或擴充）：
  - 無 `'`：`xian` 候選與行為與改動前一致（回歸）。
  - 有 `'`：`xi'an` 的候選 index 0 為「西安」等，且保留最後一段多個替代候選；`selectCandidate` 回傳正確串接字串並清空 buffer。

---

## 功能 B — 中文手寫輸入（ML Kit Digital Ink）

### 入口

`ModeBar`（`ui/ModeBar.kt`）的中文 `Segment`：
- 短按：維持現有拼⇄注切換 / 從他模式恢復上次中文子模式。
- 長按：`combinedClickable(onClick=…, onLongClick=…)`，觸發新的 `onOpenHandwriting` callback。
- `ModeBar` 新增參數 `onOpenHandwriting: () -> Unit`；`KeyboardScreen` 綁到 `overlay = Overlay.HANDWRITING`。

### 面板

新增 `Overlay.HANDWRITING`（`ui/Overlay.kt` enum 加一項），沿用既有 overlay 機制：body 被面板取代、`OverlayHeader(title = "手寫")` 提供標題與返回。

`ui/HandwritingPanel.kt`（新檔）：
- **手寫區**：Compose `Canvas` + `Modifier.pointerInput`，用 `awaitPointerEventScope` / drag 手勢收集每一筆的 `(x, y, t)` 點（`t` 用 `android.os.SystemClock.elapsedRealtime()`），組成 ML Kit 的 `Ink.Stroke`；即時把筆跡畫在畫布上。
- **候選列**：複用 `CandidateBar`（`composing = ""`，`candidates = 辨識結果`），點選 → `onCommit(字)` → 清空畫布與筆跡、清空候選，接著寫下一字。
- **動作列**：複用 `PanelActionRow`（換行 / 空格 / ⌫ / ⌨返回），另加「清除」鈕清掉目前未提交的筆跡。
- **辨識時機**：最後一筆抬起後短暫 debounce（約 400–600ms）自動辨識；不另設「辨識」鈕（減少按鍵）。

### 辨識引擎

新 package `com.lazytyper.ime.handwriting`：
- `HandwritingRecognizer`（interface）
  - `val ready: StateFlow<ModelState>`（`ModelState = DOWNLOADING | READY | UNAVAILABLE`）
  - `suspend fun recognize(ink: Ink): List<String>`
- `MlKitHandwritingRecognizer`（impl）
  - 包 `com.google.mlkit:digital-ink-recognition`。
  - 模型：`DigitalInkRecognitionModelIdentifier` 取繁中（`zh-Hant`）；用 `RemoteModelManager` 檢查/下載；未就緒時面板顯示「模型下載中…」，就緒後才可辨識。
  - `recognize` 呼叫 `DigitalInkRecognizer.recognize(ink)`，取 `RecognitionResult.candidates` 的 `text`，回傳 top N（N≈8）。
  - 生命週期：recognizer 由 `LazyTyperService` 建立並注入（與現有引擎注入方式一致），面板透過參數取得。

### 依賴

- `gradle/libs.versions.toml`：新增
  `mlkit-digital-ink = { group = "com.google.mlkit", name = "digital-ink-recognition", version = "19.0.0" }`
  （**定案 19.0.0**：Android 15 的 16 KB ELF 對齊要求——18.1.0 的 `libdigitalink.so` LOAD 對齊只有
  `0x1000`（4 KB）會被相容性檢查擋下，19.0.0 是 `0x4000`（16 KB）。代價是 19.0.0 把公開類別重新打包到
  `com.google.mlkit.vision.digitalink.recognition.*`（`RecognitionResult`/`RecognitionCandidate` 則在
  `…digitalink.common.*`）。此 API 為 standalone，不需 Google Play Services 底座，與 `mlkit-genai-*` 同家族。）
- `app/build.gradle.kts`：`implementation(libs.mlkit.digital.ink)`。

### B 的資料流

長按中文鍵 → `overlay = HANDWRITING` → 畫布收筆跡 → debounce 後 `recognizer.recognize(ink)` → 候選列 → 點選 `onCommit(字)` → 清畫布、續寫。返回鍵回到原中文子模式。

### B 的錯誤/狀態處理

- 模型未下載：`ModelState.DOWNLOADING` → 面板顯示「模型下載中…」，畫布可畫但辨識暫不觸發（或觸發後提示尚未就緒）。
- 下載失敗 / 裝置不支援：`ModelState.UNAVAILABLE` → 顯示提示，面板仍可返回鍵盤。
- 無網路且模型未下載：同 UNAVAILABLE 提示（模型下載需網路，INTERNET 權限已具備）。
- 空筆跡辨識：直接略過（不呼叫 ML Kit）。

### B 的測試（誠實說明）

ML Kit Digital Ink 需 Android runtime + 模型，**無法純 JVM 單元測**。做法：
- 把可測的純 Kotlin 邏輯抽出單元測：筆跡點 → `Ink.Stroke` 的組裝、候選列表擷取/截斷（top N）、`ModelState` 狀態轉換。
- 於 `HandwritingRecognizer` interface 提供測試替身（fake），驗證面板在 `DOWNLOADING / READY / UNAVAILABLE` 各狀態的 UI 分支邏輯（可測的部分）。
- 實機辨識準確度以**手動整合測試**驗證，spec 明確記錄此限制。

---

## 影響檔案總覽

功能 A：
- `keymap/BopomofoPinyin.kt`（加 `ˉ` 進 tones、更新 KDoc）
- `engine/PinyinEngine.kt`（`pushSeparator` + `'` 切段候選/提交）
- `ui/KeyboardScreen.kt`（`ZhuyinPanel.onSpace`、`PinyinPanel.onSpace`）
- 測試：`BopomofoPinyinTest`、`PinyinEngineTest`

功能 B：
- `ui/Overlay.kt`（enum +HANDWRITING）
- `ui/ModeBar.kt`（長按 + `onOpenHandwriting`）
- `ui/KeyboardScreen.kt`（wire overlay + 面板呼叫）
- `ui/HandwritingPanel.kt`（新）
- `handwriting/HandwritingRecognizer.kt`、`handwriting/MlKitHandwritingRecognizer.kt`（新）
- `LazyTyperService.kt`（建立/注入 recognizer）
- `gradle/libs.versions.toml`、`app/build.gradle.kts`（依賴）
- 測試：`handwriting/` 純邏輯單元測

## 實作定案紀錄

- ML Kit digital-ink 版本：**19.0.0**（見上，16 KB ELF 對齊理由；import 走 `…digitalink.recognition.*`）。
- 繁中模型 identifier：優先 `zh-Hani-TW`（Han, Taiwan），fallback `zh-Hani`（Han Traditional）、`zh-Hani-HK`；取第一個 `fromLanguageTag` 可解析者。
- GMS `Task` 以自寫 `suspendCancellableCoroutine` 版 `.await()` 橋接，不新增 `kotlinx-coroutines-play-services`。
- 手寫筆跡省略時間戳（`Ink.Point.create(x, y)`，ML Kit 官方支援、準確度不受影響）。
- 辨識 debounce：**600ms**（`RECOGNIZE_DEBOUNCE_MS`，實機可再調）。
- recognizer 建構便宜、模型下載延後到面板首次開啟時 `prepare()`，未用手寫者零成本。
