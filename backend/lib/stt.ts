// Which speech-to-text engine /api/voice uses, and what vocabulary to bias it with.
//
// STT_ENGINE=groq (default, unchanged behaviour) | gemini. Kept as a server-side env var so the two
// can be A/B'd on the real phone without shipping an APK, and so a bad result is one variable away
// from being reverted.
import { transcribe as groqTranscribe } from "./groq";
import { vocabularyFor } from "./vocabulary";

export type SttEngine = "groq" | "gemini";

export function sttEngine(): SttEngine {
  // Case- and whitespace-insensitive: STT_ENGINE=GEMINI typed into a dashboard field must not
  // silently fall through to Groq.
  return (process.env.STT_ENGINE || "").trim().toLowerCase() === "gemini" ? "gemini" : "groq";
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
