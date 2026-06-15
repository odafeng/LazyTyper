import type { VercelRequest, VercelResponse } from "@vercel/node";
import { authorized, complete } from "../lib/claude";

const SYSTEM =
  "你是繁體中文文字潤飾助手。使用者給你的是一段草稿（可能來自語音轉寫或拼音斷句），" +
  "請整理成通順、標點正確的繁體中文，保留原意與語氣，修正口語贅字與錯字，加入合適的標點，" +
  "必要時可加入貼切的 emoji。只輸出整理後的文字，不要任何解釋或前後綴。";

export default async function handler(req: VercelRequest, res: VercelResponse) {
  if (req.method !== "POST") {
    res.status(405).json({ error: "method_not_allowed" });
    return;
  }
  if (!authorized(req)) {
    res.status(401).json({ error: "unauthorized" });
    return;
  }
  const text = (req.body?.text ?? "").toString();
  if (!text.trim()) {
    res.status(400).json({ error: "text_required" });
    return;
  }
  try {
    const out = await complete(SYSTEM, text);
    res.status(200).json({ text: out });
  } catch (e) {
    res.status(500).json({ error: e instanceof Error ? e.message : "error" });
  }
}
