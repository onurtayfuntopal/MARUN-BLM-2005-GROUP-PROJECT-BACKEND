"use server";

import { refresh } from "next/cache";
import { redirect } from "next/navigation";
import { api, call } from "@/lib/api/client";
import type { ActionState } from "@/lib/form";
import { parse, run } from "./run";

/** Kapıdan gelen misafir kaydı. Rezervasyon ekranından gelindiyse oraya misafir seçili döner. */
export async function createGuest(chainId: string, returnTo: string | null, _: ActionState, data: FormData) {
  const input = parse("guest", data);
  if (!input.ok) return input.state;
  let guestId = "";
  const result = await run(async () => {
    const guest = await call((await api()).POST("/api/v1/admin/guests", { body: { chainId, ...input.value } }));
    guestId = guest.id;
  });
  if (!result.ok) return result;
  if (returnTo) redirect(`${returnTo}${returnTo.includes("?") ? "&" : "?"}misafir=${guestId}`);
  redirect(`/panel/misafirler?eposta=${encodeURIComponent(input.value.email)}`);
}

export async function updateGuest(guestId: string, _: ActionState, data: FormData): Promise<ActionState> {
  const input = parse("guest", data);
  if (!input.ok) return input.state;
  return run(async () => {
    await call((await api()).PATCH("/api/v1/admin/guests/{id}", { params: { path: { id: guestId } }, body: input.value }));
    refresh();
    return { ok: true, message: "Misafir bilgileri güncellendi." };
  });
}

export async function linkGuestAccount(guestId: string, _: ActionState, data: FormData): Promise<ActionState> {
  const input = parse("linkAccount", data);
  if (!input.ok) return input.state;
  return run(async () => {
    await call(
      (await api()).POST("/api/v1/admin/guests/{id}/link-account", { params: { path: { id: guestId } }, body: input.value }),
    );
    refresh();
    return { ok: true, message: "Misafir kaydı müşteri hesabına bağlandı." };
  });
}
