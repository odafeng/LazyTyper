import Anthropic from "@anthropic-ai/sdk";
import type { VercelRequest } from "@vercel/node";

// Reads ANTHROPIC_API_KEY from the environment (set in Vercel, never in the app).
const client = new Anthropic();

// Default to the cheapest capable model for these short, latency-sensitive calls.
// Override with ANTHROPIC_MODEL (e.g. claude-opus-4-8) for higher quality.
const MODEL = process.env.ANTHROPIC_MODEL || "claude-haiku-4-5";

/** Shared-secret check: the app sends `Authorization: Bearer <APP_TOKEN>`. */
export function authorized(req: VercelRequest): boolean {
  const token = process.env.APP_TOKEN;
  if (!token) return false;
  return req.headers.authorization === `Bearer ${token}`;
}

/** One non-streaming Messages call; returns the concatenated text output. */
export async function complete(system: string, user: string): Promise<string> {
  const message = await client.messages.create({
    model: MODEL,
    max_tokens: 1024,
    system,
    messages: [{ role: "user", content: user }],
  });
  return message.content
    .filter((b): b is Anthropic.TextBlock => b.type === "text")
    .map((b) => b.text)
    .join("");
}
