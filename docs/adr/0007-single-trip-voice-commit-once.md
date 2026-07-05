# 7. Single-round-trip voice pipeline, text committed exactly once

日期: 2026-07-05

## Status

Accepted（取代 [0006](0006-commit-raw-then-refine.md)）

## Context

ADR 0006 的「先上屏、後潤飾」把首字上屏壓到 ~1 秒，但使用者明確否決「字會變」的
體感（第二次否決——2026-06-17 已在 Deepgram 時代否決過一次），要求維持 Typeless 式
「放開按鍵 → 一次吐出乾淨全文」，同時盡量縮短等待。研究顯示 Typeless 本身也非邊講邊
上屏，而是把整段往返壓在 ~0.5–1 秒。舊流程慢的另一個主因是 app 在停止後打兩趟串行的
台灣↔美東 round trip：先 `/api/voice`（transcribeOnly）拿 raw，再 `/api/refine` 拿整理版。

## Decision

1. **一次上屏是硬性 UX 約束**：任何時候都不得先 commit raw 再替換。文字只在整理完成
   後 commit 一次（`commitVoiceResult`）。
2. **單趟合併**：app 把 `context`（游標前文）與 `style`（語氣側寫）連同音檔一起 POST
   `/api/voice`，後端在同一次 invocation 內做 Whisper → Claude（帶 `withStyle`/
   `withContext`，與 `/api/refine` 同邏輯），一次回 `{text, raw}`。app 端不再呼叫
   `/api/refine`。`raw` 供語音指令（`VoiceCommand`）判斷。
3. **後端韌性**：Claude 呼叫失敗時回 `{text: toTraditional(raw), raw}` 而非 500——
   逐字稿比潤飾珍貴，不能因 LLM 掛掉丟整句。
4. 保留 0006 的其餘優化：`/api/voice` GET 暖機、共用 OkHttp 連線池、prompt caching、
   callTimeout。
5. **相容性**：舊 app（帶 transcribeOnly）打新後端仍走 transcribe-only 分支；新 app 打
   舊後端也能動（舊後端忽略 context/style，回通用整理版），只是沒有個人化。

## Consequences

- 停止 → 上屏 ≈ 上傳 + Whisper + Claude + 單趟 RTT ≈ **1.5–2.5 秒**（原 2–4.5 秒）。
  文字只出現一次、乾淨。
- **負面**：等待仍比 Typeless 實測的 0.5–1 秒長。剩餘差距的下一步只剩兩條路：
  (a) 恢復串流 ASR（需先實測 Deepgram nova-3 multi 的中英混講品質），讓 Whisper/整理
  與說話重疊；(b) 換更快的整理模型（Groq LLM 已因標點品質被否決過，勿重提）。
- **負面**：整理失敗改回 200 + raw 後，app 端無法區分「整理成功」與「整理失敗退回
  raw」（皆為正常回應）；若日後要顯示提示，需在 response 加欄位。
- **負面**：新 app 對舊後端的個人化（人名修正、語氣）靜默失效，直到後端部署。
- 語音指令的判斷改在整理完成後才發生（多等整理時間），但指令多為短句、整理極快，
  實際影響小。
