import { NextResponse, type NextRequest } from "next/server";
import { refreshOnce } from "@/lib/auth/refresh";
import { URL_HEADER } from "@/lib/headers";
import {
  ACCESS_COOKIE,
  REFRESH_COOKIE,
  REFRESH_MARGIN_MS,
  accessTokenExpiry,
  sessionCookies,
} from "@/lib/auth/tokens";

/** Oturum gerektiren adresler. Asıl yetki kontrolü Java'dadır; bu yalnızca giriş sayfasına yönlendirir. */
const PROTECTED = [/^\/hesabim(\/|$)/, /^\/rezervasyon(\/|$)/, /^\/panel(\/|$)/];

/**
 * Oturum yenilemesi yalnızca burada yapılır: access token bitmek üzereyse sayfa üretilmeden önce bir kez
 * yenilenir. Yeni token hem yanıtın çerezlerine hem de bu isteğin Cookie başlığına yazılır; böylece aynı
 * istekte çalışan sayfa ve Server Action yeni token'ı görür.
 */
export async function proxy(request: NextRequest) {
  const { pathname, search } = request.nextUrl;
  const access = request.cookies.get(ACCESS_COOKIE)?.value;
  const refresh = request.cookies.get(REFRESH_COOKIE)?.value;
  const isProtected = PROTECTED.some((pattern) => pattern.test(pathname));

  const headers = new Headers(request.headers);
  headers.set(URL_HEADER, pathname + search);

  const expiry = accessTokenExpiry(access);
  const needsRefresh = refresh !== undefined && (expiry === null || expiry - Date.now() < REFRESH_MARGIN_MS);

  if (needsRefresh) {
    const outcome = await refreshOnce(refresh, request.headers.get("x-forwarded-for"));
    if (outcome.kind === "ok") {
      const fresh = sessionCookies(outcome.tokens);
      request.cookies.set(ACCESS_COOKIE, outcome.tokens.accessToken);
      request.cookies.set(REFRESH_COOKIE, outcome.tokens.refreshToken);
      headers.set("cookie", request.cookies.toString());
      const response = NextResponse.next({ request: { headers } });
      fresh.forEach((c) => response.cookies.set(c));
      return response;
    }
    if (outcome.kind === "rejected") {
      request.cookies.delete(ACCESS_COOKIE);
      request.cookies.delete(REFRESH_COOKIE);
      headers.set("cookie", request.cookies.toString());
      const response = isProtected ? toLogin(request) : NextResponse.next({ request: { headers } });
      response.cookies.delete(ACCESS_COOKIE);
      response.cookies.delete(REFRESH_COOKIE);
      return response;
    }
  }

  if (isProtected && access === undefined && refresh === undefined) {
    return toLogin(request);
  }
  return NextResponse.next({ request: { headers } });
}

function toLogin(request: NextRequest) {
  const url = new URL("/giris", request.url);
  url.searchParams.set("next", request.nextUrl.pathname + request.nextUrl.search);
  return NextResponse.redirect(url);
}

export const config = {
  // Statik dosyalar, görseller ve favicon hariç her istek.
  matcher: ["/((?!_next/static|_next/image|favicon.ico|.*\\.(?:png|jpg|jpeg|webp|svg|ico)$).*)"],
};
