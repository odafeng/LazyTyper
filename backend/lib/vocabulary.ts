// The user's own names and jargon, in one place: the same list biases Gemini's recognition AND
// protects those words from OpenCC's Taiwan-variant normalisation on the way out.

/** Extra phrases from STT_VOCABULARY (comma, newline or 、 separated). */
function envVocabulary(): string[] {
  return (process.env.STT_VOCABULARY || "")
    .split(/[,\n、]/)
    .map((s) => s.trim())
    .filter(Boolean);
}

/**
 * The names the user's style profile already lists. StyleProfile.build writes them as
 * `- 常出現的人名/專名（聽錯時請更正為這些寫法）：李明泓、黃士峯` — exactly the words the refine step
 * is asked to REPAIR after the fact. Feeding them to the recogniser instead means it can get them
 * right the first time, with no app change: the profile already rides along every request.
 */
function profileNames(style: string): string[] {
  const line = style.split("\n").find((l) => l.startsWith("- 常出現的人名"));
  if (!line) return [];
  const after = line.slice(line.indexOf("：") + 1);
  return after.split("、").map((s) => s.trim()).filter(Boolean);
}

/** Whatever the app sent along with the request (VoiceVocabulary.from(customWords) on the phone). */
function requestVocabulary(raw: unknown): string[] {
  const list = Array.isArray(raw) ? raw : typeof raw === "string" ? raw.split(/[,\n、]/) : [];
  return list.map((s) => String(s).trim()).filter(Boolean);
}

/**
 * Phrases worth protecting / biasing toward, de-duplicated.
 *
 * Three sources, in order of how well they age: what the phone sent (the custom words the user
 * maintains in Settings — the one list they already keep up to date), the STT_VOCABULARY env var
 * (server-side additions, and the only channel before an APK ships), and the names the style
 * profile happened to detect (absent whenever no surname-led token recurs in the corpus, which is
 * why it cannot be the only source).
 */
export function vocabularyFor(style: string, fromRequest: unknown = undefined): string[] {
  return [...new Set([...requestVocabulary(fromRequest), ...envVocabulary(), ...profileNames(style)])];
}
