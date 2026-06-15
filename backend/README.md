# LazyTyper backend (Vercel)

A tiny serverless proxy so the **Anthropic API key never lives in the app**. The
Android app calls these endpoints with a shared `APP_TOKEN`; the backend calls Claude
with the server-held `ANTHROPIC_API_KEY`.

## Endpoints

| Method | Path | Body | Returns | Use |
|---|---|---|---|---|
| POST | `/api/refine` | `{ "text": "..." }` | `{ "text": "潤飾後文字" }` | AI 潤飾(語音/拼音草稿整理) |
| POST | `/api/pinyin` | `{ "pinyin": "jintian..." }` | `{ "text": "今天..." }` | 整句拼音 → 中文 |

Both require header `Authorization: Bearer <APP_TOKEN>`.

## Environment variables (set in Vercel project settings)

| Var | Required | Notes |
|---|---|---|
| `ANTHROPIC_API_KEY` | ✅ | 你的 Anthropic API key(console.anthropic.com) |
| `APP_TOKEN` | ✅ | 自訂一段隨機字串;App 與後端共用,防止被別人亂用 |
| `ANTHROPIC_MODEL` | ⬜ | 預設 `claude-haiku-4-5`(便宜、快)。要更高品質可設 `claude-opus-4-8` |

## Deploy

```bash
cd backend
npm install
npx vercel        # 首次會引導登入 + 建立專案
# 在 Vercel 專案設定加入上面三個環境變數,然後:
npx vercel --prod
```

部署後會得到一個網址(例如 `https://lazytyper-backend.vercel.app`)。把它和 `APP_TOKEN`
填進 App 設定即可(App 只需要這兩個,不需要 Anthropic key)。

## Cost

只有按「AI 潤飾」或「整句拼音」時才呼叫;每次約 100–300 token。用 Haiku 約 US$0.0003/次。
日常打字走本地引擎(免費),不經過這裡。
