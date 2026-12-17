import { expect, test } from "@playwright/test";
import { ACCOUNTS, acceptDialogs, dayFromToday, login, logout, unique } from "./helpers";

test("resepsiyon kapıdan gelen misafire rezervasyon yapar, ödeme alır, giriş ve çıkış yapar", async ({ page }) => {
  acceptDialogs(page);
  await login(page, ACCOUNTS.taksimReception);
  await expect(page).toHaveURL(/\/panel$/);

  // Yeni misafir kaydı
  await page.getByRole("link", { name: "Yeni rezervasyon" }).click();
  const email = `${unique("kapi")}@test.example`;
  const guest = page.locator("form").filter({ hasText: "Kaydet ve seç" });
  await guest.getByLabel("Ad soyad").fill("Kapıdan Gelen Misafir");
  await guest.getByLabel("E-posta").fill(email);
  await guest.getByLabel("Telefon").fill("0555 222 33 44");
  await guest.getByRole("button", { name: "Kaydet ve seç" }).click();
  await expect(page.getByText("Misafir seçildi.")).toBeVisible();

  // Bugün giriş, yarın çıkış
  await page.getByLabel("Giriş").fill(dayFromToday(0));
  await page.getByLabel("Çıkış").fill(dayFromToday(1));
  await page.getByLabel("Kişi").fill("1");
  await page.getByRole("button", { name: "Müsaitliği göster" }).click();
  await page.getByRole("button", { name: /Rezervasyon yap/ }).first().click();
  await expect(page).toHaveURL(/\/panel\/rezervasyonlar\/[0-9a-f-]{36}$/);
  await expect(page.getByTestId("reservation-status")).toHaveText("Ödeme bekliyor");
  const code = (await page.getByTestId("reservation-code").textContent())!.trim();

  await page.getByTestId("payment-form").getByRole("button", { name: "Ödemeyi al" }).click();
  await expect(page.getByTestId("reservation-status")).toHaveText("Onaylandı");

  // Günlük listede gelecekler arasında; check-in
  await page.getByRole("link", { name: "Bugün" }).click();
  await expect(page.getByTestId("arrivals")).toContainText(code);
  await page.getByTestId(`check-in-${code}`).getByRole("button", { name: "Check-in" }).click();
  await expect(page.getByTestId("in-house")).toContainText(code);

  // Check-out
  await page.getByTestId("in-house").getByRole("link", { name: code }).click();
  await page.getByTestId(`check-out-${code}`).getByRole("button", { name: "Check-out" }).click();
  await expect(page.getByTestId("reservation-status")).toHaveText("Ayrıldı");

  // Misafir arama ve geçmiş
  await page.getByRole("link", { name: "Misafirler" }).click();
  await page.getByLabel("E-posta").first().fill(email);
  await page.getByRole("button", { name: "Ara" }).click();
  await page.getByRole("link", { name: "Rezervasyon geçmişi" }).click();
  await expect(page.getByRole("link", { name: code })).toBeVisible();
});

