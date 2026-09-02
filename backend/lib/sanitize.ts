import { toTraditional } from "./zh";

// Strip whitespace + punctuation + symbols so the overlap check compares real content only.
const STRIP = /[\s\p{P}\p{S}]/gu;

/**
 * Returns the cleaned model output, but falls back to the (Traditional) original transcript when
 * the output looks like a CHAT REPLY instead of a cleanup. A genuine cleanup keeps most of the
 * original characters; a chatty / meta / "I am a text cleaner" response shares almost none. This
 * keeps such replies out of the user's text field even when they're short (the length check alone
 * can't catch those). Both sides are normalised to Traditional first so 簡↔繁 isn't counted as
 * "new" characters.
 *
 * Guards: (1) empty output -> original; (2) output far longer than input -> original;
 * (3) more than half the output's characters never appeared in the input -> original.
 */
export function safeRefine(rawInput: string, modelOutput: string, protect: string[] = []): string {
  const input = toTraditional(rawInput, protect);
  const output = toTraditional(modelOutput, protect);
  if (!output.trim()) return input;
  if (output.length > input.length * 2 + 20) return input;

  const inChars = new Set(input.replace(STRIP, ""));
  const outChars = output.replace(STRIP, "");
  if (outChars.length > 0) {
    let novel = 0;
    for (const ch of outChars) if (!inChars.has(ch)) novel++;
    if (novel / outChars.length > 0.5) return input;
  }
  return output;
}
