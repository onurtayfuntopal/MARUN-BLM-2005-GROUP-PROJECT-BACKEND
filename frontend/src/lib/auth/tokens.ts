import "server-only";
import { config } from "@/lib/config";

/** Oturum çerezleri. İkisi de HttpOnly: tarayıcıdaki JavaScript token'ları okuyamaz. */
export const ACCESS_COOKIE = "marun_at";
export const REFRESH_COOKIE = "marun_rt";

/** Access token'ın bitmesine bu kadar kala proxy onu yeniler. */
export const REFRESH_MARGIN_MS = 60_000;

export type Tokens = {
  accessToken: string;
  accessTokenExpiresAt: string;
  refreshToken: string;
  refreshTokenExpiresAt: string;
  mustChangePassword: boolean;
};

export type CookieSpec = {
  name: string;
  value: string;
  httpOnly: true;
  sameSite: "lax";
  secure: boolean;
  path: "/";
  expires: Date;
};

/** Çerez ömürleri token'larınkiyle aynı. */
export function sessionCookies(tokens: Tokens): CookieSpec[] {
  return [
    cookie(ACCESS_COOKIE, tokens.accessToken, new Date(tokens.accessTokenExpiresAt)),
    cookie(REFRESH_COOKIE, tokens.refreshToken, new Date(tokens.refreshTokenExpiresAt)),
  ];
}

function cookie(name: string, value: string, expires: Date): CookieSpec {
  return { name, value, httpOnly: true, sameSite: "lax", secure: config.cookieSecure, path: "/", expires };
}

/**
 * Access token'ın bitiş anı (ms). İmza burada doğrulanmaz; bu yalnızca yenileme zamanını seçmek içindir.
 * Token'ı Java her istekte doğrular.
 */
export function accessTokenExpiry(token: string | undefined): number | null {
  if (!token) return null;
  const payload = token.split(".")[1];
  if (!payload) return null;
  try {
    const json = JSON.parse(Buffer.from(payload, "base64url").toString("utf8")) as { exp?: unknown };
    return typeof json.exp === "number" ? json.exp * 1000 : null;
  } catch {
    return null;
  }
}
