import type { VercelRequest, VercelResponse } from "@vercel/node";
import { authorized, complete } from "../lib/claude";

const SYSTEM =
  "你是繁體中文拼音整句轉換器。使用者給你一串連續的漢語拼音（可能無空格、無聲調），" +
  "請依語意轉換成最合理的繁體中文句子，正確斷詞、加上標點。只輸出中文句子，不要拼音、不要解釋。" +
  "例如輸入 jintiantianqihenhao，輸出 今天天氣很好。";

export default async function handler(req: VercelRequest, res: VercelResponse) {
  if (req.method !== "POST") {
    res.status(405).json({ error: "method_not_allowed" });
    return;
  }
  if (!authorized(req)) {
    res.status(401).json({ error: "unauthorized" });
    return;
  }
  const pinyin = (req.body?.pinyin ?? "").toString();
  if (!pinyin.trim()) {
    res.status(400).json({ error: "pinyin_required" });
    return;
  }
  try {
    const out = await complete(SYSTEM, pinyin);
    res.status(200).json({ text: out });
  } catch (e) {
    res.status(500).json({ error: e instanceof Error ? e.message : "error" });
  }
}
