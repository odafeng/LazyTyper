import type { VercelRequest, VercelResponse } from "@vercel/node";
import { authorized, complete } from "../lib/claude";
import { transcribe } from "../lib/groq";
import { REFINE_SYSTEM } from "../lib/prompts";
import { safeRefine } from "../lib/sanitize";

/**
 * Voice endpoint: base64 audio in -> Groq Whisper transcription -> Claude cleanup -> text out.
 * Doing both steps server-side keeps it to a single round trip from the keyboard.
 *
 * Body: { "audio": "<base64>", "mime": "audio/mp4" }
 * Resp: { "text": "<cleaned>", "raw": "<whisper transcript>" }
 */
export default async function handler(req: VercelRequest, res: VercelResponse) {
  // Warm-up ping: the app GETs this when dictation starts so the function (and the TLS
  // connection) is already hot by the time the latency-sensitive audio upload arrives.
  // Returns immediately, no Groq/Claude call.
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
  try {
    const raw = await transcribe(Buffer.from(b64, "base64"), mime);
    if (!raw.trim()) {
      res.status(200).json({ text: "", raw: "" });
      return;
    }
    // Transcribe-only: the app runs its own refine pass (with the user's style + cursor context),
    // so skip the server-side Claude cleanup and return just the raw multilingual transcript.
    if (req.body?.transcribeOnly === true) {
      res.status(200).json({ text: raw, raw });
      return;
    }
    const text = safeRefine(raw, await complete(REFINE_SYSTEM, raw));
    res.status(200).json({ text, raw });
  } catch (e) {
    res.status(500).json({ error: e instanceof Error ? e.message : "error" });
  }
}
