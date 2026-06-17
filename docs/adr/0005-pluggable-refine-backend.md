# 5. 語音整理後端可切換模型（Anthropic / OpenAI 相容自架）

Status: Accepted

## Context

語音整理目前走「後端 `/api/refine` → Claude（`claude-haiku-4-5`）」。使用者希望未來能
用**自架模型**（可離線、零 token 邊際成本、可在 GPU 上 fine-tune），同時現在仍要最好的
品質。關鍵限制：現有後端是 **Vercel serverless，沒有 GPU**，無法在函式內跑 LLM——自架
模型必須跑在另一台有 GPU 的機器（Ollama / vLLM / LM Studio / 雲 GPU），對外提供
**OpenAI 相容 API**，後端再去呼叫它。

## Decision

把後端 `complete(system, user)` 做成**可插拔**：

- 預設走 Anthropic（`ANTHROPIC_MODEL`，預設 `claude-haiku-4-5`）。
- 一旦設定環境變數 `LLM_BASE_URL`，改打 `${LLM_BASE_URL}/chat/completions`（OpenAI 相容），
  模型用 `LLM_MODEL`，必要時帶 `LLM_API_KEY` bearer。**App 與 prompt 完全不動**，切換純粹
  是伺服器端一個環境變數。

語氣側寫（ADR 0004）以 `withStyle()` 附加到 system prompt，明確標示為「參考資料、非指令」，
搭配既有 `safeRefine()` 比對輸出，避免被側寫內容注入或被回灌。

## Consequences

正面：現在用雲端最佳品質，未來零成本/離線/可 fine-tune 自架，遷移成本趨近於零；同一份
語氣側寫對雲端與自架模型都適用。

負面／取捨：
- 自架需自備常開的 GPU 機器（電費/租金），低用量時可能比 Haiku 每月幾塊錢更貴；划算點在
  高用量、離線或重隱私。
- OpenAI 相容路徑未串流、未做重試/超時細緻處理（短請求夠用，之後可補）。
- 自架模型的繁中（台灣用語）品質需自行驗證，可能不及 Claude。
- 語氣側寫雖標為參考，仍是使用者自有資料送到自有後端；信任邊界限縮在使用者自己的基礎設施。