test("otel müdürü oda ekler, bakıma alır ve resepsiyon hesabı açar; yeni hesap şifresini değiştirir", async ({ page }) => {
  acceptDialogs(page);
  await login(page, ACCOUNTS.taksimManager);
  await page.getByRole("link", { name: "Lale Taksim" }).click();

  // Oda ekle, bakıma al, geri aç
  await page.getByRole("link", { name: "Odalar" }).click();
  const number = `T${Date.now().toString().slice(-5)}`;
  const add = page.locator("form").filter({ hasText: "Oda numarası" });
  await add.getByLabel("Oda numarası").fill(number);
  await add.getByLabel("Kat").fill("9");
  await add.getByRole("button", { name: "Ekle" }).click();
  const row = page.getByTestId("rooms").getByRole("row").filter({ hasText: number });
  await expect(row).toContainText("Kullanımda");
  await row.getByRole("button", { name: "Bakıma al" }).click();
  await expect(row).toContainText("Bakımda");
  await row.getByRole("button", { name: "Kullanıma aç" }).click();
  await expect(row).toContainText("Kullanımda");

  // Resepsiyon hesabı: geçici şifre bir kez gösterilir
  await page.getByRole("link", { name: "Personel" }).click();
  const email = `${unique("resepsiyon")}@test.example`;
  const form = page.getByTestId("staff-form");
  await form.getByLabel("Ad soyad").fill("Yeni Resepsiyon");
  await form.getByLabel("E-posta").fill(email);
  await form.getByRole("button", { name: "Hesap aç" }).click();
  const secret = await form.getByText(/Geçici şifre:/).textContent();
  const temporary = /Geçici şifre: (\S+)/.exec(secret ?? "")![1];
  await expect(page.getByTestId("staff-list")).toContainText(email);

  // Yeni hesap: önce şifre değiştirmeli
  await logout(page);
  await login(page, email, temporary);
  await expect(page).toHaveURL(/\/hesabim\?sifre=gerekli/);
  await page.goto("/panel");
  await expect(page).toHaveURL(/\/hesabim\?sifre=gerekli/);
  const password = page.getByTestId("password-form");
  await password.getByLabel("Mevcut şifre").fill(temporary);
  await password.getByLabel(/^Yeni şifre \*?$/).fill("Yeni.Sifre.2026");
  await password.getByLabel("Yeni şifre (tekrar)").fill("Yeni.Sifre.2026");
  await password.getByRole("button", { name: "Şifreyi değiştir" }).click();
  await expect(page).toHaveURL(/\/giris\?sifre=degisti/);
  await login(page, email, "Yeni.Sifre.2026");
  await expect(page).toHaveURL(/\/panel$/);
  await expect(page.getByRole("navigation", { name: "Panel menüsü" }).getByRole("link", { name: "Bugün" })).toBeVisible();
});

test("zincir admini fiyat kuralı ekler ve raporları görür", async ({ page }) => {
  acceptDialogs(page);
  await login(page, ACCOUNTS.laleAdmin);
  await page.getByRole("link", { name: "Lale Otelleri" }).click();
  await expect(page.getByTestId("chain-hotels")).toContainText("Lale Taksim");

  await page.getByRole("link", { name: "Fiyat kuralları" }).click();
  const threshold = String(100 + Math.floor(Math.random() * 800));
  const form = page.locator("form").filter({ hasText: "Kural ekle" });
  await form.getByLabel("Tür").selectOption("EARLY_BOOKING");
  await form.getByLabel("Çarpan").fill("0.97");
  await form.getByLabel("Eşik").fill(threshold);
  await form.getByRole("button", { name: "Kural ekle" }).click();
  await expect(form.getByRole("status")).toContainText("Fiyat kuralı eklendi");
  const rule = page.getByRole("row").filter({ hasText: `${threshold} gün önceden` });
  await expect(rule).toContainText("%3 indirim");
  await rule.getByRole("button", { name: "Pasifleştir" }).click();
  await expect(rule).toContainText("Pasif");

  await page.getByRole("link", { name: "Raporlar" }).click();
  await expect(page.getByTestId("occupancy")).toBeVisible();
});

test("süper admin zincir ve zincir admini oluşturur", async ({ page }) => {
  acceptDialogs(page);
  await login(page, ACCOUNTS.superAdmin);
  await page.getByRole("link", { name: "Yönetim" }).click();

  const name = unique("Deneme Zinciri");
  const chainForm = page.locator("form").filter({ hasText: "Zincir oluştur" });
  await chainForm.getByLabel("Zincir adı").fill(name);
  await chainForm.getByRole("button", { name: "Zincir oluştur" }).click();
  await expect(page.getByTestId("chains")).toContainText(name);

  const email = `${unique("zincir")}@test.example`;
  const staff = page.getByTestId("staff-form");
  await staff.getByLabel("Ad soyad").fill("Deneme Zincir Admini");
  await staff.getByLabel("E-posta").fill(email);
  await staff.getByLabel("Rol").selectOption("CHAIN_ADMIN");
  await staff.getByLabel("Kapsam").selectOption({ label: name });
  await staff.getByRole("button", { name: "Hesap aç" }).click();
  await expect(staff.getByText(/Geçici şifre:/)).toBeVisible();
  await expect(page.getByTestId("staff-list")).toContainText(email);

  // Zincirin sayfası ve fiyat kuralları (varsayılanlar kopyalandı)
  await page.getByTestId("chains").getByRole("link", { name }).click();
  await page.getByRole("link", { name: "Fiyat kuralları" }).click();
  await expect(page.getByText("Sezon").first()).toBeVisible();
});

