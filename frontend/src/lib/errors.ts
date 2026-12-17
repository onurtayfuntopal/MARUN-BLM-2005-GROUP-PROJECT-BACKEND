/** Java API hata kodlarının Türkçe karşılıkları. Ham hata metni kullanıcıya gösterilmez. */
export const ERROR_MESSAGES: Record<string, string> = {
  VALIDATION_FAILED: "Girilen bilgileri kontrol edin.",
  INVALID_STATUS: "Bu işlem rezervasyonun veya kaydın şu anki durumunda yapılamaz.",
  HOLD_EXPIRED: "Ödeme süresi doldu; oda artık sizin için tutulmuyor. Yeniden arama yapın.",
  NOT_FOUND: "Aradığınız kayıt bulunamadı.",
  UNSUPPORTED_FILE: "Yalnızca JPEG, PNG veya WebP görsel yüklenebilir.",
  FILE_TOO_LARGE: "Görsel en fazla 5 MB olabilir.",
  MEDIA_LIMIT: "En fazla 10 görsel yüklenebilir.",
  UNAUTHENTICATED: "Oturumunuz sona erdi. Lütfen yeniden giriş yapın.",
  FORBIDDEN: "Bu işlem için yetkiniz yok.",
  TOO_MANY_ATTEMPTS: "Çok fazla hatalı giriş denemesi. 15 dakika sonra yeniden deneyin.",
  EMAIL_TAKEN: "Bu e-posta adresiyle kayıtlı bir hesap var.",
  LAST_SUPER_ADMIN: "Son aktif süper admin devre dışı bırakılamaz veya rolü alınamaz.",
  NO_ROOM_AVAILABLE: "Seçtiğiniz tarihlerde bu oda tipinde boş oda kalmadı.",
  PRICE_CHANGED: "Fiyat siz incelerken değişti. Güncel fiyatı kontrol edip yeniden deneyin.",
  PAYMENT_DECLINED: "Ödeme reddedildi. Rezervasyonunuz süre dolana kadar beklemede; yeniden deneyebilirsiniz.",
  PASSWORD_CHANGE_REQUIRED: "Devam etmeden önce geçici şifrenizi değiştirmelisiniz.",
  CONFLICT: "Kayıt başka bir işlemle çakıştı. Sayfayı yenileyip yeniden deneyin.",
  METHOD_NOT_ALLOWED: "Bu işlem desteklenmiyor.",
  REQUEST_FAILED: "İstek tamamlanamadı.",
  INTERNAL_ERROR: "Beklenmeyen bir hata oluştu. Lütfen daha sonra yeniden deneyin.",
  UNAVAILABLE: "Sunucuya şu anda ulaşılamıyor. Lütfen biraz sonra yeniden deneyin.",
};

/**
 * Bu kodlarda Java'nın açıklaması, kodun anlamını daraltan ve bizim yazdığımız Türkçe bir cümledir
 * (ör. "Giriş tarihi geçmişte olamaz"); mesajın sonuna eklenir.
 */
const DETAILED = new Set(["VALIDATION_FAILED", "INVALID_STATUS"]);

/** Form alanlarının Türkçe adları (Java'nın alan hatalarını göstermek için). */
const FIELD_LABELS: Record<string, string> = {
  email: "E-posta",
  password: "Şifre",
  currentPassword: "Mevcut şifre",
  newPassword: "Yeni şifre",
  fullName: "Ad soyad",
  phone: "Telefon",
  name: "Ad",
  city: "Şehir",
  address: "Adres",
  starRating: "Yıldız",
  checkIn: "Giriş tarihi",
  checkOut: "Çıkış tarihi",
  guests: "Kişi sayısı",
  basePrice: "Taban fiyat",
  capacity: "Kapasite",
  roomNumber: "Oda numarası",
  floor: "Kat",
  multiplier: "Çarpan",
  threshold: "Eşik",
  role: "Rol",
  scopeId: "Kapsam",
  description: "Açıklama",
};

export type FieldProblem = { field: string; message: string };

export function errorMessage(code: string | undefined, detail?: string | null): string {
  const base = (code && ERROR_MESSAGES[code]) || ERROR_MESSAGES.REQUEST_FAILED;
  if (code && DETAILED.has(code) && detail && !/^(Validation|Failed|Request)/i.test(detail)) {
    return `${base} ${detail}`;
  }
  return base;
}

export function fieldLabel(field: string): string {
  const last = field.split(".").pop() ?? field;
  return FIELD_LABELS[last] ?? last;
}
