/** Görüntüleme biçimleri. Tarih ve saatler Türkiye saatine göre gösterilir. */

const money = new Intl.NumberFormat("tr-TR", { style: "currency", currency: "TRY" });
const day = new Intl.DateTimeFormat("tr-TR", { day: "numeric", month: "long", year: "numeric", timeZone: "UTC" });
const shortDay = new Intl.DateTimeFormat("tr-TR", { day: "numeric", month: "short", timeZone: "UTC" });
const instant = new Intl.DateTimeFormat("tr-TR", {
  day: "numeric",
  month: "short",
  year: "numeric",
  hour: "2-digit",
  minute: "2-digit",
  timeZone: "Europe/Istanbul",
});

export function formatMoney(value: string | null | undefined): string {
  if (value === null || value === undefined || value === "") return "—";
  return money.format(Number(value));
}

/** YYYY-MM-DD */
export function formatDate(value: string | null | undefined): string {
  if (!value) return "—";
  return day.format(new Date(`${value}T00:00:00Z`));
}

export function formatShortDate(value: string | null | undefined): string {
  if (!value) return "—";
  return shortDay.format(new Date(`${value}T00:00:00Z`));
}

/** UTC ISO anı */
export function formatInstant(value: string | null | undefined): string {
  if (!value) return "—";
  return instant.format(new Date(value));
}

/** "1.10" → "%10 artış", "0.90" → "%10 indirim" */
export function formatMultiplier(value: string): string {
  const percent = Math.round((Number(value) - 1) * 1000) / 10;
  if (percent === 0) return "değişiklik yok";
  return percent > 0 ? `%${percent} artış` : `%${-percent} indirim`;
}

/** Türkiye saatine göre bugünün tarihi, YYYY-MM-DD */
export function todayInTurkey(): string {
  return new Intl.DateTimeFormat("en-CA", { timeZone: "Europe/Istanbul" }).format(new Date());
}

export function addDays(isoDate: string, days: number): string {
  const d = new Date(`${isoDate}T00:00:00Z`);
  d.setUTCDate(d.getUTCDate() + days);
  return d.toISOString().slice(0, 10);
}

export function nightsBetween(checkIn: string, checkOut: string): number {
  return Math.round((Date.parse(`${checkOut}T00:00:00Z`) - Date.parse(`${checkIn}T00:00:00Z`)) / 86_400_000);
}

export const STATUS_LABELS: Record<string, string> = {
  PENDING: "Ödeme bekliyor",
  CONFIRMED: "Onaylandı",
  CHECKED_IN: "Otelde",
  CHECKED_OUT: "Ayrıldı",
  CANCELLED: "İptal edildi",
  NO_SHOW: "Gelmedi",
};

export const ROLE_LABELS: Record<string, string> = {
  SUPER_ADMIN: "Süper admin",
  CHAIN_ADMIN: "Zincir admini",
  HOTEL_MANAGER: "Otel müdürü",
  RECEPTIONIST: "Resepsiyon",
  CUSTOMER: "Müşteri",
};

export const RULE_LABELS: Record<string, string> = {
  SEASON: "Sezon",
  OCCUPANCY: "Doluluk",
  EARLY_BOOKING: "Erken rezervasyon",
  LONG_STAY: "Uzun konaklama",
  LOYALTY: "Sadakat",
};

/** Kural eşiğinin anlamı. */
export const RULE_THRESHOLD: Record<string, string> = {
  OCCUPANCY: "doluluk %",
  EARLY_BOOKING: "gün önceden",
  LONG_STAY: "gece ve üzeri",
  LOYALTY: "tamamlanan konaklama",
};

export const MONTHS = [
  ["JANUARY", "Ocak"],
  ["FEBRUARY", "Şubat"],
  ["MARCH", "Mart"],
  ["APRIL", "Nisan"],
  ["MAY", "Mayıs"],
  ["JUNE", "Haziran"],
  ["JULY", "Temmuz"],
  ["AUGUST", "Ağustos"],
  ["SEPTEMBER", "Eylül"],
  ["OCTOBER", "Ekim"],
  ["NOVEMBER", "Kasım"],
  ["DECEMBER", "Aralık"],
] as const;

export const MONTH_LABELS: Record<string, string> = Object.fromEntries(MONTHS);

export const ROOM_STATUS_LABELS: Record<string, string> = {
  ACTIVE: "Kullanımda",
  OUT_OF_SERVICE: "Bakımda",
  PASSIVE: "Pasif",
};

export const PAYMENT_LABELS: Record<string, string> = {
  CHARGE: "Tahsilat",
  REFUND: "İade",
  SUCCEEDED: "Başarılı",
  DECLINED: "Reddedildi",
};
