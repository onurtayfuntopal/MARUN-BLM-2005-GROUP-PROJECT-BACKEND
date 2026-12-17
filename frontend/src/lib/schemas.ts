import { z } from "zod";

/**
 * Form şemaları. Aynı şema tarayıcıda (gönderimden önce) ve Next.js sunucusunda (Server Action'da) kullanılır.
 * Asıl doğrulama yine Java'dadır.
 */

const text = (label: string, max: number) =>
  z
    .string({ error: `${label} gerekli` })
    .trim()
    .min(1, { error: `${label} gerekli` })
    .max(max, { error: `${label} en fazla ${max} karakter olabilir` });

const optionalText = (label: string, max: number) =>
  z
    .string()
    .trim()
    .max(max, { error: `${label} en fazla ${max} karakter olabilir` })
    .optional()
    .transform((v) => (v ? v : undefined));

const email = z
  .string({ error: "E-posta gerekli" })
  .trim()
  .pipe(z.email({ error: "Geçerli bir e-posta adresi girin" }));

const newPassword = z
  .string({ error: "Şifre gerekli" })
  .min(8, { error: "Şifre en az 8 karakter olmalı" })
  .refine((v) => new TextEncoder().encode(v).length <= 72, { error: "Şifre çok uzun" });

const isoDate = (label: string) =>
  z.string({ error: `${label} gerekli` }).regex(/^\d{4}-\d{2}-\d{2}$/, { error: `${label} geçersiz` });

const count = (label: string, min: number, max: number) =>
  z.coerce
    .number({ error: `${label} sayı olmalı` })
    .int({ error: `${label} tam sayı olmalı` })
    .min(min, { error: `${label} en az ${min} olmalı` })
    .max(max, { error: `${label} en fazla ${max} olabilir` });

const amount = (label: string) =>
  z
    .string({ error: `${label} gerekli` })
    .trim()
    .transform((v) => v.replace(",", "."))
    .pipe(z.string().regex(/^\d+(\.\d{1,2})?$/, { error: `${label} geçerli bir tutar olmalı (ör. 1250.00)` }))
    .refine((v) => Number(v) > 0, { error: `${label} sıfırdan büyük olmalı` });

const multiplier = z
  .string({ error: "Çarpan gerekli" })
  .trim()
  .transform((v) => v.replace(",", "."))
  .pipe(z.string().regex(/^\d+(\.\d{1,4})?$/, { error: "Çarpan ondalık sayı olmalı (ör. 0.90)" }))
  .refine((v) => Number(v) > 0 && Number(v) <= 10, { error: "Çarpan 0 ile 10 arasında olmalı" });

const stayDates = z.object({ checkIn: isoDate("Giriş tarihi"), checkOut: isoDate("Çıkış tarihi") });

const stay = <T extends z.ZodRawShape>(shape: T) =>
  stayDates.extend(shape).refine((v) => (v as { checkOut: string; checkIn: string }).checkOut > (v as { checkIn: string }).checkIn, {
    error: "Çıkış tarihi girişten sonra olmalı",
    path: ["checkOut"],
  });

export const schemas = {
  login: z.object({ email, password: z.string().min(1, { error: "Şifre gerekli" }) }),
  register: z
    .object({
      email,
      password: newPassword,
      passwordRepeat: z.string(),
      fullName: text("Ad soyad", 150),
      phone: optionalText("Telefon", 30),
    })
    .refine((v) => v.password === v.passwordRepeat, { error: "Şifreler aynı değil", path: ["passwordRepeat"] }),
  profile: z.object({ fullName: text("Ad soyad", 150), phone: optionalText("Telefon", 30) }),
  password: z
    .object({
      currentPassword: z.string().min(1, { error: "Mevcut şifre gerekli" }),
      newPassword,
      newPasswordRepeat: z.string(),
    })
    .refine((v) => v.newPassword === v.newPasswordRepeat, {
      error: "Yeni şifreler aynı değil",
      path: ["newPasswordRepeat"],
    }),
  search: stay({ city: text("Şehir", 100), guests: count("Kişi sayısı", 1, 20) }),
  reserve: stay({
    roomTypeId: z.uuid(),
    guests: count("Kişi sayısı", 1, 20),
    expectedTotal: z.string().optional(),
    phone: optionalText("Telefon", 30),
    guestId: z.uuid().optional().or(z.literal("").transform(() => undefined)),
  }),
  change: stay({ guests: count("Kişi sayısı", 1, 20) }),
  guest: z.object({ fullName: text("Ad soyad", 150), email, phone: text("Telefon", 30) }),
  staff: z.object({
    email,
    fullName: text("Ad soyad", 150),
    phone: optionalText("Telefon", 30),
    role: z.enum(["SUPER_ADMIN", "CHAIN_ADMIN", "HOTEL_MANAGER", "RECEPTIONIST"], { error: "Rol seçin" }),
    scopeId: z.string().optional(),
  }),
  chain: z.object({ name: text("Zincir adı", 150) }),
  hotel: z.object({
    name: text("Otel adı", 150),
    city: text("Şehir", 100),
    address: text("Adres", 300),
    phone: optionalText("Telefon", 30),
    email: z
      .string()
      .trim()
      .optional()
      .transform((v) => (v ? v : undefined))
      .pipe(z.email({ error: "Geçerli bir e-posta adresi girin" }).optional()),
    starRating: count("Yıldız", 1, 5),
    checkInTime: z.string().optional().transform((v) => (v ? v : undefined)),
    checkOutTime: z.string().optional().transform((v) => (v ? v : undefined)),
  }),
  roomType: z.object({
    name: text("Oda tipi adı", 100),
    description: optionalText("Açıklama", 2000),
    basePrice: amount("Taban fiyat"),
    capacity: count("Kapasite", 1, 20),
  }),
  room: z.object({
    roomTypeId: z.uuid({ error: "Oda tipi seçin" }),
    roomNumber: text("Oda numarası", 10),
    floor: count("Kat", -5, 200),
  }),
  pricingRule: z
    .object({
      type: z.enum(["SEASON", "OCCUPANCY", "EARLY_BOOKING", "LONG_STAY", "LOYALTY"], { error: "Kural türü seçin" }),
      threshold: z.string().optional(),
      startMonth: z.string().optional(),
      endMonth: z.string().optional(),
      multiplier,
    })
    .refine((v) => v.type !== "SEASON" || (v.startMonth && v.endMonth), {
      error: "Sezon kuralı için başlangıç ve bitiş ayı seçin",
      path: ["startMonth"],
    })
    .refine((v) => v.type === "SEASON" || (v.threshold && /^\d+$/.test(v.threshold)), {
      error: "Bu kural türü için eşik (tam sayı) girin",
      path: ["threshold"],
    }),
  multiplier: z.object({ multiplier }),
  linkAccount: z.object({ email }),
} as const;

export type SchemaName = keyof typeof schemas;
export type SchemaOutput<N extends SchemaName> = z.output<(typeof schemas)[N]>;
