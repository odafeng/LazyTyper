import * as OpenCC from "opencc-js";

// Deterministic Simplified -> Traditional (Taiwan) conversion. Applied to every model output so the
// keyboard ALWAYS commits Traditional Chinese, even if Whisper/Deepgram fed Simplified through and
// the LLM let some slip — the prompt asks for Traditional, this guarantees it.
const toTW = OpenCC.Converter({ from: "cn", to: "tw" });

/**
 * [protect] shields the user's own names from the "tw" target's VARIANT normalisation, which is a
 * separate job from 簡→繁 and one nobody asked for: it rewrites 峯→峰, so 黃士峯 came out 黃士峰 no
 * matter that the recogniser heard it right and the refine prompt was explicitly told to spell it
 * that way. Dropping to a plain Traditional target is not the fix — measured, it regresses 裡面→裏面,
 * 麵條→麪條, 群組→羣組, 為什麼→爲什麼, and flips this very name the other way. So keep the
 * normalisation and put the handful of known names back afterwards.
 *
 * Only terms the converter actually changes are restored, so an unaffected name costs nothing.
 */
export function toTraditional(text: string, protect: string[] = []): string {
  let out = toTW(text);
  for (const term of protect) {
    const converted = toTW(term);
    if (converted && converted !== term) out = out.split(converted).join(term);
  }
  return out;
}
