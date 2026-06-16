import type { VercelRequest, VercelResponse } from "@vercel/node";
import { authorized } from "../lib/claude";

/**
 * Mints a short-lived Deepgram token so the app can open a streaming WebSocket directly to
 * Deepgram WITHOUT ever holding the real DEEPGRAM_API_KEY (which stays in the Vercel env).
 * The token only needs to be valid at connection time; the socket then stays open.
 *
 * Resp: { "access_token": "<jwt>", "expires_in": 60 }
 */
export default async function handler(req: VercelRequest, res: VercelResponse) {
  if (req.method !== "POST") {
    res.status(405).json({ error: "method_not_allowed" });
    return;
  }
  if (!authorized(req)) {
    res.status(401).json({ error: "unauthorized" });
    return;
  }
  const key = process.env.DEEPGRAM_API_KEY;
  if (!key) {
    res.status(500).json({ error: "deepgram_not_configured" });
    return;
  }
  try {
    const r = await fetch("https://api.deepgram.com/v1/auth/grant", {
      method: "POST",
      headers: { Authorization: `Token ${key}`, "Content-Type": "application/json" },
      body: JSON.stringify({ ttl_seconds: 60 }),
    });
    if (!r.ok) {
      res.status(502).json({ error: `grant_failed_${r.status}` });
      return;
    }
    const j = (await r.json()) as { access_token?: string; expires_in?: number };
    res.status(200).json({ access_token: j.access_token, expires_in: j.expires_in });
  } catch (e) {
    res.status(500).json({ error: e instanceof Error ? e.message : "error" });
  }
}
