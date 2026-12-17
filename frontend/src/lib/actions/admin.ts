"use server";

import { refresh } from "next/cache";
import { redirect } from "next/navigation";
import { api, call } from "@/lib/api/client";
import { ROLE_LABELS } from "@/lib/format";
import type { ActionState } from "@/lib/form";
import { parse, run } from "./run";

const ok = (message: string): ActionState => ({ ok: true, message });

function ids(data: FormData, name: string): string[] {
  return data.getAll(name).filter((v): v is string => typeof v === "string" && v !== "");
}

// --- Zincirler ---

export async function createChain(_: ActionState, data: FormData): Promise<ActionState> {
  const input = parse("chain", data);
  if (!input.ok) return input.state;
  return run(async () => {
    await call((await api()).POST("/api/v1/admin/chains", { body: input.value }));
    refresh();
    return ok("Zincir oluşturuldu; varsayılan fiyat kuralları kopyalandı.");
  });
}

export async function renameChain(chainId: string, _: ActionState, data: FormData): Promise<ActionState> {
  const input = parse("chain", data);
  if (!input.ok) return input.state;
  return run(async () => {
    await call((await api()).PATCH("/api/v1/admin/chains/{id}", { params: { path: { id: chainId } }, body: input.value }));
    refresh();
    return ok("Zincir adı güncellendi.");
  });
}

export async function setChainActive(chainId: string, active: boolean): Promise<ActionState> {
  return run(async () => {
    await call((await api()).PATCH("/api/v1/admin/chains/{id}", { params: { path: { id: chainId } }, body: { active } }));
    refresh();
    return ok(active ? "Zincir etkinleştirildi." : "Zincir pasifleştirildi.");
  });
}

// --- Oteller ---

export async function createHotel(chainId: string, _: ActionState, data: FormData): Promise<ActionState> {
  const input = parse("hotel", data);
  if (!input.ok) return input.state;
  let id = "";
  const result = await run(async () => {
    id = (await call((await api()).POST("/api/v1/admin/hotels", { body: { chainId, ...input.value } }))).id;
  });
  if (!result.ok) return result;
  redirect(`/panel/oteller/${id}`);
}

export async function updateHotel(hotelId: string, _: ActionState, data: FormData): Promise<ActionState> {
  const input = parse("hotel", data);
  if (!input.ok) return input.state;
  return run(async () => {
    await call((await api()).PATCH("/api/v1/admin/hotels/{id}", { params: { path: { id: hotelId } }, body: input.value }));
    refresh();
    return ok("Otel bilgileri güncellendi.");
  });
}

export async function setHotelActive(hotelId: string, active: boolean): Promise<ActionState> {
  return run(async () => {
    await call((await api()).PATCH("/api/v1/admin/hotels/{id}", { params: { path: { id: hotelId } }, body: { active } }));
    refresh();
    return ok(active ? "Otel satışa açıldı." : "Otel pasifleştirildi.");
  });
}

// --- Oda tipleri ve odalar ---

export async function createRoomType(hotelId: string, _: ActionState, data: FormData): Promise<ActionState> {
  const input = parse("roomType", data);
  if (!input.ok) return input.state;
  return run(async () => {
    await call(
      (await api()).POST("/api/v1/admin/hotels/{id}/room-types", {
        params: { path: { id: hotelId } },
        body: { ...input.value, amenityIds: ids(data, "amenityIds") },
      }),
    );
    refresh();
    return ok("Oda tipi eklendi.");
  });
}

export async function updateRoomType(roomTypeId: string, _: ActionState, data: FormData): Promise<ActionState> {
  const input = parse("roomType", data);
  if (!input.ok) return input.state;
  return run(async () => {
    await call(
      (await api()).PATCH("/api/v1/admin/room-types/{id}", {
        params: { path: { id: roomTypeId } },
        body: { ...input.value, amenityIds: ids(data, "amenityIds") },
      }),
    );
    refresh();
    return ok("Oda tipi güncellendi. Yeni fiyat yalnızca yeni rezervasyonlara uygulanır.");
  });
}

export async function setRoomTypeActive(roomTypeId: string, active: boolean): Promise<ActionState> {
  return run(async () => {
    await call((await api()).PATCH("/api/v1/admin/room-types/{id}", { params: { path: { id: roomTypeId } }, body: { active } }));
    refresh();
    return ok(active ? "Oda tipi satışa açıldı." : "Oda tipi satıştan kaldırıldı.");
  });
}

export async function createRoom(hotelId: string, _: ActionState, data: FormData): Promise<ActionState> {
  const input = parse("room", data);
  if (!input.ok) return input.state;
  return run(async () => {
    await call((await api()).POST("/api/v1/admin/hotels/{id}/rooms", { params: { path: { id: hotelId } }, body: input.value }));
    refresh();
    return ok(`Oda ${input.value.roomNumber} eklendi.`);
  });
}

export async function setRoomStatus(roomId: string, status: "ACTIVE" | "OUT_OF_SERVICE"): Promise<ActionState> {
  return run(async () => {
    await call((await api()).POST("/api/v1/admin/rooms/{id}/status", { params: { path: { id: roomId } }, body: { status } }));
    refresh();
    return ok(status === "ACTIVE" ? "Oda kullanıma açıldı." : "Oda bakıma alındı.");
  });
}

export async function changeRoomType(roomId: string, _: ActionState, data: FormData): Promise<ActionState> {
  const roomTypeId = String(data.get("roomTypeId") ?? "");
  if (!roomTypeId) return { error: "Oda tipi seçin." };
  return run(async () => {
    await call((await api()).PATCH("/api/v1/admin/rooms/{id}", { params: { path: { id: roomId } }, body: { roomTypeId } }));
    refresh();
    return ok("Odanın tipi değiştirildi.");
  });
}

