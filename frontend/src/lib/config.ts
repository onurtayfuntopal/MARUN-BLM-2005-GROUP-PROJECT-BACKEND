import "server-only";

/** Yalnızca sunucuda okunan ayarlar. Tarayıcıya giden NEXT_PUBLIC_ değişkeni kullanılmaz. */
const apiBaseUrl = (process.env.API_BASE_URL ?? "http://localhost:8080/api/v1").replace(/\/$/, "");

export const config = {
  /** ör. http://backend:8080/api/v1 */
  apiBaseUrl,
  /** Üretilen tiplerdeki yollar /api/v1 ile başladığı için openapi-fetch kök adresi kullanır. */
  apiOrigin: apiBaseUrl.replace(/\/api\/v1$/, ""),
  cookieSecure:
    process.env.COOKIE_SECURE === undefined
      ? process.env.NODE_ENV === "production"
      : process.env.COOKIE_SECURE === "true",
};
