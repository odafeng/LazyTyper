import Anthropic from "@anthropic-ai/sdk";
import type { VercelRequest } from "@vercel/node";

// Default to the cheapest capable model for these short, latency-sensitive calls.
// Override with ANTHROPIC_MODEL (e.g. claude-opus-4-8) for higher quality.
const ANTHROPIC_MODEL = process.env.ANTHROPIC_MODEL || "claude-haiku-4-5";

// Optional self-hosted / OpenAI-compatible brain (Ollama, vLLM, LM Studio, RunPod, …). When
// LLM_BASE_URL is set, refine calls go THERE instead of Anthropic — zero per-token cost, your own
// (optionally fine-tuned) model, and the app + prompts are unchanged. Switching is purely this
// server-side env var; LLM_API_KEY is sent as a bearer token only if present (Ollama needs none).
const LLM_BASE_URL = (process.env.LLM_BASE_URL || "").replace(/\/$/, "");
const LLM_MODEL = process.env.LLM_MODEL || "";
const LLM_API_KEY = process.env.LLM_API_KEY || "";

const anthropic = new Anthropic();

/** Shared-secret check: the app sends `Authorization: Bearer <APP_TOKEN>`. */
export function authorized(req: VercelRequest): boolean {
  const token = process.env.APP_TOKEN;
  if (!token) return false;
  return req.headers.authorization === `Bearer ${token}`;
}

/** One non-streaming completion; returns the concatenated text output. Routes to the self-hosted
 *  OpenAI-compatible endpoint when LLM_BASE_URL is configured, else to Anthropic. */
export async function complete(system: string, user: string): Promise<string> {
  // Which brain served this call. LLM_BASE_URL silently reroutes every refine away from Claude,
  // so a prompt change can look like it did nothing; this line makes the routing visible in the
  // Vercel logs. No user text is logged — engine and model id only.
  console.log(`[refine] engine=${LLM_BASE_URL ? `self-hosted model=${LLM_MODEL || "default"}` : `anthropic model=${ANTHROPIC_MODEL}`}`);
  return LLM_BASE_URL ? completeOpenAICompatible(system, user) : completeAnthropic(system, user);
}

async function completeAnthropic(system: string, user: string): Promise<string> {
  const message = await anthropic.messages.create({
    model: ANTHROPIC_MODEL,
    max_tokens: 1024,
    // Cache the stable prefix (cleanup rules + the user's style profile) across utterances: a
    // dictation session fires several refine calls well inside the 5-minute ephemeral TTL, so
    // repeat calls skip reprocessing ~1-2k input tokens (faster TTFT, ~90% cheaper input). A
    // prompt below the model's minimum cacheable size is silently uncached — no downside.
    system: [{ type: "text", text: system, cache_control: { type: "ephemeral" } }],
    messages: [{ role: "user", content: user }],
  });
  return message.content
    .filter((b): b is Anthropic.TextBlock => b.type === "text")
    .map((b) => b.text)
    .join("");
}

async function completeOpenAICompatible(system: string, user: string): Promise<string> {
  const res = await fetch(`${LLM_BASE_URL}/chat/completions`, {
    method: "POST",
    headers: {
      "content-type": "application/json",
      ...(LLM_API_KEY ? { authorization: `Bearer ${LLM_API_KEY}` } : {}),
    },
    body: JSON.stringify({
      model: LLM_MODEL || "default",
      max_tokens: 1024,
      messages: [
        { role: "system", content: system },
        { role: "user", content: user },
      ],
    }),
  });
  if (!res.ok) throw new Error(`llm_http_${res.status}`);
  const data = (await res.json()) as {
    choices?: { message?: { content?: string } }[];
  };
  return data.choices?.[0]?.message?.content ?? "";
}
