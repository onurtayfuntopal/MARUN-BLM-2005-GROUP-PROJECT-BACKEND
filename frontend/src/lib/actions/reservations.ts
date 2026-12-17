"use server";

import { refresh } from "next/cache";
import { redirect } from "next/navigation";
import { api, call } from "@/lib/api/client";
import { formatMoney } from "@/lib/format";
import type { ActionState } from "@/lib/form";
import { parse, run } from "./run";

type Scenario = "SUCCESS" | "DECLINED";

function scenarioOf(data: FormData): Scenario {
  return data.get("scenario") === "DECLINED" ? "DECLINED" : "SUCCESS";
}

/** Müşteri kendisi için, personel bir misafir kaydı (guestId) için rezervasyon yapar. */
export async function createReservation(_: ActionState, data: FormData): Promise<ActionState> {
  const input = parse("reserve", data);
  if (!input.ok) return input.state;
  const { roomTypeId, checkIn, checkOut, guests, guestId, phone, expectedTotal } = input.value;
  let id = "";
  const result = await run(async () => {
    const reservation = await call(
      (await api()).POST("/api/v1/reservations", {
        body: { roomTypeId, checkIn, checkOut, guests, guestId, phone, expectedTotal: expectedTotal || undefined },
      }),
    );
    id = reservation.id;
  });
  if (!result.ok) return result;
  redirect(data.get("after") === "panel" ? `/panel/rezervasyonlar/${id}` : `/rezervasyon/${id}`);
}

/**
 * Simüle ödeme. Anahtar sayfa üretilirken oluşturulur: aynı formun tekrar gönderimi aynı sonucu alır,
 * sayfa yenilenince yeni bir deneme için yeni anahtar gelir.
 */
export async function pay(reservationId: string, idempotencyKey: string, _: ActionState, data: FormData) {
  return run(async () => {
    const result = await call(
      (await api()).POST("/api/v1/reservations/{id}/payments", {
        params: { path: { id: reservationId }, header: { "Idempotency-Key": idempotencyKey } },
        body: { scenario: scenarioOf(data) },
      }),
    );
    refresh();
    return { ok: true, message: `Ödeme alındı: ${formatMoney(result.payment.amount)}. Rezervasyonunuz onaylandı.` };
  }).then((state) => {
    // Reddedilen ödeme de kaydedilir; sayfadaki ödeme listesi güncellensin.
    if (!state.ok) refresh();
    return state;
  });
}

export async function cancelReservation(reservationId: string, _: ActionState, data: FormData) {
  const reason = String(data.get("reason") ?? "").trim() || undefined;
  return run(async () => {
    const result = await call(
      (await api()).POST("/api/v1/reservations/{id}/cancel", {
        params: { path: { id: reservationId } },
        body: { reason },
      }),
    );
    refresh();
    const status = result.reservation.status === "NO_SHOW" ? "Gelmedi olarak işaretlendi." : "Rezervasyon iptal edildi.";
    return { ok: true, message: `${status} Kesinti: ${formatMoney(result.fee)}, iade: ${formatMoney(result.refund)}.` };
  });
}

export async function changeStay(reservationId: string, idempotencyKey: string, _: ActionState, data: FormData) {
  const input = parse("change", data);
  if (!input.ok) return input.state;
  const roomTypeId = String(data.get("roomTypeId") ?? "") || undefined;
  return run(async () => {
    const result = await call(
      (await api()).PATCH("/api/v1/reservations/{id}", {
        params: { path: { id: reservationId }, header: { "Idempotency-Key": idempotencyKey } },
        body: { ...input.value, roomTypeId, scenario: scenarioOf(data) },
      }),
    );
    refresh();
    return { ok: true, message: `Rezervasyon güncellendi. Yeni toplam: ${formatMoney(result.total)}.` };
  });
}

export async function checkIn(reservationId: string) {
  return run(async () => {
    await call((await api()).POST("/api/v1/reservations/{id}/check-in", { params: { path: { id: reservationId } } }));
    refresh();
    return { ok: true, message: "Giriş yapıldı." };
  });
}

export async function checkOut(reservationId: string) {
  return run(async () => {
    await call((await api()).POST("/api/v1/reservations/{id}/check-out", { params: { path: { id: reservationId } } }));
    refresh();
    return { ok: true, message: "Çıkış yapıldı." };
  });
}

export async function markNoShow(reservationId: string) {
  return run(async () => {
    const result = await call(
      (await api()).POST("/api/v1/reservations/{id}/no-show", { params: { path: { id: reservationId } } }),
    );
    refresh();
    return { ok: true, message: `Gelmedi olarak işaretlendi. Kesinti: ${formatMoney(result.fee)}, iade: ${formatMoney(result.refund)}.` };
  });
}

export async function changeRoom(reservationId: string, _: ActionState, data: FormData) {
  const roomId = String(data.get("roomId") ?? "");
  if (!roomId) return { error: "Oda seçin." };
  return run(async () => {
    const result = await call(
      (await api()).POST("/api/v1/reservations/{id}/room", {
        params: { path: { id: reservationId } },
        body: { roomId },
      }),
    );
    refresh();
    return { ok: true, message: `Oda ${result.roomNumber ?? ""} olarak değiştirildi.` };
  });
}
