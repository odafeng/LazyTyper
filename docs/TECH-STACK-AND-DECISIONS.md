# LazyTyper — 技術棧與決策總覽

> 語音優先（Typeless 風）的 Android 繁體中文輸入法：拼音 / 注音 + 即時語音 + AI 整理。

---

## 1. 技術棧總覽

| 層 | 技術 |
|---|---|
| App / UI | Kotlin、Jetpack Compose（跑在 `InputMethodService` 裡）、minSdk 26 |
| 拼音引擎 | 純 Kotlin，無 NDK：句子級 Viterbi 解碼 + word bigram 語言模型 + 簡拼 + 候選自學習 + **模糊音/鍵位容錯** + **自訂捷徑** |
| 注音 | 標準大千（DaChen）佈局，共用同一個拼音引擎（注音→拼音 key），同樣吃到 bigram |
| 語音擷取 | `AudioRecord`（16 kHz mono PCM）→ WebSocket 串流 |
| 語音辨識 (ASR) | **Deepgram nova-2**（即時串流）＝目前主用；**Groq Whisper**（批次）＝備援 |
| AI 整理 | **Claude Haiku 4.5**（Anthropic SDK）去贅字 + 智慧標點 + **上下文感知**（讀游標前文） |
| 簡→繁 | 後端 **OpenCC**（`opencc-js`，cn→tw）決定性轉換 + **App 端字級即時轉換**（`s2t.txt`，取自 OpenCC STCharacters，整理失敗時的繁體 fallback） |
| 其他輸入 | **剪貼簿歷史**（空欄位時候選列顯示）、**語音編輯指令**（換行/刪掉最後一句/句號…） |
| 後端 | Vercel serverless（TypeScript），所有金鑰只在後端，region 釘 `iad1`（近 Anthropic）+ 暖機路徑 |
| 工程 | detekt + ktlint + JVM 單元測試 |

---

## 2. 詞庫與語料來源（開源）

| 用途 | 來源 | 授權 | 內容 |
|---|---|---|---|
| **拼音主詞庫**（拼音 key → 漢字 + 詞頻） | **libchewing（新酷音）`data/tsi.src`，tag v0.5.1** | **LGPL-2.1** | 注音→無聲調拼音 key 轉換重建，103,355 條（freq ≥ 5 過濾，約 1.8 MB）。台灣注音輸入法的事實標準詞庫。 |
| 多音字單字讀音（覆蓋層用） | **mozillazg/pinyin-data** | MIT | 補罕用單字音節 fallback。 |
| 覆蓋 / 微調層 | 自製 `pinyin_words_extra.txt`（1,924 條） | — | 台灣偏好排序、台灣常用詞（臺灣/臺語/還不錯/還不知道…）、多音字微調。 |
| **候選語境模型**（word bigram） | **OPUS OpenSubtitles v2018 `zh_tw`**（約 146 萬句口語語料） | 開放語料 | 自寫 Python pipeline 建模 → `pinyin_unigrams.txt`（39,453）+ `pinyin_bigrams.txt`（181,671）。 |
| 有效音節集 | `pinyin_syllables.txt`（425 個無聲調音節） | — | 供 Viterbi 切分。 |
| **個人化** | 使用者自己的選字紀錄 | — | 純 on-device（`UserLexicon`），不上傳。 |

> **bigram 建模流程**（`tools/bigram/build_bigrams.py`）：OpenSubtitles 繁中語料 → OpenCC `s2twp` 正規化 → **用自家字庫做最大機率 DP 斷詞**（務必正規化 `ln(freq)−ln(TOTAL)`，否則會碎成單字）→ 統計 unigram / bigram。

---

## 3. 模型清單（實際跑的模型）

| 環節 | 模型 / 服務 | 備註 |
|---|---|---|
| 語音辨識（主用） | **Deepgram `nova-2`**（streaming，`language=zh`） | 即時串流、邊講邊辨識 |
| 語音辨識（備援） | **Groq `whisper-large-v3-turbo`** | 批次（錄完才辨識），保留檔案未啟用 |
| AI 文字整理 | **Claude `claude-haiku-4-5`**（Anthropic Messages API） | 可用 `ANTHROPIC_MODEL` env 覆寫 |
| 簡→繁轉換 | **OpenCC**（`opencc-js`，規則式，非 ML） | 決定性保證繁體 |
| 拼音→漢字 | **不是 ML 模型** | 純 Kotlin Viterbi + bigram 統計解碼 |

**曾評估後放棄的模型：**
- Android `SpeechRecognizer`（Google）— 即時但不穩、無法控制標點。
- ML Kit GenAI **Gemini Nano**（地端）— 不支援繁體中文，會回傳截斷/亂碼，永久停用。
- **RIME / librime** 換引擎方案 — 品質上限最高但需 C++/NDK、APK 數十 MB，投報率不符，故不採用。

---

## 4. 關鍵決策（含理由與取捨）