// --- Görseller (yükleme Route Handler ile) ---

export async function setCover(mediaId: string): Promise<ActionState> {
  return run(async () => {
    await call((await api()).PATCH("/api/v1/admin/media/{id}", { params: { path: { id: mediaId } }, body: { cover: true } }));
    refresh();
    return ok("Kapak görseli değişti.");
  });
}

export async function deleteMedia(mediaId: string): Promise<ActionState> {
  return run(async () => {
    await call((await api()).DELETE("/api/v1/admin/media/{id}", { params: { path: { id: mediaId } } }));
    refresh();
    return ok("Görsel silindi.");
  });
}

/** Görseli bir sıra öne veya arkaya alır; liste bütün görselleri içerir. */
export async function reorderMedia(
  owner: { kind: "hotel" | "roomType"; id: string },
  order: string[],
): Promise<ActionState> {
  return run(async () => {
    const client = await api();
    if (owner.kind === "hotel") {
      await call(client.PATCH("/api/v1/admin/hotels/{id}/media", { params: { path: { id: owner.id } }, body: { order } }));
    } else {
      await call(client.PATCH("/api/v1/admin/room-types/{id}/media", { params: { path: { id: owner.id } }, body: { order } }));
    }
    refresh();
    return ok("Sıralama güncellendi.");
  });
}

// --- Personel ---

/** Geçici şifre yalnızca bu yanıtta görünür; kişiye güvenli bir yoldan iletilir. */
export async function createStaff(scopeId: string | null, _: ActionState, data: FormData): Promise<ActionState> {
  const input = parse("staff", data);
  if (!input.ok) return input.state;
  const { email, fullName, phone, role } = input.value;
  return run(async () => {
    const account = await call(
      (await api()).POST("/api/v1/admin/users", {
        body: { email, fullName, phone, role, scopeId: role === "SUPER_ADMIN" ? undefined : (scopeId ?? input.value.scopeId) },
      }),
    );
    refresh();
    return {
      ok: true,
      message: `${ROLE_LABELS[role]} hesabı açıldı: ${account.email}.`,
      secret: `Geçici şifre: ${account.temporaryPassword} — yalnızca şimdi görünür; ilk girişte değiştirilmesi zorunludur.`,
    };
  });
}

export async function grantRole(userId: string, scopeId: string | null, _: ActionState, data: FormData): Promise<ActionState> {
  const role = String(data.get("role") ?? "") as "SUPER_ADMIN" | "CHAIN_ADMIN" | "HOTEL_MANAGER" | "RECEPTIONIST";
  if (!role) return { error: "Rol seçin." };
  return run(async () => {
    await call(
      (await api()).POST("/api/v1/admin/users/{id}/roles", {
        params: { path: { id: userId } },
        body: { role, scopeId: role === "SUPER_ADMIN" ? undefined : (scopeId ?? (String(data.get("scopeId") ?? "") || undefined)) },
      }),
    );
    refresh();
    return ok(`${ROLE_LABELS[role]} rolü verildi.`);
  });
}

export async function revokeRole(userId: string, assignmentId: string): Promise<ActionState> {
  return run(async () => {
    await call(
      (await api()).DELETE("/api/v1/admin/users/{id}/roles/{assignmentId}", { params: { path: { id: userId, assignmentId } } }),
    );
    refresh();
    return ok("Rol geri alındı.");
  });
}

export async function setUserActive(userId: string, active: boolean): Promise<ActionState> {
  return run(async () => {
    await call((await api()).PATCH("/api/v1/admin/users/{id}", { params: { path: { id: userId } }, body: { active } }));
    refresh();
    return ok(active ? "Hesap etkinleştirildi." : "Hesap devre dışı bırakıldı; oturumları kapandı.");
  });
}

// --- Fiyat kuralları ---

export async function createPricingRule(chainId: string, hotelId: string | null, _: ActionState, data: FormData): Promise<ActionState> {
  const input = parse("pricingRule", data);
  if (!input.ok) return input.state;
  const { type, threshold, startMonth, endMonth, multiplier } = input.value;
  type Month = "JANUARY" | "FEBRUARY" | "MARCH" | "APRIL" | "MAY" | "JUNE" | "JULY" | "AUGUST" | "SEPTEMBER" | "OCTOBER" | "NOVEMBER" | "DECEMBER";
  return run(async () => {
    await call(
      (await api()).POST("/api/v1/admin/pricing-rules", {
        body: {
          chainId,
          hotelId: hotelId ?? undefined,
          type,
          multiplier,
          ...(type === "SEASON"
            ? { startMonth: startMonth as Month, endMonth: endMonth as Month }
            : { threshold: Number(threshold) }),
        },
      }),
    );
    refresh();
    return ok("Fiyat kuralı eklendi. Mevcut rezervasyonların fiyatı değişmez.");
  });
}

export async function updateRuleMultiplier(ruleId: string, _: ActionState, data: FormData): Promise<ActionState> {
  const input = parse("multiplier", data);
  if (!input.ok) return input.state;
  return run(async () => {
    await call((await api()).PATCH("/api/v1/admin/pricing-rules/{id}", { params: { path: { id: ruleId } }, body: input.value }));
    refresh();
    return ok("Çarpan güncellendi.");
  });
}

export async function setRuleActive(ruleId: string, active: boolean): Promise<ActionState> {
  return run(async () => {
    await call((await api()).PATCH("/api/v1/admin/pricing-rules/{id}", { params: { path: { id: ruleId } }, body: { active } }));
    refresh();
    return ok(active ? "Kural etkinleştirildi." : "Kural pasifleştirildi.");
  });
}
