// Groq cloud Whisper transcription. The GROQ_API_KEY lives only in the Vercel env,
// never in the app. Groq's whisper-large-v3-turbo is fast + cheap with strong Chinese.
const GROQ_URL = "https://api.groq.com/openai/v1/audio/transcriptions";
const GROQ_MODEL = process.env.GROQ_MODEL || "whisper-large-v3-turbo";

/** Transcribe raw audio bytes to text. Throws on missing key / non-2xx Groq response. */
export async function transcribe(audio: Buffer, mime: string): Promise<string> {
  const key = process.env.GROQ_API_KEY;
  if (!key) throw new Error("GROQ_API_KEY not set");

  const form = new FormData();
  const ext = mime.includes("mp4") || mime.includes("m4a") ? "m4a" : "ogg";
  // Slice to a plain ArrayBuffer — a valid BlobPart across TS lib versions (Uint8Array isn't).
  const bytes = audio.buffer.slice(audio.byteOffset, audio.byteOffset + audio.byteLength) as ArrayBuffer;
  form.append("file", new Blob([bytes], { type: mime }), `audio.${ext}`);
  form.append("model", GROQ_MODEL);
  // No forced language by default: Whisper is multilingual, and pinning "zh" makes it render English
  // in 中英混講 as Chinese homophones. Leaving it unset lets Whisper handle code-switching; set
  // GROQ_LANGUAGE only if a single fixed language is ever wanted. (Simplified output is fine — the
  // app's refine step converts to Traditional.)
  const lang = process.env.GROQ_LANGUAGE;
  if (lang) form.append("language", lang);
  form.append("response_format", "json");
  form.append("temperature", "0");

  const res = await fetch(GROQ_URL, {
    method: "POST",
    headers: { Authorization: `Bearer ${key}` },
    body: form,
  });
  if (!res.ok) {
    const detail = await res.text();
    throw new Error(`groq ${res.status}: ${detail.slice(0, 200)}`);
  }
  const json = (await res.json()) as { text?: string };
  return (json.text || "").trim();
}
