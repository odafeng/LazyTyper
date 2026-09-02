// Which speech-to-text engine /api/voice uses, and what vocabulary to bias it with.
//
// STT_ENGINE=groq (default, unchanged behaviour) | gemini. Kept as a server-side env var so the two
// can be A/B'd on the real phone without shipping an APK, and so a bad result is one variable away
// from being reverted.
import { transcribe as groqTranscribe } from "./groq";

export type SttEngine = "groq" | "gemini";

export function sttEngine(): SttEngine {
  // Case- and whitespace-insensitive: STT_ENGINE=GEMINI typed into a dashboard field must not
  // silently fall through to Groq.
  return (process.env.STT_ENGINE || "").trim().toLowerCase() === "gemini" ? "gemini" : "groq";
}

/** Extra phrases to bias recognition toward, from STT_VOCABULARY (comma or newline separated). */
function envVocabulary(): string[] {
  return (process.env.STT_VOCABULARY || "")
    .split(/[,\n、]/)
    .map((s) => s.trim())
    .filter(Boolean);
}

/**
 * The names the user's style profile already lists. StyleProfile.build writes them as
 * `- 常出現的人名/專名（聽錯時請更正為這些寫法）：李明泓、黃士峯` — exactly the words the refine step
 * is currently asked to REPAIR after the fact. Feeding them to the recogniser instead means it can
 * get them right the first time, with no app change: the profile already rides along every request.
 */
function profileNames(style: string): string[] {
  const line = style.split("\n").find((l) => l.startsWith("- 常出現的人名"));
  if (!line) return [];
  const after = line.slice(line.indexOf("：") + 1);
  return after.split("、").map((s) => s.trim()).filter(Boolean);
}

/** Phrases for custom-vocabulary biasing, de-duplicated. Only the Gemini engine uses these. */
export function vocabularyFor(style: string): string[] {
  return [...new Set([...envVocabulary(), ...profileNames(style)])];
}

/**
 * Transcribe with the configured engine. Both engines throw on failure, so /api/voice's fallback
 * behaviour is identical either way.
 */
export async function transcribeAudio(audio: Buffer, mime: string, style: string): Promise<string> {
  if (sttEngine() === "gemini") {
    try {
      const { transcribe } = await import("./gemini");
      return await transcribe(audio, mime, vocabularyFor(style));
    } catch (e) {
      // Gemini is the experimental engine; Whisper is the one that has been carrying this keyboard
      // for months. A failure here must not cost the user their sentence, so fall back — but say so
      // loudly, because an unexplained fallback is how the last outage stayed invisible for a day.
      console.error("[stt] gemini failed, falling back to groq:", e instanceof Error ? e.message : e);
      // A 404 here means either a wrong model id or a model that does not serve generateContent.
      // Ask the API which is which rather than burning a redeploy per guess.
      if (String(e).includes("404") || String(e).includes("NOT_FOUND")) {
        const { logTranscribeModels } = await import("./gemini");
        await logTranscribeModels();
      }
      return groqTranscribe(audio, mime);
    }
  }
  return groqTranscribe(audio, mime);
}
