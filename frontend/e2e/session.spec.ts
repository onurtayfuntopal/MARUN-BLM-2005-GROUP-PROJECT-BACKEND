import { expect, test } from "@playwright/test";
import { ACCOUNTS, login } from "./helpers";

test("korumalı sayfa oturum yoksa giriş sayfasına yönlendirir", async ({ page }) => {
  await page.goto("/panel");
  await expect(page).toHaveURL(/\/giris\?next=%2Fpanel/);
  await page.goto("/hesabim");
  await expect(page).toHaveURL(/\/giris\?next=%2Fhesabim/);
});

test("access token süresi dolunca oturum fark edilmeden yenilenir", async ({ page, context }) => {
  await login(page, ACCOUNTS.customer);
  const before = (await context.cookies()).find((c) => c.name === "marun_rt")!.value;

  // Access token'ın süresinin dolmasını taklit et: yalnızca refresh token kalsın.
  await context.clearCookies({ name: "marun_at" });
  // Aynı eski refresh token'la eşzamanlı iki istek: tek bir yenileme paylaşılmalı, oturum kapanmamalı.
  const second = await context.newPage();
  await Promise.all([page.goto("/hesabim"), second.goto("/hesabim/rezervasyonlar")]);
  await expect(page.getByRole("heading", { name: "Hesabım" })).toBeVisible();
  await expect(second.getByRole("heading", { name: "Rezervasyonlarım" })).toBeVisible();

  const after = await context.cookies();
  expect(after.find((c) => c.name === "marun_at")).toBeDefined();
  expect(after.find((c) => c.name === "marun_rt")!.value).not.toBe(before);

  // Yeni token'larla oturum sürüyor.
  await page.goto("/hesabim");
  await expect(page.getByRole("heading", { name: "Hesabım" })).toBeVisible();
});

test("geçersiz refresh token oturumu kapatır ve giriş sayfasına yönlendirir", async ({ page, context }) => {
  await login(page, ACCOUNTS.customer);
  await context.clearCookies({ name: "marun_at" });
  await context.addCookies([{ name: "marun_rt", value: "gecersiz", url: page.url() }]);
  await page.goto("/hesabim");
  await expect(page).toHaveURL(/\/giris/);
  expect((await context.cookies()).some((c) => c.name.startsWith("marun_"))).toBe(false);
});

test("yetkisiz sayfa anlaşılır bir mesajla reddedilir", async ({ page }) => {
  await login(page, ACCOUNTS.customer);
  await page.goto("/panel");
  await expect(page.getByRole("heading", { name: "Bu sayfaya erişiminiz yok" })).toBeVisible();

  await login(page, ACCOUNTS.taksimReception);
  await page.goto("/panel/yonetim");
  await expect(page.getByRole("heading", { name: "Bu sayfaya erişiminiz yok" })).toBeVisible();
  // Kapsam dışı otel: bulunamadı.
  await page.goto("/panel/rezervasyonlar/00000000-0000-0000-0000-000000000000");
  await expect(page.getByRole("heading", { name: "Sayfa bulunamadı" })).toBeVisible();
});

test("hatalı giriş Türkçe mesaj gösterir", async ({ page }) => {
  await page.goto("/giris");
  const form = page.getByTestId("login-form");
  await form.getByLabel("E-posta").fill("yok@test.example");
  await form.getByLabel("Şifre").fill("yanlis");
  await form.getByRole("button", { name: "Giriş yap" }).click();
  await expect(form.getByRole("alert")).toContainText("E-posta veya şifre hatalı");
});
