import * as OpenCC from "opencc-js";

// Deterministic Simplified -> Traditional (Taiwan) conversion. Applied to every model output so the
// keyboard ALWAYS commits Traditional Chinese, even if Whisper/Deepgram fed Simplified through and
// the LLM let some slip — the prompt asks for Traditional, this guarantees it.
const toTW = OpenCC.Converter({ from: "cn", to: "tw" });

export function toTraditional(text: string): string {
  return toTW(text);
}
