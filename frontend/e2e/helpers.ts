import { expect, type Page } from "@playwright/test";

/** Örnek verideki hesapların şifresi (yalnızca dev ortamı). */
export const SEED_PASSWORD = "Hotel.2026";

export const ACCOUNTS = {
  superAdmin: "admin@marun.test",
  laleAdmin: "lale.admin@marun.test",
  taksimManager: "taksim.mudur@marun.test",
  taksimReception: "taksim.resepsiyon@marun.test",
  customer: "musteri@marun.test",
} as const;

export function unique(prefix: string): string {
  return `${prefix}-${Date.now().toString(36)}${Math.random().toString(36).slice(2, 6)}`;
}

export async function login(page: Page, email: string, password = SEED_PASSWORD) {
  await page.goto("/giris");
  const form = page.getByTestId("login-form");
  await form.getByLabel("E-posta").fill(email);
  await form.getByLabel("Şifre").fill(password);
  await form.getByRole("button", { name: "Giriş yap" }).click();
  await expect(page).not.toHaveURL(/\/giris/);
}

export async function logout(page: Page) {
  await page.getByRole("button", { name: "Çıkış" }).click();
  await expect(page.getByRole("link", { name: "Giriş" })).toBeVisible();
}

/** YYYY-MM-DD, Türkiye saatine göre bugünden itibaren gün sayısı kadar sonra. */
export function dayFromToday(days: number): string {
  const today = new Intl.DateTimeFormat("en-CA", { timeZone: "Europe/Istanbul" }).format(new Date());
  const d = new Date(`${today}T00:00:00Z`);
  d.setUTCDate(d.getUTCDate() + days);
  return d.toISOString().slice(0, 10);
}

/** Pencere onay kutularını (confirm) kabul eder. */
export function acceptDialogs(page: Page) {
  page.on("dialog", (dialog) => dialog.accept());
}
