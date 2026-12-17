"use server";

import { redirect } from "next/navigation";
import { api, call, clientFor } from "@/lib/api/client";
import { clearSession, isStaff, refreshTokenFromCookie, storeSession } from "@/lib/auth/session";
import type { ActionState } from "@/lib/form";
import { parse, run } from "./run";

/** Yalnızca uygulama içi adreslere dönülür. */
function safeNext(value: FormDataEntryValue | null): string | null {
  const next = typeof value === "string" ? value : "";
  return next.startsWith("/") && !next.startsWith("//") && !next.startsWith("/\\") ? next : null;
}

export async function login(_: ActionState, data: FormData): Promise<ActionState> {
  const input = parse("login", data);
  if (!input.ok) return input.state;
  let target = "/";
  const result = await run(async () => {
    const tokens = await call((await api()).POST("/api/v1/auth/login", { body: input.value }));
    await storeSession(tokens);
    if (tokens.mustChangePassword) {
      target = "/hesabim?sifre=gerekli";
      return;
    }
    const me = await call((await clientFor(tokens.accessToken)).GET("/api/v1/me"));
    target = safeNext(data.get("next")) ?? (isStaff(me) ? "/panel" : "/");
  }, { credentials: true });
  if (!result.ok) return result;
  redirect(target);
}

export async function register(_: ActionState, data: FormData): Promise<ActionState> {
  const input = parse("register", data);
  if (!input.ok) return input.state;
  const { email, password, fullName, phone } = input.value;
  const result = await run(async () => {
    const client = await api();
    await call(client.POST("/api/v1/auth/register", { body: { email, password, fullName, phone } }));
    await storeSession(await call(client.POST("/api/v1/auth/login", { body: { email, password } })));
  }, { credentials: true });
  if (!result.ok) return result;
  redirect(safeNext(data.get("next")) ?? "/");
}

export async function logout(): Promise<void> {
  const refreshToken = await refreshTokenFromCookie();
  if (refreshToken) {
    // Backend'e ulaşılamasa bile çerezler silinir.
    await (await api()).POST("/api/v1/auth/logout", { body: { refreshToken } }).catch(() => undefined);
  }
  await clearSession();
  redirect("/");
}
