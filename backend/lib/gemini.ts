// Gemini 3.5 Transcribe (public preview since 2026-08-26) as an alternative STT engine.
//
// Why it is worth a try over Whisper: it takes a CUSTOM VOCABULARY (up to 1000 phrases) that biases
// recognition toward names and jargon at the ASR stage, and it handles multi-language code-switching
// with several BCP-47 hints at once — the two things this keyboard keeps getting wrong (人名、醫療
// 術語、中英混講). Whisper on Groq can do neither: it takes one forced language or none.
//
// The request shape below is taken from @google/genai's own type declarations
// (GenerateContentConfig.audioTranscriptionConfig / AudioTranscriptionConfig), not from prose docs.
// The id uses a DOT, not hyphens. ListModels confirms the reachable set is
// `models/gemini-3.5-transcribe [generateContent,countTokens]` and
// `models/gemini-3.5-transcribe-live [bidiGenerateContent]` — the -live one is WebSocket-only
// and cannot be used from this request path.
const MODEL = process.env.GEMINI_STT_MODEL || "gemini-3.5-transcribe";

// VERBATIM (default) returns what was said and leaves the cleanup to the Claude refine step, so the
// two engines stay comparable in an A/B. SMART makes the model itself drop fillers/repetitions and
// apply formatting — that overlaps with REFINE_SYSTEM rules (1)(2)(5) and is the setting to try when
// the goal is dropping the refine round trip entirely.
const MODE = (process.env.GEMINI_STT_MODE || "VERBATIM").toUpperCase();

// BCP-47 hints, comma-separated (e.g. "zh-TW,en-US"). Empty = automatic detection, which is the
// default on purpose: forcing a single language is what breaks 中英混講 on the Whisper path, and
// Gemini detects per utterance. Pin only to test whether hints beat auto for this user's speech.
const LANGUAGES = (process.env.STT_LANGUAGES || "")
  .split(",")
  .map((s) => s.trim())
  .filter(Boolean);

/** The SDK accepts audio/m4a, not the audio/mp4 the app records with; everything else passes through. */
function normalizeMime(mime: string): string {
  if (mime.includes("mp4") || mime.includes("m4a")) return "audio/m4a";
  if (mime.includes("webm")) return "audio/webm";
  if (mime.includes("ogg")) return "audio/ogg";
  return mime;
}

/**
 * Transcribe raw audio bytes. [vocabulary] biases recognition toward those phrases (names, jargon);
 * pass an empty array for none. Throws on a missing key or an API error, exactly like the Groq path,
 * so /api/voice's existing fallback (return the raw transcript) still applies.
 */
export async function transcribe(audio: Buffer, mime: string, vocabulary: string[] = []): Promise<string> {
  // Both names are accepted: GOOGLE_API_KEY is what Google's own SDKs and docs use, GEMINI_API_KEY
  // is the other name people reach for. Requiring one exact spelling only buys a silent fallback
  // to the raw transcript, which is the failure mode that already cost this project a day.
  const apiKey = process.env.GEMINI_API_KEY || process.env.GOOGLE_API_KEY;
  if (!apiKey) throw new Error("GEMINI_API_KEY / GOOGLE_API_KEY not set");

  // Imported lazily so the Groq path pays nothing for this dependency at cold start — the warm-up
  // ping exists precisely because cold starts are visible to the user.
  const { GoogleGenAI, AudioTranscriptionConfigMode } = await import("@google/genai");
  const ai = new GoogleGenAI({ apiKey });
  const mode =
    MODE === "SMART" ? AudioTranscriptionConfigMode.SMART : AudioTranscriptionConfigMode.VERBATIM;

  const res = await ai.models.generateContent({
    model: MODEL,
    contents: [{ inlineData: { data: audio.toString("base64"), mimeType: normalizeMime(mime) } }],
    config: {
      audioTranscriptionConfig: {
        mode,
        ...(LANGUAGES.length ? { languageCodes: LANGUAGES } : {}),
        ...(vocabulary.length ? { customVocabulary: vocabulary.slice(0, MAX_VOCABULARY) } : {}),
      },
    },
  });

  // The transcript is NOT in response.text. It arrives as non-text parts of type
  // `audioTranscription` (Part.audioTranscription: Transcription, text inside), and response.text
  // concatenates only the TEXT parts — which are empty here. Reading it that way returned "" and
  // the endpoint then answered {text:"",raw:""}, so the keyboard committed nothing at all and the
  // utterance vanished with no error anywhere. Read the parts; keep response.text as a fallback in
  // case a future model version answers as plain text.
  const parts = res.candidates?.[0]?.content?.parts ?? [];
  const transcript = parts.map((p) => p.audioTranscription?.text ?? "").join("").trim();
  const out = (transcript || res.text || "").trim();
  // Empty here means the response shape changed again, not that the user was silent — throw so the
  // caller falls back to Whisper instead of silently swallowing the sentence a second time.
  if (!out) throw new Error(`gemini returned no transcript (parts=${parts.length})`);
  return out;
}

// Google's documented ceiling; they note smaller focused lists work better, so this is a hard cap,
// not a target.
const MAX_VOCABULARY = 1000;

/**
 * Ask the API which transcription models this key can actually reach, and what each one supports.
 *
 * The 404 for a bad model reads "not found for API version v1beta, OR is not supported for
 * generateContent" — one message for two very different causes (wrong id vs. wrong API surface),
 * and the error itself tells you to call ListModels. So call it, instead of guessing ids one
 * redeploy at a time. `supportedActions` is what separates the two: a model that is listed but
 * lacks generateContent needs a different call, not a different name.
 *
 * Never throws: this runs on a path that has already failed, and must not make it worse.
 */
export async function logTranscribeModels(): Promise<void> {
  try {
    const apiKey = process.env.GEMINI_API_KEY || process.env.GOOGLE_API_KEY;
    if (!apiKey) return;
    const { GoogleGenAI } = await import("@google/genai");
    const ai = new GoogleGenAI({ apiKey });
    const found: string[] = [];
    for await (const m of await ai.models.list()) {
      const name = m.name ?? "";
      if (name.includes("transcribe") || name.includes("audio")) {
        found.push(`${name} [${(m.supportedActions ?? []).join(",") || "no supportedActions"}]`);
      }
    }
    console.log(`[gemini] models matching transcribe/audio: ${found.length ? found.join(" | ") : "NONE"}`);
  } catch (e) {
    console.error("[gemini] ListModels failed:", e instanceof Error ? e.message : e);
  }
}
