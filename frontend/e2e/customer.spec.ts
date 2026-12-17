import { expect, test } from "@playwright/test";
import { acceptDialogs, dayFromToday, unique } from "./helpers";

test("müşteri kayıt olur, arar, rezervasyon yapar, öder ve iptal eder", async ({ page, context }) => {
  acceptDialogs(page);
  const email = `${unique("musteri")}@test.example`;

  // Kayıt ve otomatik giriş
  await page.goto("/kayit");
  const register = page.getByTestId("register-form");
  await register.getByLabel("Ad soyad").fill("Deneme Müşteri");
  await register.getByLabel("E-posta").fill(email);
  await register.getByLabel("Telefon").fill("0555 111 22 33");
  await register.getByLabel(/^Şifre \*?$/).fill("Deneme.Sifre.1");
  await register.getByLabel("Şifre (tekrar)").fill("Deneme.Sifre.1");
  await register.getByRole("button", { name: "Hesap oluştur" }).click();
  await expect(page.getByRole("link", { name: "Deneme Müşteri" })).toBeVisible();

  // Token'lar HttpOnly çerezde: JavaScript okuyamaz.
  const cookies = await context.cookies();
  for (const name of ["marun_at", "marun_rt"]) {
    expect(cookies.find((c) => c.name === name)?.httpOnly).toBe(true);
  }
  expect(await page.evaluate(() => document.cookie)).not.toContain("marun_");

  // Arama → otel → fiyat dökümü
  await page.goto(`/oteller?sehir=istanbul&giris=${dayFromToday(30)}&cikis=${dayFromToday(33)}&kisi=2`);
  await expect(page.getByTestId("offers")).toBeVisible();
  await page.getByRole("link", { name: "Fiyat dökümü ve rezervasyon" }).first().click();
  const offer = page.locator('[data-testid^="offer-"]').first();
  await expect(offer.getByTestId("price-breakdown")).toBeVisible();
  await offer.getByRole("button", { name: "Rezervasyon yap" }).click();

  // Rezervasyon: ödeme bekliyor, geri sayım çalışıyor
  await expect(page).toHaveURL(/\/rezervasyon\//);
  await expect(page.getByTestId("reservation-status")).toHaveText("Ödeme bekliyor");
  await expect(page.getByTestId("countdown")).toHaveText(/1[45]:\d\d/);
  const code = (await page.getByTestId("reservation-code").textContent())!.trim();

  // Reddedilen ödeme: anlaşılır mesaj, rezervasyon beklemede
  const payment = page.getByTestId("payment-form");
  await payment.getByLabel("Reddedilen ödeme").check();
  await payment.getByRole("button", { name: "Ödemeyi tamamla" }).click();
  await expect(payment.getByRole("alert")).toContainText("Ödeme reddedildi");
  await expect(page.getByTestId("reservation-status")).toHaveText("Ödeme bekliyor");

  // Başarılı ödeme
  await page.getByTestId("payment-form").getByLabel("Başarılı ödeme").check();
  await page.getByTestId("payment-form").getByRole("button", { name: "Ödemeyi tamamla" }).click();
  await expect(page.getByTestId("reservation-status")).toHaveText("Onaylandı");
  await expect(page.getByTestId("payments")).toContainText("Reddedildi");
  await expect(page.getByTestId("payments")).toContainText("Başarılı");

  // Rezervasyonlarım
  await page.getByRole("link", { name: "Rezervasyonlarım" }).first().click();
  await expect(page.getByTestId("my-reservations")).toContainText(code);

  // İptal: girişe 48 saatten fazla var, tam iade
  await page.getByRole("link", { name: code }).click();
  await page.getByTestId("cancel-form").getByRole("button", { name: "Rezervasyonu iptal et" }).click();
  await expect(page.getByTestId("reservation-status")).toHaveText("İptal edildi");
  await expect(page.getByTestId("cancellation-note")).toContainText("ödenen net tutar ₺0,00");
  await expect(page.getByTestId("payments")).toContainText("İade");
});

test("giriş yapmadan rezervasyon için giriş sayfasına yönlendirir ve geri döner", async ({ page }) => {
  await page.goto(`/oteller?sehir=İzmir&giris=${dayFromToday(40)}&cikis=${dayFromToday(41)}&kisi=1`);
  await page.getByRole("link", { name: "Fiyat dökümü ve rezervasyon" }).first().click();
  await page.getByRole("link", { name: "Rezervasyon için giriş yapın" }).first().click();
  await expect(page).toHaveURL(/\/giris\?next=%2Foteller%2F/);
});