1. **自製 Android IME（`InputMethodService`）**：從零做一支語音優先鍵盤，貼合自己習慣。
2. **Compose-in-IME**：把 ViewTree 的 lifecycle / viewModelStore / savedState owners 掛到 window decorView，否則 `AbstractComposeView` 會崩潰（ADR 0001）。
3. **拼音為主 + 注音可切換，輸出一律繁體**；minSdk 26。
4. **純 Kotlin Viterbi 引擎，不走 libchewing NDK**：libchewing 改 Rust，NDK 整合成本高，故自寫純 JVM 引擎（可單元測試）（ADR 0002）。
5. **詞庫採 libchewing v0.5.1 tsi.src（LGPL-2.1）**：系統性補齊台灣詞彙/正體異體字（裡/裏、臺/台、台語/臺灣）。取捨：LGPL 合規義務、APK 變大、捨棄 freq 1–4 低頻片語（ADR 0003）。
6. **簡拼 + 混合預測**：打首字母即組詞（`hbzd`→還不知道），混合預測排候選 0。
7. **語言模型選「加 bigram」而非換 RIME**：純 Kotlin、無 NDK、APK 只多 ~1 MB、貼合自家 UI、可自維護；以 ~20% 工程量拿 ~80% 品質提升。
8. **bigram 用 OpenSubtitles 口語語料 + PMI 加分（clamp 0–8、只升不降）**：接在 Viterbi、混合 beam、純首字母三處；修正「一點時間 ≠ 一點事件」這類語境排序。
9. **候選自學習（on-device `UserLexicon`）**：選過的詞自動往前排，純本機、不上傳。
10. **注音改標準大千佈局**：原本是字典順序，改成與 iOS/Gboard 一致的 QWERTY 鍵位。
11. **語音引擎迭代：Google → Groq Whisper → Deepgram**：最終選 Deepgram 串流（即時）。
12. **AI 整理永遠開啟、走雲端 Claude（無 toggle）**：Typeless 體驗；地端 Nano 不支援繁中故棄用。
13. **Deepgram 臨時 token 架構**：後端用 `/v1/auth/grant` 發 60 秒短效 token，App 直連 Deepgram，金鑰不進 App（後端那支 key 須 Owner/Admin 角色）。
14. **語音 UX**：一按就收音（音訊先緩衝、連線並行，開頭不漏字）；不顯示現場逐字稿；麥克風紅色閃爍當提示；開始錄音「嗶」聲跟手機鈴聲模式連動。
15. **智慧標點**：單一短句不加句末句號；兩句以上或整段一律補完整標點（句中，、：；／句末。？！），由 prompt 控制。
16. **OpenCC 強制繁體，但保護人名**：Claude 之後再過一道簡→繁，決定性保證輸出繁體。`tw` 目標同時會做異體字正規化(峯→峰)，會把使用者自己的名字改掉——這跟側寫要求「聽錯時更正為黃士峯」直接衝突。改用純 `t` 目標不行(實測會回歸 裡面→裏面、麵條→麪條、群組→羣組、為什麼→爲什麼)，故保留正規化，轉換後再把已知人名還原(`toTraditional(text, protect)`)。
17. **防 AI 反問**：強化 prompt（文字清理器人格）+ 字元重疊偵測（輸出若大多是原文沒有的新字 → 退回原始逐字稿），避免 Haiku 把逐字稿當成對話去回應。
18. **⌨ 切換鍵盤鍵**：頂部呼叫系統輸入法選單。
19. **後端 Vercel serverless（TypeScript）**：金鑰全在後端；端點 `/api/refine`、`/api/voice`、`/api/dg-token`、`/api/pinyin`。
20. **CI 把關**：detekt + ktlint + JVM 單元測試。

---

## 5. 後端端點

| 端點 | 功能 | 用到的金鑰（Vercel env） |
|---|---|---|
| `/api/refine` | 文字 → Claude 整理 + OpenCC 繁體 + 反問防護；接受 `context`（游標前文）；`GET` 為暖機路徑 | `ANTHROPIC_API_KEY`、`APP_TOKEN` |
| `/api/voice` | 音訊 → Groq Whisper → Claude 整理（備援路徑） | `GROQ_API_KEY`、`ANTHROPIC_API_KEY` |
| `/api/dg-token` | 發 Deepgram 短效 token | `DEEPGRAM_API_KEY` |
| `/api/pinyin` | （雲端拼音輔助） | `APP_TOKEN` |

---

## 6. 2026-06-17 迭代：輸入體驗強化 + 語音延遲調校

### 新增功能
21. **自訂捷徑詞庫**（`assets/pinyin_shortcuts.txt`）：精確 key → 指定詞排候選 0，每行 `key⇥詞`（同 key 可多行）。現有：`hsf→黃士峯`、`shif→士峯`、`sf→士峯`、`gr→高榮`。
22. **模糊拼音 + 鍵位容錯**：平翹舌（zh/z·ch/c·sh/s）、前後鼻音（in/ing·en/eng·an/ang）、qwerty 鄰鍵手誤（`shihian→時間`）。**刻意不開 n/l**（會讓候選太雜）。精確候選 0 永不被擠掉。
23. **剪貼簿歷史**（`ClipboardHistory`）：只在「空欄位、未打字」時於候選列顯示最近複製；一打字就消失。
24. **語音編輯指令**（`VoiceCommand`）：整句完全吻合「換行 / 刪掉最後一句 / 句號 / 全部刪掉…」時執行編輯而非打字。
25. **上下文感知潤飾**：開講前擷取游標前 200 字（`voiceContextBefore`），後端 `withContext` 包裝餵 Claude 對齊語氣；`safeRefine` 仍只比對逐字稿防回聲。
26. **App 端字級簡→繁**（`SimplifiedToTraditional` + `s2t.txt`）：整理失敗/未設後端時的繁體 fallback，不會掉字也不閃簡體。
27. **背景改不透明**：移除 panel 漸層的 `alpha=0.28`（半透明會眼花）。

