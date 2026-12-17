import "server-only";
import { createHash } from "node:crypto";
import { config } from "@/lib/config";
import type { Tokens } from "./tokens";

export type RefreshOutcome =
  | { kind: "ok"; tokens: Tokens }
  /** Refresh token geçersiz veya süresi dolmuş: oturum biter. */
  | { kind: "rejected" }
  /** Backend'e ulaşılamadı: çerezlere dokunulmaz. */
  | { kind: "unavailable" };

/**
 * Aynı refresh token'la gelen eşzamanlı veya art arda istekler tek bir yenileme sonucunu paylaşır. Backend,
 * kullanılmış bir refresh token tekrar gelirse kullanıcının bütün oturumlarını kapatır; tarayıcının paralel
 * istekleri (sayfa ve önceden yükleme) aynı eski çerezle gelebildiği için bu paylaşım gerekir.
 */
const SHARE_MS = 30_000;
const recent = new Map<string, { at: number; result: Promise<RefreshOutcome> }>();

export function refreshOnce(refreshToken: string, clientAddress: string | null): Promise<RefreshOutcome> {
  const now = Date.now();
  for (const [key, entry] of recent) {
    if (now - entry.at > SHARE_MS) recent.delete(key);
  }
  const key = createHash("sha256").update(refreshToken).digest("hex");
  const existing = recent.get(key);
  if (existing) return existing.result;
  const result = callRefresh(refreshToken, clientAddress);
  recent.set(key, { at: now, result });
  return result;
}

async function callRefresh(refreshToken: string, clientAddress: string | null): Promise<RefreshOutcome> {
  let response: Response;
  try {
    response = await fetch(`${config.apiBaseUrl}/auth/refresh`, {
      method: "POST",
      headers: {
        "content-type": "application/json",
        ...(clientAddress ? { "x-forwarded-for": clientAddress } : {}),
      },
      body: JSON.stringify({ refreshToken }),
      cache: "no-store",
    });
  } catch {
    return { kind: "unavailable" };
  }
  if (response.ok) {
    return { kind: "ok", tokens: (await response.json()) as Tokens };
  }
  return response.status >= 500 ? { kind: "unavailable" } : { kind: "rejected" };
}
