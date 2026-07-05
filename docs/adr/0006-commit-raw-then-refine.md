# 6. Commit the raw transcript first, refine in place afterwards

日期: 2026-07-05

## Status

Superseded by [0007](0007-single-trip-voice-commit-once.md) — 實機前使用者即確認不要
「字會變」的兩段式上屏（第二次否決，第一次為 2026-06-17），改採單趟合併、一次上屏。

## Context

語音輸入的體感延遲遠輸給 Typeless。舊流程在使用者停止錄音後是一條全串行的可見等待：
上傳整段音檔 → Groq Whisper 轉錄 → 回到手機 → 再一趟 `/api/refine` → Claude 非串流整理完
整段 → 這時文字才第一次上屏，合計 2–4.5 秒，期間畫面沒有任何文字。其中 Claude 整理
（1–3 秒）整段疊在「首字上屏」之前，但地端簡轉繁的 raw 文字其實在 Whisper 回來的當下
就可用。另外 `/api/voice` 沒有暖機、音檔上傳用獨立的 OkHttpClient（不與已暖的連線池共
用），首句還要多付 serverless 冷啟動與 TLS 握手。

## Decision

1. **先上屏、後潤飾**：Whisper raw 一回來就立刻 `commitText`（經地端簡轉繁），Claude
   整理改為背景執行，完成後把剛 commit 的那段原地替換成整理版。替換的安全條件抽成純
   函式 `VoiceRefineSwap.shouldSwap`：只有游標前的文字仍恰好等於剛 commit 的原稿才替換
   （使用者已編輯／移動游標／換欄位就保留 raw），替換包在 `beginBatchEdit` 裡做成單一
   原子操作。
2. **暖機補齊**：`startListening` 同時 GET `/api/voice`（新增暖機分支）與 `/api/refine`。
3. **連線池共用**：`WhisperVoiceInput` 改為注入 IME 共用的 OkHttpClient（以 `newBuilder()`
   衍生較長的上傳 timeout，仍共用連線池），上傳不再付獨立握手。
4. **Prompt caching**：後端 Claude 呼叫的 system（清理規則＋語氣側寫）加
   `cache_control: ephemeral`，同一 session 的連續語句命中快取。
5. 兩個 client 補 `callTimeout`，弱網時放棄潤飾、保留 raw，不再長尾等待。

## Consequences

- 首字上屏從「停止後 2–4.5 秒」降到「停止後約 0.8–1.5 秒」（只等上傳＋Whisper）；
  潤飾在背景 1–2 秒後原地補上，體感接近 Typeless。
- **負面**：使用者會看到文字「先出現、隨後變化」——贅字消失、標點補上。這是刻意的
  trade-off（Typeless 亦同款行為），但對第一次看到的人可能像 glitch。
- **負面**：若使用者在潤飾完成前就編輯了文字，替換會被安全條件放棄，該句永遠停留在
  raw 版本（贅字、無標點）。這是「使用者編輯優先」的刻意選擇。
- **負面**：目標 app 會先後收到兩次文字事件（commit + 原子替換）；對逐鍵送出的特殊
  欄位（如某些終端機 app）可能出現重複輸入的邊緣行為，須實機留意。
- **負面**：refine 失敗時不再有「錯誤提示」的機會——raw 已上屏，靜默保留。可接受，
  因為舊行為的 fallback 也是 commit raw。
- Prompt caching 有 5 分鐘 TTL 與最低可快取長度；語氣側寫變動會使快取失效重寫（寫入
  加價 25%），但側寫極少變動。