### 語音流程最終定案（重要：經歷反覆實驗後的結論）
28. **辨識中不上屏、整理完才一次上屏**：曾實驗「邊講邊出字（即時 composing）」與「先上原始稿再背景換掉」，但使用者偏好「只出現一次、乾淨繁體」，故**收回**，回到無即時逐字稿（紅點當提示）。
29. **Deepgram 收尾（flush）不可拿掉**：曾試「停止當下直接用即時結果、不等 flush」省 ~0.8s，但會**截斷尾巴**（最後那段聲音還在傳到美國辨識）——已驗證並**回退**。寧可慢 0.8s 不要掉字。
30. **整理引擎留 Claude（不用 Groq）**：實測 Groq `llama-3.3-70b` 快 ~0.4s 但**長句不斷句/缺標點**；對輸入法品質有差，故維持 Claude Haiku。

### 延遲優化（保留、確實有效）
31. **HTTP 連線重用**：語音整理共用同一個 OkHttpClient，第二句起省掉跨國 TLS 握手。
32. **後端保溫**：一按麥克風就背景 `GET /api/refine` 喚醒函式，講完時已熱、免冷啟動。
33. **region 釘 `iad1`**：函式靠近 Anthropic，縮短「函式→Anthropic」那段（不是搬到離使用者近，因為函式要打美國的 Anthropic）。

### 量測到的延遲底線（乾淨繁體、不掉字前提）
- 停止 → 出字 ≈ **~2 秒**：Deepgram 收尾 ~0.8s + Claude 整理 ~1.2s（跨國來回 + 推理）。
- 這兩塊都是架構性下限；要再低只能犧牲品質（截斷或爛標點），使用者已選擇不犧牲。從最早的 ~4s（含冷啟動）壓到 ~2s。

---

## 7. 2026-09-01 迭代：符號輸入

34. **符號面板一律預設半形**：原本只有 EN 模式開在半形、中文模式開在全形，實際打字多半要 ASCII 符號，
    故所有模式（含注音／拼音）都改成開在「半形」；要全形按面板上的切換鍵一下即可（`PunctuationPanel`）。
35. **英文鍵盤 `/` 長按出 `:`**：冒號在網址與時間很常用但排不進功能列，沿用 ，→？ 的長按模式
    （`LongPressKey`，右上角小字提示 `:`）。

---

## 8. 2026-09-02 迭代：STT 引擎可切換

36. **STT 抽成 `lib/stt.ts`,用 `STT_ENGINE` 切換**：`groq`(預設,維持原行為) 或 `gemini`
    (Gemini 3.5 Transcribe,2026-08-26 public preview)。純環境變數切換,不必出新 APK,
    結果不好一個變數就退回去。
37. **選 Gemini 3.5 Transcribe 的理由不是 WER,是 custom vocabulary biasing**：可帶最多
    1000 個偏置詞,讓人名/醫療術語在「辨識階段」就聽對,而不是靠 Haiku 事後從同音字猜;
    且支援多個 BCP-47 語言提示,不像 Whisper 只能二選一(決策見 `lib/groq.ts` 不釘 `zh`
    的註解)。偏置詞來源:`STT_VOCABULARY` 環境變數 + 語氣側寫裡既有的「常出現的人名/專名」,
    後者不需要改 App。
38. **預設 `VERBATIM` 而非 `SMART`**：`SMART` 會讓模型自己去贅字並格式化,跟 `REFINE_SYSTEM`
    的 (1)(2)(5) 重疊。A/B 階段先不重複清理;要評估「拿掉 Claude 那趟往返」時再切 `SMART`。

39. **辨識詞表衍生自既有的自訂詞,不另外維護**：語音要「聽對專有名詞」需要一份詞表,
    但使用者不該為此維護第二份清單。改為從 `AppConfig.customWords`(設定頁的自訂詞,
    也吃 `seed_custom_words.txt`)取出「詞」欄位,隨每個請求送出(`VoiceVocabulary`)。
    使用者為了打得出「黃士峯」而加的那一筆,同時就宣告了正確寫法。
    刻意不含 `pinyin_shortcuts.txt`:那裡是然後/一下/為什麼這類一般詞,會稀釋偏置。
    後端 `vocabularyFor()` 合併三個來源:請求帶來的 + `STT_VOCABULARY` 環境變數 + 側寫人名;
    舊版 APK 不送 `vocab` 時自動退回後兩者。
