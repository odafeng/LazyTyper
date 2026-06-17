# 4. 地端個人化學習（用字習慣 + 語氣側寫）

Status: Accepted

## Context

使用者希望輸入法「越用越聰明」，並能用自己過去的對話來校準。需求拆成兩條：

1. **打字候選**要跟著個人習慣走——常用詞、詞組搭配（黃→士峯）、被改錯時學更快。
2. **語音整理**（Deepgram → Claude refine）要照使用者的**語氣/用字**修正，
   尤其是同音錯字選字、語助詞與人名不被「改掉」。

限制：Android 沙箱讓輸入法**無法直接讀** LINE/WhatsApp 等 App 的對話；地端不可能
fine-tune LLM；隱私上不希望把原始對話往外送。

## Decision

全部在**地端**完成，分兩層、共用同一份匯入文字：

- **學習層（`UserLexicon`）**：在既有「只加分」的 user unigram 之上，加
  (1) user **bigram**（前詞→後詞）、(2) 依選字位置加權（越往後翻代表引擎越錯，學越重）、
  (3) **時間衰減**（每 N 次事件把所有計數 ×0.9，舊習慣淡出）。語音提交與匯入文字都用
  `PinyinDictionary.segmentHanziSentences`（以 corpus unigram 詞表做正向最大匹配）斷詞後
  批次灌入。
- **語氣側寫（`StyleProfile`）**：地端把匯入文字萃取成精簡描述（常用詞、語助詞、可能人名、
  emoji 習慣、風格、少量例句），存進 `AppConfig.voiceStyle`，隨每次 refine 送到使用者
  **自己的後端**注入 prompt（見 ADR 0005）。
- **匯入管道**：`LearnImportActivity` 接 `ACTION_SEND`/`ACTION_VIEW`（從聊天軟體匯出 .txt
  分享）或 SAF 檔案挑選；讀完即丟，不留原文。

## Consequences

正面：完全免費、離線、隱私（原始對話不出機）；打字與語音都個人化；hook 點沿用既有
only-boost 契約，不動核心排序。

負面／取捨：
- 學習層與執行中的 IME 進程各自持有一份 `UserLexicon`，匯入由另一進程寫檔，故加
  `reloadLearning()` 於 `onStartInputView` 重讀；極端情況下仍可能有罕見的寫入競態，
  以「下次聚焦重載」收斂，未上鎖。
- 斷詞用最大匹配 + 衰減為近似法，非精準語言模型；人名偵測為啟發式（姓氏字 + 非詞 +
  不以語助詞結尾），會漏少數情況。
- 語氣側寫每次 refine 多送數百字（token 成本略增、延遲微增）。
- 需要使用者**主動匯出並分享**聊天紀錄（Android 無法自動讀取）。
