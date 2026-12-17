"use server";

import { refresh } from "next/cache";
import { redirect } from "next/navigation";
import { api, call } from "@/lib/api/client";
import { clearSession } from "@/lib/auth/session";
import type { ActionState } from "@/lib/form";
import { parse, run } from "./run";

export async function updateProfile(_: ActionState, data: FormData): Promise<ActionState> {
  const input = parse("profile", data);
  if (!input.ok) return input.state;
  return run(async () => {
    await call((await api()).PATCH("/api/v1/me", { body: input.value }));
    refresh();
    return { ok: true, message: "Profiliniz güncellendi." };
  });
}

/** Şifre değişince Java bütün oturumları kapatır; kullanıcı yeni şifreyle yeniden giriş yapar. */
export async function changePassword(_: ActionState, data: FormData): Promise<ActionState> {
  const input = parse("password", data);
  if (!input.ok) return input.state;
  const { currentPassword, newPassword } = input.value;
  const result = await run(async () => {
    await call((await api()).POST("/api/v1/me/password", { body: { currentPassword, newPassword } }));
  });
  if (!result.ok) return result;
  await clearSession();
  redirect("/giris?sifre=degisti");
}
