import "server-only";
import { cache } from "react";
import { redirect } from "next/navigation";
import { api, load } from "@/lib/api/client";
import { hasRole, isStaff, requireUser, staffScopes, type Profile } from "@/lib/auth/session";

export type PanelHotel = { id: string; name: string; chainId: string; chainName: string; active: boolean };
export type PanelChain = { id: string; name: string; active: boolean };

export type PanelContext = {
  user: Profile;
  superAdmin: boolean;
  /** Resepsiyon işlemleri yapılabilen oteller. */
  hotels: PanelHotel[];
  /** Yönetilen oteller (otel müdürü ve üstü). */
  managedHotelIds: Set<string>;
  /** Yönetilen zincirler (zincir admini ve süper admin). */
  chains: PanelChain[];
};

/** Panelin menüsü ve otel seçimi için kullanıcının kapsamı. Asıl yetki kontrolü Java'dadır. */
export const panelContext = cache(async (): Promise<PanelContext> => {
  const user = await requireUser();
  if (!isStaff(user)) redirect("/yetkisiz?kod=FORBIDDEN");
  if (user.mustChangePassword) redirect("/hesabim?sifre=gerekli");
  const scopes = staffScopes(user);
  const client = await api();

  const hotels = new Map<string, PanelHotel>();
  for (const h of scopes.hotels) {
    const grant = user.roles.find((g) => g.hotelId === h.id);
    hotels.set(h.id, { id: h.id, name: h.name, chainId: h.chainId, chainName: grant?.chainName ?? "", active: true });
  }
  const managedHotelIds = new Set(scopes.hotels.filter((h) => h.roles.includes("HOTEL_MANAGER")).map((h) => h.id));
  if (scopes.superAdmin || scopes.chains.length > 0 || managedHotelIds.size > 0) {
    for (const h of await load(client.GET("/api/v1/admin/hotels"))) {
      hotels.set(h.id, { id: h.id, name: h.name, chainId: h.chainId, chainName: h.chainName, active: h.active });
      managedHotelIds.add(h.id);
    }
  }

  let chains: PanelChain[] = [];
  if (scopes.superAdmin || scopes.chains.length > 0) {
    chains = (await load(client.GET("/api/v1/admin/chains"))).map((c) => ({ id: c.id, name: c.name, active: c.active }));
  }

  return {
    user,
    superAdmin: scopes.superAdmin,
    hotels: [...hotels.values()].sort((a, b) => a.chainName.localeCompare(b.chainName, "tr") || a.name.localeCompare(b.name, "tr")),
    managedHotelIds,
    chains,
  };
});

/** Adresteki ?otel= değeri; yoksa ilk otel. */
export function selectHotel(context: PanelContext, value: string | string[] | undefined): PanelHotel | null {
  const id = typeof value === "string" ? value : undefined;
  return context.hotels.find((h) => h.id === id) ?? context.hotels[0] ?? null;
}

export function canManageHotel(context: PanelContext, hotelId: string) {
  return context.managedHotelIds.has(hotelId);
}

export function isFrontDesk(context: PanelContext) {
  return context.hotels.length > 0 || hasRole(context.user, "SUPER_ADMIN");
}
