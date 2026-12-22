# Faz 5 — Business Katmanı

**Amaç:** Tüm iş akışlarının API olmadan, servis seviyesinde eksiksiz çalışması.
**Önkoşul:** [Faz 3](03-storage.md) ve [Faz 4](04-security.md)

## Servisler

| Servis | Sorumluluk |
| --- | --- |
| `ChainService`, `HotelService` | Zincir ve otel yönetimi, şehre göre arama |
| `RoomService` | Oda tipi, oda, özellik ve bakım durumu |
| `GuestService` | Misafir kaydı, arama, hesapla eşleştirme |
| `AvailabilityService` | Müsait oda tipleri ve fiyat teklifi |
| `PricingService` | Dinamik fiyat hesabı |
| `PricingRuleService` | Kural yönetimi |
| `ReservationService` | Rezervasyon yaşam döngüsü |
| `PaymentService` | Simüle ödeme ve iade |
| `ReportService` | Doluluk ve gelir raporu |

**Ortak kurallar:** Transaction servis metodunda başlar. Zaman `Clock` üzerinden okunur. Dışarıya entity değil sonuç nesnesi döner.

## 1. Dinamik Fiyatlandırma

`PricingRule` arayüzünün iki alt türü vardır:

| Alt tür | Uygulamalar | Uygulandığı yer |
| --- | --- | --- |
| `NightlyPricingRule` | Sezon, doluluk | Her gece ayrı |
| `StayPricingRule` | Erken rezervasyon, uzun konaklama, sadakat | Gecelerin toplamı, bu sırayla |

Yeni kural eklemek mevcut hesaplama kodunu değiştirmez.

### Varsayılan kurallar

Her yeni zincire kopyalanır, sonradan değiştirilebilir.

| Kural | Koşul | Çarpan |
| --- | --- | --- |
| Sezon | Haziran–Ağustos geceleri | 1.30 |
| Doluluk | O gece otel doluluğu ≥ %80 | 1.25 |
| Erken rezervasyon | Girişe ≥ 30 gün | 0.90 |
| Uzun konaklama | ≥ 7 gece | 0.92 |
| Sadakat | Aynı zincirde ≥ 3 tamamlanmış konaklama | 0.95 |

### Hesaplama

1. Her gece: `taban fiyat × sezon × doluluk`, kuruşa yuvarlanır (`HALF_UP`).
2. Gecelerin toplamı ara toplamdır.
3. Konaklama indirimleri sırayla uygulanır, her adım kuruşa yuvarlanır.
4. Geceler ve indirimler rezervasyonla birlikte saklanır.

- Aynı türden birden fazla eşik sağlanırsa en yüksek eşikli kural geçerlidir.
- Aynı otel veya zincirde çakışan sezon tanımlanamaz.
- Otelde bir türün aktif kuralı varsa, o tür için zincir kuralları kullanılmaz.
- Doluluk, yapılmakta olan rezervasyon dahil edilmeden hesaplanır.

### Örnek

Taban 1.000 TL, 30 Mayıs – 3 Haziran (4 gece), 45 gün önceden, sadık müşteri, doluluk %80'in altında:

| Adım | Tutar |
| --- | --- |
| 30 ve 31 Mayıs: 2 × 1.000 | 2.000,00 |
| 1 ve 2 Haziran: 2 × 1.300 | 2.600,00 |
| Ara toplam | 4.600,00 |
| Erken rezervasyon × 0.90 | 4.140,00 |
| Sadakat × 0.95 | **3.933,00** |

## 2. Rezervasyon Oluşturma

```mermaid
sequenceDiagram
    actor M as Müşteri
    participant R as ReservationService
    participant P as PricingService
    participant DB as PostgreSQL
    participant O as PaymentService

    M->>R: Oda tipi, tarih, kişi sayısı
    R->>DB: Süresi dolmuş PENDING kayıtları iptal et
    R->>DB: Boş oda bul
    R->>P: Fiyat hesapla
    R->>DB: PENDING kaydet (15 dk)
    DB-->>R: Çakışma varsa reddeder
    R-->>M: Kod, fiyat, son ödeme zamanı
    M->>O: Ödeme yap
    O->>DB: Ödemeyi kaydet, CONFIRMED yap
    O-->>M: Onay
```

- Giriş tarihi geçmişte olamaz; kişi sayısı en fazla 7 olabilir ve oda tipinin kapasitesini aşamaz.
- Konaklama en fazla 30 gece, giriş en fazla 365 gün sonrası olabilir.
- Misafir, otelin zincirine ait olmalı. Müşterinin o zincirde misafir kaydı yoksa hesabından oluşturulur.
- Müşterinin gördüğü fiyat istekle gönderilir. Fiyat değiştiyse kayıt yapılmaz, yeni fiyat bildirilir.
- **Çakışma:** Veritabanı odayı reddederse işlem **yeni bir transaction** içinde başka odayla denenir, çünkü hatalı PostgreSQL transaction'ı sürdürülemez. 3 denemeden sonra "müsait oda yok" döner.

## 3. Ödeme Simülasyonu

| Konu | Karar |
| --- | --- |
| Arayüz | `PaymentGateway`; uygulaması `SimulatedPaymentGateway` |
| Girdi | Kart bilgisi yok; istemci `SUCCESS` veya `DECLINED` senaryosu seçer |
| Başarısız ödeme | Kaydedilir, rezervasyon `PENDING` kalır, süre dolana kadar tekrar denenebilir |
| Çift tıklama | Aynı `idempotency_key` ikinci kez tahsilat yapmaz, ilk sonucu döner |
| Süre dolumuyla yarış | Ödeme ve süre dolumu aynı rezervasyon satırını kilitler; ilk gelen kazanır |

