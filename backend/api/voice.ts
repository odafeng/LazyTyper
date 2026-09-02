import type { VercelRequest, VercelResponse } from "@vercel/node";
import { authorized, complete } from "../lib/claude";
import { sttEngine, transcribeAudio } from "../lib/stt";
import { vocabularyFor } from "../lib/vocabulary";
import { PUNCTUATION_REMINDER, REFINE_SYSTEM, withContext, withStyle, withVocabulary } from "../lib/prompts";
import { safeRefine } from "../lib/sanitize";
import { toTraditional } from "../lib/zh";

/**
 * Voice endpoint: base64 audio in -> STT (Whisper or Gemini) -> Claude cleanup -> text out.
 * Doing both steps server-side keeps it to a single round trip from the keyboard. The optional
 * context (text before the cursor) and style (the user's style profile) personalise the cleanup
 * exactly like /api/refine does; style falls back to the server-side USER_STYLE env var.
 *
 * Body: { "audio": "<base64>", "mime": "audio/mp4", "context"?: string, "style"?: string }
 * Resp: { "text": "<cleaned>", "raw": "<transcript>" }
 */
export default async function handler(req: VercelRequest, res: VercelResponse) {
  // Warm-up ping: the app GETs this when dictation starts so the function (and the TLS
  // connection) is already hot by the time the latency-sensitive audio upload arrives.
  // Returns immediately, no STT/Claude call.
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
  const b64 = (req.body?.audio ?? "").toString();
  const mime = (req.body?.mime ?? "audio/mp4").toString();
  if (!b64) {
    res.status(400).json({ error: "audio_required" });
    return;
  }
  const context = (req.body?.context ?? "").toString();
  // Read before transcribing: the Gemini engine biases recognition with the names this profile
  // lists, so it has to be known up front rather than only at refine time.
  const style = (req.body?.style ?? "").toString() || (process.env.USER_STYLE ?? "");
  // Names to keep intact through the Traditional conversion (see lib/zh.ts).
  const protect = vocabularyFor(style, req.body?.vocab);
  try {
    const raw = await transcribeAudio(Buffer.from(b64, "base64"), mime, protect);
    if (!raw.trim()) {
      res.status(200).json({ text: "", raw: "" });
      return;
    }
    // Transcribe-only (older app versions): return just the raw multilingual transcript and let
    // the app run its own refine pass.
    if (req.body?.transcribeOnly === true) {
      res.status(200).json({ text: raw, raw });
      return;
    }
    // Sizes only, never the text itself: a style profile is what most often overrides the
    // punctuation rule, so knowing whether one was attached is half the diagnosis.
    // vocab= is the count of names/jargon actually in play. It gates THREE things at once —
    // Gemini's recognition bias, the refine prompt's name correction, and the OpenCC variant
    // protection — so vocab=0 means all three are silently doing nothing, which looks exactly like
    // "the model just heard it wrong". Count only; the terms themselves are the user's own words.
    console.log(
      `[voice] stt=${sttEngine()} vocab=${protect.length} style=${style.length}ch ` +
        `context=${context.length}ch raw=${raw.length}ch`,
    );
    try {
      const system = REFINE_SYSTEM + withStyle(style) + withVocabulary(protect) + PUNCTUATION_REMINDER;
      const text = safeRefine(raw, await complete(system, withContext(raw, context)), protect);
      res.status(200).json({ text, raw });
    } catch (e) {
      // The transcript is worth more than the polish: if the LLM call fails, return the
      // (Traditional) raw text instead of failing the whole utterance. Log the reason —
      // this fallback is silent from the outside (still HTTP 200, just unpolished text),
      // so without a log line a broken key / model id looks exactly like a bad cleanup.
      console.error("[voice] refine failed, returning raw:", e instanceof Error ? e.message : e);
      res.status(200).json({ text: toTraditional(raw, protect), raw });
    }
  } catch (e) {
    // Transcription itself failed (the refine failure is caught above and still returns text).
    // Log it: a bare 500 tells the phone "語音辨識發生錯誤" and tells us nothing at all.
    console.error("[voice] transcription failed:", e instanceof Error ? e.stack || e.message : e);
    res.status(500).json({ error: e instanceof Error ? e.message : "error" });
  }
}
