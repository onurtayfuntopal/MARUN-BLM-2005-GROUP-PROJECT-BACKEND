# Gereksinim Dokümanı — Otel Zinciri ve Dinamik Rezervasyon Sistemi

## 1. Amaç
Birden fazla şubesi olan bir otel zincirinin odalarını, misafirlerini, rezervasyonlarını ve dinamik fiyatlandırmasını yöneten bir Java uygulaması.

## 2. Teknik Gereksinimler
- JDK 17 veya üzeri
- Harici kütüphane yok (yalnızca Java standart kütüphanesi)
- Kaynak dosyalar UTF-8
- Para değerleri `BigDecimal`, tarihler `LocalDate`

## 3. İşlevsel Gereksinimler

Durum: ✅ model katmanında hazır · ⬜ yapılacak

| No | Gereksinim | Sorumlu | Durum |
| --- | --- | --- | --- |
| FR-01 | Zincire otel, otele oda eklenebilir; aynı kimlik/numara tekrar eklenemez | Onur Tayfun Topal | ✅ |
| FR-02 | Oteller şehre göre aranabilir | Onur Tayfun Topal | ✅ |
| FR-03 | Müsaitlik tarih aralığına göre hesaplanır; iptal edilmiş rezervasyonlar sayılmaz | Onur Tayfun Topal | ✅ |
| FR-04 | Aynı oda çakışan tarihlerde iki kez rezerve edilemez | Onur Tayfun Topal | ✅ |
| FR-05 | Otel ve zincir doluluk oranı belirli bir gece için hesaplanır | Onur Tayfun Topal | ✅ |
| FR-06 | Durum geçişleri: Pending → Confirmed → CheckedIn → CheckedOut; iptal yalnızca Pending veya Confirmed iken | Onur Tayfun Topal | ✅ |
| FR-07 | Misafirin rezervasyon geçmişi görüntülenebilir | Onur Tayfun Topal | ✅ |
| FR-08 | Fiyat; sezon, doluluk, erken rezervasyon, konaklama süresi ve sadakate göre hesaplanır | Mehmet Ali Kayık | ⬜ |
| FR-09 | Şehir, tarih ve oda tipine göre müsait oda aranır | Koray Çiftçi | ⬜ |
| FR-10 | Rezervasyon oluşturma, güncelleme, iptal, check-in ve check-out servisleri | Koray Çiftçi | ⬜ |
| FR-11 | Misafir kaydı ve sorgulama | Koray Çiftçi | ⬜ |
| FR-12 | Veriler bellekte saklanır (dosyaya kayıt isteğe bağlı) | Koray Çiftçi | ⬜ |
| FR-13 | Konsol menüsü ve açılışta örnek veri | Onur Tayfun Topal | ⬜ |

## 4. Fiyatlandırma Kuralları (taslak, ekip onayı bekliyor)

Fiyat = taban fiyat × gece sayısı × geçerli çarpanlar

| Kural | Çarpan |
| --- | --- |
| Yaz sezonu (haziran–ağustos) | 1.30 |
| Doluluk %80 ve üzeri | 1.25 |
| 30 gün veya daha erken rezervasyon | 0.90 |
| 7 gece veya daha uzun konaklama | 0.92 |
| Sadık müşteri (tanımı belirlenecek) | 0.95 |

## 5. İşlevsel Olmayan Gereksinimler
- Katmanlı yapı: arayüz → kontrolcü → servis → veri; model diğer katmanlara bağımlı değildir.
- Geçersiz girdiler ve geçersiz işlemler anlamlı bir hata mesajıyla reddedilir.
- Fiyatlandırma, çakışan tarihler ve durum geçişleri test edilir; her üye kendi bölümünün testlerini yazar.