## 4. Değişiklik, İptal ve Gelmeme

| İşlem | Koşul | Sonuç |
| --- | --- | --- |
| İptal, `PENDING` | Her zaman | Ücretsiz |
| İptal, `CONFIRMED` | Otelin giriş saatine ≥ 48 saat | Tam iade |
| İptal, `CONFIRMED` | 48 saatten az | İlk gece kesilir, kalanı iade edilir |
| Gelmeme | Giriş günü geçmiş, personel işaretler | İlk gece kesilir, kalanı iade edilir |
| Tarih veya tip değişikliği | `PENDING`, ya da `CONFIRMED` ve ≥ 48 saat | Fiyat yeniden hesaplanır; fark tahsil veya iade edilir |
| Oda değişikliği | Personel, aktif rezervasyon | Fiyat değişmez |

"İlk gece" ücreti, indirimler düşüldükten sonraki orandır: `ilk gece fiyatı × toplam / ara toplam`. Kesinti ödenen tutarı aşamaz.

`PENDING` rezervasyonu değiştirmek 15 dakikalık süreyi uzatmaz.

## 5. Check-in ve Check-out

- **Check-in:** Rezervasyon `CONFIRMED`, oda `ACTIVE` ve içinde başka misafir yok.
- **Check-out:** Gerçek çıkış zamanı yazılır. Erken çıkışta iade yapılmaz, kalan geceler satışa açılır.
- Aktif veya gelecek rezervasyonu olan oda bakıma alınamaz; önce rezervasyonlar taşınır.

## 6. Misafir ve Hesap Eşleştirme

Misafir kaydı, e-posta adresi aynı diye bir hesaba **otomatik bağlanmaz**; e-posta doğrulanmadığı için başkasının geçmişi görünebilir. Eşleştirmeyi personel, kimlik kontrolünden sonra yapar.

## 7. Zamanlanmış İş

Dakikada bir çalışır, süresi dolan `PENDING` kayıtları `CANCELLED` yapar ve geçmişe yazar. Müsaitlik sorgusu bu kayıtları zaten yok saydığı için işin gecikmesi satışı engellemez.

## 8. Raporlar

| Rapor | İçerik |
| --- | --- |
| Doluluk | Tarih aralığında gece gece, otel veya zincir bazında |
| Gelir | Tahsilat − iade, otel ve ay bazında |
| Günlük liste | Bugünkü girişler, çıkışlar ve konaklayanlar |

## Çalışma Sırası

1. Zincir, otel, oda ve misafir servisleri
2. Fiyatlandırma (1. adımla paralel ilerleyebilir)
3. Müsaitlik ve teklif
4. Rezervasyon ve ödeme
5. İptal, değişiklik, check-in/out
6. Raporlar

## Bitti Sayılması İçin

- [x] Örnek fiyat hesabı 3.933,00 TL sonucunu veriyor
- [x] Eşiklerin sınırları (%80, 30 gün, 7 gece, 3 konaklama, 48 saat) test ediliyor
- [x] Son boş odaya aynı anda gelen 20 istekten yalnızca biri başarılı oluyor
- [x] Aynı anahtarla gelen iki ödeme isteği tek tahsilat oluşturuyor
- [x] Süresi dolan rezervasyon ödenemiyor ve odası yeniden satılabiliyor
- [x] Arama → rezervasyon → ödeme → check-in → check-out akışı testten geçiyor
- [x] Her servis metodu kapsam dışı kullanıcıyı reddediyor

## Uygulama Notları

- Fiyat kuralları domain'de Strategy olarak durur: `PricingRule` → `NightlyPricingRule` (`SeasonRule`, `OccupancyRule`) ve `StayPricingRule` (`EarlyBookingRule`, `LongStayRule`, `LoyaltyRule`). `PricingRuleSet.from(...)` kayıtlı tanımlardan kural kümesini kurar (otel kuralı aynı türdeki zincir kurallarının yerini alır; aynı türün eşikleri tek kuralda toplanır, karşılanan en yüksek eşik geçerlidir). Hesabı `PriceCalculator` yapar; Spring'e bağlı değildir.
- Gün ve saat hesapları Türkiye saatiyle yapılır (`BusinessTime`, `Europe/Istanbul`); veritabanında zaman UTC'dir. 48 saat sınırı otelin giriş saatine göre ölçülür; tam 48 saat kala iptal ücretsizdir.
- Rezervasyon oluşturma her denemeyi yeni bir transaction'da yapar (`TransactionTemplate`, `REQUIRES_NEW`). Çifte rezervasyonu veritabanı kısıtı engeller; boş odalar arasından rastgele seçilir ki aynı anda gelen istekler aynı odaya yığılmasın.
- Süresi dolmuş ama henüz iptal edilmemiş rezervasyonlar çifte rezervasyon kısıtına hâlâ takılır. Bu yüzden oluşturma ve değişiklikten önce aynı oda tipinde kesişen süresi dolmuş kayıtlar kilitlenip iptal edilir; zamanlanmış işi beklemek gerekmez.
- Ödeme `noRollbackFor = DomainException` ile çalışır: reddedilen ödeme kaydı ve süre dolumundaki iptal, hata dönse de kalıcıdır. Onaylı rezervasyonda değişiklik farkı reddedilirse değişiklik bütünüyle geri alınır.
- Zamanlanmış iş (`ReservationExpiryJob`) her dakika çalışır; `app.jobs.enabled=false` ile kapanır. Testlerde kapalıdır, testler süre dolumunu elle çağırır ve `TestClock` ile saati ileri alır.
- Servisler entity değil `Views` altındaki sonuç kayıtlarını döner; raporlar da persistence tiplerini dışarı vermez.
