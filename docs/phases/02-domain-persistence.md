# Faz 2 — Domain ve Persistence

**Amaç:** İş kavramlarını kurallarıyla birlikte taşıyan sınıflar ve bunları saklayan repository'ler.
**Önkoşul:** [Faz 1](01-database.md)

## Domain Sınıfları

| Paket | Sınıflar |
| --- | --- |
| `common` | `BaseEntity`, `StayPeriod`, `DomainException` |
| `hotel` | `HotelChain`, `Hotel`, `RoomType`, `Room`, `Amenity` |
| `identity` | `UserAccount`, `RoleAssignment`, `Role`, `RefreshToken` |
| `guest` | `Guest` |
| `reservation` | `Reservation`, `ReservationNight`, `ReservationAdjustment`, `ReservationHistory`, `Payment`, `ReservationStatus` |
| `pricing` | `PricingRuleDefinition`, `PricingRuleType` |
| `media` | `MediaFile`, `FileStorage` (arayüz) |

`pricing_rule` tablosunun entity'si `PricingRuleDefinition`'dır. `PricingRule` adı Faz 5'teki Strategy arayüzüne ayrılmıştır.

### Kurallar

- Setter yerine anlamlı metot: `hotel.deactivate()`, `reservation.cancel(...)`.
- Nesne geçersiz durumda oluşturulamaz; doğrulama yapıcıdadır.
- `StayPeriod` giriş/çıkış tarihini birlikte taşır; gece sayısı, gece listesi ve çakışma hesabı oradadır. Mevcut `Room.validateDates` buraya taşınır.
- İlişkiler tek yönlü ve `LAZY`'dir. `Room`, `Guest` ve `Hotel` içindeki rezervasyon/oda listeleri kaldırılır.
- Şu anki zamana bağlı metotlar zamanı parametre olarak alır, böylece test edilebilir.

## Rezervasyon Durumları

```mermaid
stateDiagram-v2
    [*] --> PENDING
    PENDING --> CONFIRMED : ödeme başarılı
    PENDING --> CANCELLED : iptal veya süre dolumu
    CONFIRMED --> CHECKED_IN : giriş
    CONFIRMED --> CANCELLED : iptal
    CONFIRMED --> NO_SHOW : misafir gelmedi
    CHECKED_IN --> CHECKED_OUT : çıkış
    CHECKED_OUT --> [*]
    CANCELLED --> [*]
    NO_SHOW --> [*]
```

| Metot | Ek kural |
| --- | --- |
| `confirm` | Bekleme süresi dolmamış olmalı |
| `checkIn` | Bugün, giriş tarihi ile çıkış tarihi arasında olmalı (çıkış günü hariç) |
| `markNoShow` | Giriş günü geçmiş olmalı |

Her geçiş bir `ReservationHistory` kaydı üretir. Geçersiz geçiş `DomainException` fırlatır.

## Repository Sorguları

| Sorgu | Açıklama |
| --- | --- |
| Şehre göre aktif oteller | `city_key` ile |
| Müsait oda tipleri | Şehir veya otel, tarih ve kişi sayısına göre; tip başına boş oda sayısıyla |
| Tipe ait boş odalar | Oda ataması için |
| Gecelik doluluk | Otel veya zincir için, tarih aralığındaki her gece |
| Süresi dolan rezervasyonlar | `PENDING` ve `hold_expires_at` geçmiş |
| Tamamlanan konaklama sayısı | Misafir ve zincir bazında, sadakat için |
| Misafirin rezervasyonları | Sayfalı |

**Müsaitlik:** Oda ve tipi aktif olmalı, aynı tarihlerde `PENDING` (süresi dolmamış), `CONFIRMED` veya `CHECKED_IN` kaydı bulunmamalı.

**Doluluk:** Dolu oda sayısı / `ACTIVE` oda sayısı; oda yoksa 0. Geçmiş gecelerde `CHECKED_OUT` kayıtları gerçek çıkış gününe kadar sayılır.

## Örnek Veri

Yalnızca `dev` profilinde: 2 zincir, zincir başına 2 otel, her otelde 3 oda tipi ve 10 oda. Her rolden birer hesap Faz 4'te eklenir.

## Testler

- **Birim:** `StayPeriod` sınır durumları, izin verilen ve verilmeyen tüm durum geçişleri
- **Entegrasyon (Testcontainers):** Tüm özel sorgular
- **ArchUnit:** `domain` diğer paketlere bağımlı değil; `web` `persistence`'a erişmiyor

## Bitti Sayılması İçin

- [ ] Hibernate şema doğrulaması hatasız
- [ ] Eski modeldeki FR-01 – FR-07 davranışları testlerle korunuyor
- [ ] Müsaitlik sorgusu ile veritabanı kısıtı aynı sonucu veriyor
- [ ] Doluluk, rezervasyonları belleğe yüklemeden hesaplanıyor
