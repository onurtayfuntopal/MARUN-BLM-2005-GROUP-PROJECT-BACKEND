import { defineConfig, devices } from "@playwright/test";

/**
 * Uçtan uca testler, bütün sistem Docker'da ayaktayken çalışır:
 *   docker compose --profile app up -d --build
 *   npm run e2e
 * Testler örnek verideki hesapları (dev profili) kullanır ve rastgele adlarla yeni kayıtlar oluşturur.
 */
export default defineConfig({
  testDir: "./e2e",
  // Testler aynı otelin odalarını ve aynı giriş sınırını paylaşır; sırayla çalışır.
  workers: 1,
  fullyParallel: false,
  forbidOnly: !!process.env.CI,
  retries: 0,
  timeout: 60_000,
  reporter: [["list"]],
  use: {
    baseURL: process.env.E2E_BASE_URL ?? "http://localhost:3000",
    locale: "tr-TR",
    timezoneId: "Europe/Istanbul",
    trace: "retain-on-failure",
  },
  projects: [{ name: "chromium", use: { ...devices["Desktop Chrome"] } }],
});
