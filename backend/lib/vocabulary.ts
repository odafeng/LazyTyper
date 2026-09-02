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

/** Phrases worth protecting / biasing toward, de-duplicated. */
export function vocabularyFor(style: string): string[] {
  return [...new Set([...envVocabulary(), ...profileNames(style)])];
}
