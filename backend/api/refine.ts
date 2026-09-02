import type { VercelRequest, VercelResponse } from "@vercel/node";
import { authorized, complete } from "../lib/claude";
import { PUNCTUATION_REMINDER, REFINE_SYSTEM as SYSTEM, withContext, withStyle, withVocabulary } from "../lib/prompts";
import { safeRefine } from "../lib/sanitize";
import { vocabularyFor } from "../lib/vocabulary";

export default async function handler(req: VercelRequest, res: VercelResponse) {
  // Warm-up ping: the app GETs this when dictation starts so the function is already hot by the
  // time the (latency-sensitive) refine POST arrives. Returns immediately, no Claude call.
  if (req.method === "GET") {
    res.status(200).json({ ok: true });
    return;
  }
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
  const context = (req.body?.context ?? "").toString();
  // The style profile may ride along the request (built on the phone) OR be held server-side as the
  // USER_STYLE env var (set once from an exported history, so personalisation needs no phone import).
  // A request-supplied profile wins; otherwise fall back to the server's.
  const style = (req.body?.style ?? "").toString() || (process.env.USER_STYLE ?? "");
  // Same list that biases recognition and guards the Traditional conversion (see lib/vocabulary.ts).
  const vocab = vocabularyFor(style, req.body?.vocab);
  try {
    // Context (text already before the cursor) is reference only; safeRefine still compares the
    // model output against `text` alone, so an echoed-context answer is rejected and we fall back.
    // The user's style profile is appended to the SYSTEM prompt (reference, not instructions).
    const system = SYSTEM + withStyle(style) + withVocabulary(vocab) + PUNCTUATION_REMINDER;
    const out = safeRefine(text, await complete(system, withContext(text, context)), vocab);
    res.status(200).json({ text: out });
  } catch (e) {
    res.status(500).json({ error: e instanceof Error ? e.message : "error" });
  }
}
