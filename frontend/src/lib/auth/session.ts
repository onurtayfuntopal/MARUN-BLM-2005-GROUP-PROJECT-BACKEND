import "server-only";
import { cache } from "react";
import { cookies } from "next/headers";
import { ApiError, api, call, toLogin, type Schemas } from "@/lib/api/client";
import { ACCESS_COOKIE, REFRESH_COOKIE, sessionCookies, type Tokens } from "./tokens";

export type Profile = Schemas["AccountProfile"];
export type Grant = Schemas["RoleGrantView"];
export type Role = Grant["role"];

/** Giriş yapan kullanıcı ve rolleri; her istekte /me'den okunur. Oturum yoksa null. */
export const currentUser = cache(async (): Promise<Profile | null> => {
  const store = await cookies();
  if (!store.has(ACCESS_COOKIE)) return null;
  try {
    return await call((await api()).GET("/api/v1/me"));
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) return null;
    throw error;
  }
});

/** Oturum zorunlu sayfalar için. */
export async function requireUser(): Promise<Profile> {
  return (await currentUser()) ?? toLogin();
}

/** Yalnızca Server Action ve Route Handler'da çağrılabilir. */
export async function storeSession(tokens: Tokens) {
  const store = await cookies();
  sessionCookies(tokens).forEach((c) => store.set(c));
}

export async function clearSession() {
  const store = await cookies();
  store.delete(ACCESS_COOKIE);
  store.delete(REFRESH_COOKIE);
}

export async function refreshTokenFromCookie(): Promise<string | undefined> {
  return (await cookies()).get(REFRESH_COOKIE)?.value;
}

export const STAFF_ROLES: Role[] = ["SUPER_ADMIN", "CHAIN_ADMIN", "HOTEL_MANAGER", "RECEPTIONIST"];

export function hasRole(user: Profile | null, ...roles: Role[]): boolean {
  return !!user?.roles.some((g) => roles.includes(g.role));
}

export function isStaff(user: Profile | null): boolean {
  return hasRole(user, ...STAFF_ROLES);
}

/** Kullanıcının panelde görebileceği yerler: oteller, zincirler, yönetim. */
export function staffScopes(user: Profile) {
  const hotels = new Map<string, { id: string; name: string; chainId: string; roles: Role[] }>();
  const chains = new Map<string, { id: string; name: string }>();
  for (const g of user.roles) {
    if (g.hotelId) {
      const entry = hotels.get(g.hotelId) ?? {
        id: g.hotelId,
        name: g.hotelName ?? "Otel",
        chainId: g.chainId ?? "",
        roles: [],
      };
      entry.roles.push(g.role);
      hotels.set(g.hotelId, entry);
    } else if (g.chainId && g.role === "CHAIN_ADMIN") {
      chains.set(g.chainId, { id: g.chainId, name: g.chainName ?? "Zincir" });
    }
  }
  return {
    superAdmin: hasRole(user, "SUPER_ADMIN"),
    chains: [...chains.values()],
    hotels: [...hotels.values()],
  };
}
