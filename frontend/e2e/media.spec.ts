import { expect, test } from "@playwright/test";
import { ACCOUNTS, acceptDialogs, login } from "./helpers";

/** 1x1 piksel PNG; Java türü dosya içeriğinden anlar. */
const PNG = Buffer.from(
  "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==",
  "base64",
);

test("otel müdürü görsel yükler ve siler; görsel olmayan dosya reddedilir", async ({ page }) => {
  acceptDialogs(page);
  await login(page, ACCOUNTS.taksimManager);
  await page.getByRole("navigation", { name: "Panel menüsü" }).getByRole("link", { name: "Lale Taksim" }).click();
  await page.getByRole("link", { name: "Görseller" }).click();

  const section = page.locator('[data-testid^="media-hotel-"]');
  const before = await section.locator("li").count();

  // Görsel olmayan dosya: 415, Türkçe mesaj
  await section.getByLabel("Otel görselleri için görsel").setInputFiles({ name: "not.png", mimeType: "image/png", buffer: Buffer.from("merhaba") });
  await section.getByRole("button", { name: "Yükle" }).click();
  await expect(section.getByRole("alert")).toContainText("Yalnızca JPEG, PNG veya WebP");

  await section.getByLabel("Otel görselleri için görsel").setInputFiles({ name: "kare.png", mimeType: "image/png", buffer: PNG });
  await section.getByRole("button", { name: "Yükle" }).click();
  await expect(section.getByRole("status")).toContainText("Görsel yüklendi");
  await expect(section.locator("li")).toHaveCount(before + 1);

  // Son yüklenen sonda; sil
  await section.locator("li").last().getByRole("button", { name: "Sil" }).click();
  await expect(section.locator("li")).toHaveCount(before);
});

test("yükleme ucu başka kaynaktan gelen isteği reddeder", async ({ page, request }) => {
  await login(page, ACCOUNTS.taksimManager);
  const cookies = (await page.context().cookies()).map((c) => `${c.name}=${c.value}`).join("; ");
  const response = await request.post("/api/media/hotel/00000000-0000-0000-0000-000000000000", {
    headers: { origin: "https://baska-site.example", cookie: cookies },
    multipart: { file: { name: "kare.png", mimeType: "image/png", buffer: PNG } },
  });
  expect(response.status()).toBe(403);
});
