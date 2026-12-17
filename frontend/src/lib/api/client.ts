import "server-only";
import { cache } from "react";
import { cookies, headers } from "next/headers";
import { notFound, redirect } from "next/navigation";
import createClient from "openapi-fetch";
import { ACCESS_COOKIE } from "@/lib/auth/tokens";
import { config } from "@/lib/config";
import { URL_HEADER } from "@/lib/headers";
import type { FieldProblem } from "@/lib/errors";
import type { components, paths } from "./schema";

export type Schemas = components["schemas"];

/** Java'nın problem+json yanıtından ayrıştırılan hata. */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    readonly detail: string | null,
    readonly fieldErrors: FieldProblem[] = [],
  ) {
    super(`${status} ${code}`);
    this.name = "ApiError";
  }
}

/**
 * Bu istek için Java API istemcisi: çerezdeki access token Bearer başlığına, istemcinin adresi
 * X-Forwarded-For başlığına konur (giriş denemesi sınırı için).
 */
export const api = cache(async () => {
  const cookieStore = await cookies();
  return clientFor(cookieStore.get(ACCESS_COOKIE)?.value);
});

/** Verilen token'la istemci; girişten hemen sonra, çerez bu isteğe henüz yansımamışken kullanılır. */
export async function clientFor(token: string | undefined) {
  const forwardedFor = (await headers()).get("x-forwarded-for");
  return createClient<paths>({
    baseUrl: config.apiOrigin,
    headers: {
      ...(token ? { authorization: `Bearer ${token}` } : {}),
      ...(forwardedFor ? { "x-forwarded-for": forwardedFor } : {}),
    },
    fetch: (request) => fetch(request, { cache: "no-store" }).catch(() => unavailable()),
  });
}

function unavailable(): Response {
  return new Response(JSON.stringify({ status: 503, code: "UNAVAILABLE" }), {
    status: 503,
    headers: { "content-type": "application/problem+json" },
  });
}

type FetchResult<T> = { data?: T; error?: unknown; response: Response };

/** İsteğin sonucunu döner; başarısızsa {@link ApiError} fırlatır. */
export async function call<T>(request: Promise<FetchResult<T>>): Promise<T> {
  const { data, error, response } = await request;
  if (response.ok) {
    return data as T;
  }
  const problem = (error ?? {}) as { code?: string; detail?: string; errors?: FieldProblem[] };
  throw new ApiError(response.status, problem.code ?? "REQUEST_FAILED", problem.detail ?? null, problem.errors ?? []);
}

/**
 * Sayfa verisi için: oturum yoksa giriş sayfasına, kayıt yoksa 404 sayfasına, yetki yoksa açıklayıcı
 * sayfaya gider.
 */
export async function load<T>(request: Promise<FetchResult<T>>): Promise<T> {
  try {
    return await call(request);
  } catch (error) {
    if (error instanceof ApiError) {
      if (error.status === 401) await toLogin();
      if (error.status === 404) notFound();
      if (error.code === "PASSWORD_CHANGE_REQUIRED") redirect("/hesabim?sifre=gerekli");
      if (error.status === 403) redirect(`/yetkisiz?kod=${encodeURIComponent(error.code)}`);
    }
    throw error;
  }
}

export async function toLogin(): Promise<never> {
  const here = (await headers()).get(URL_HEADER) ?? "/";
  redirect(`/giris?next=${encodeURIComponent(here)}`);
}
