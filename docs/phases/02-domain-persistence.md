# Faz 2 — Domain ve Persistence

**Amaç:** İş kavramlarını kurallarıyla birlikte taşıyan sınıflar ve bunları saklayan repository'ler.
**Önkoşul:** [Faz 1](01-database.md)

## Domain Sınıfları

| Paket | Sınıflar |
| --- | --- |
| `common` | `AbstractEntity`, `BaseEntity`, `CreatedEntity`, `StayPeriod`, `RecordStatus`, `DomainException`, `Checks` |
| `hotel` | `HotelChain`, `Hotel`, `RoomType`, `Room`, `RoomStatus`, `Amenity`, `CityKey` |
| `identity` | `UserAccount`, `AccountStatus`, `RoleAssignment`, `Role`, `RefreshToken` |
| `guest` | `Guest` |
| `reservation` | `Reservation`, `ReservationNight`, `ReservationAdjustment`, `ReservationHistory`, `ReservationStatus`, `Payment`, `PaymentType`, `PaymentStatus` |
| `pricing` | `PricingRuleDefinition`, `PricingRuleType` |
| `media` | `MediaFile`, `FileStorage` (arayüz) |

`pricing_rule` tablosunun entity'si `PricingRuleDefinition`'dır. `PricingRule` adı Faz 5'teki Strategy arayüzüne ayrılmıştır.

### Sınıf Hiyerarşisi

| Taban sınıf | Alanlar | Kullananlar |
| --- | --- | --- |
| `AbstractEntity` | `id` (UUID, nesne oluşturulurken atanır) | `Amenity`, `ReservationHistory` |
| `BaseEntity` | + `createdAt`, `updatedAt`, `version` (iyimser kilit) | Değiştirilebilen entity'ler |
| `CreatedEntity` | + `createdAt` | Değişmeyen kayıtlar: `RoleAssignment`, `RefreshToken`, `Payment` |

Kimlik nesne oluşturulurken atandığı için `equals`/`hashCode` kaydetmeden önce de tutarlıdır ve Hibernate proxy'leriyle doğru çalışır.

`StayPeriod`, `ReservationNight` ve `ReservationAdjustment` kimliksiz değer nesneleridir (`@Embeddable` record). Gece fiyatları ve indirimler rezervasyonla birlikte saklanır ve yeniden fiyatlamada tümüyle değiştirilir.

### Kurallar

- Setter yerine anlamlı metot: `hotel.deactivate()`, `reservation.cancel(...)`.
- Nesne geçersiz durumda oluşturulamaz; doğrulama yapıcıdadır.
- `StayPeriod` giriş/çıkış tarihini birlikte taşır; gece sayısı, gece listesi ve çakışma hesabı oradadır. Mevcut `Room.validateDates` buraya taşınır.
- İlişkiler tek yönlü ve `LAZY`'dir. `Room`, `Guest` ve `Hotel` içindeki rezervasyon/oda listeleri kaldırılır.
- Şu anki zamana bağlı metotlar zamanı parametre olarak alır, böylece test edilebilir.
- Rol atamaları yalnızca fabrika metotlarıyla oluşur (`RoleAssignment.hotelManager(user, hotel)` gibi); rol ile kapsamı her zaman uyumludur.
- Oda, oteli tipinden alır; başka otelin tipine taşınamaz. Rezervasyon da misafirin zincirini, odanın otelini ve kişi sayısını oluşturulurken denetler.
- `Provinces`, Türkiye'nin 81 ilini tutar. Otelin şehri bunlardan biri olmalıdır; yazım farkı `CityKey` ile giderilir ve il resmi adıyla saklanır ("izmir" → "İzmir"). Liste `GET /cities` ile yayınlanır.
- Oda tipi kapasitesi en fazla 7 kişidir (`RoomType.MAX_CAPACITY`); aynı sınır veritabanında `ck_room_type_capacity` ile de korunur (V6 migration'ı, eski büyük kapasiteleri 7'ye indirir).
- `CityKey`, şehir adını Türkçe kurallarla küçük harfe çevirip aksanları kaldırır: "İzmir", "izmir" ve "IZMIR" aynı anahtarı verir.
- Domain Spring'e bağımlı değildir; yalnızca JPA anotasyonlarını kullanır (ArchUnit ile denetlenir).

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
| `expireHold` | Bekleme süresi dolmuş olmalı; geçmiş kaydında işlemi yapan boştur (sistem) |
| `changeRoom` | Rezervasyon kapanmamış olmalı; yeni oda aynı otelde, aktif ve kişi sayısına yeterli olmalı. Satılan tip değişmez, geçmişe not düşülür |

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
| Misafirin rezervasyonları | Sayfalı, en yeni giriş tarihi önce |
| Hesap e-postayla | Büyük/küçük harf duyarsız |
| Otel için aktif fiyat kuralları | Zincirin genel kuralları ve otelin kendi kuralları |

Repository'ler `persistence` paketindedir. Sabit durum değerleri sorgulara parametre olarak verilir, sorgu metnine gömülmez.
Gecelik doluluk tarih serisi ürettiği için `OccupancyQueries` sınıfında doğrudan SQL (`JdbcClient`) ile yazılmıştır.

**Müsaitlik:** Oda ve tipi aktif olmalı, aynı tarihlerde `PENDING` (süresi dolmamış), `CONFIRMED` veya `CHECKED_IN` kaydı bulunmamalı.

**Doluluk:** Dolu oda sayısı / `ACTIVE` oda sayısı; oda yoksa 0. Geçmiş gecelerde `CHECKED_OUT` kayıtları gerçek çıkış gününe (Türkiye saatiyle) kadar sayılır; erken çıkışta kalan geceler boş sayılır.

**Süresi dolmuş `PENDING`:** Müsaitlik sorgusu bu kaydı boş sayar, ancak durum değişmediği için veritabanı kısıtı odayı hâlâ dolu görür. Bu yüzden Faz 5'teki rezervasyon servisi yeni kayıttan önce süresi dolanları `expireHold` ile iptal eder.

## Örnek Veri

Yalnızca `dev` profilinde: 2 zincir, zincir başına 2 otel, her otelde 3 oda tipi ve 10 oda. Her rolden birer hesap Faz 4'te eklenir.

| Zincir | Otel | Şehir |
| --- | --- | --- |
| Lale Otelleri | Lale Taksim | İstanbul |
| Lale Otelleri | Lale Nilüfer | Bursa |
| Martı Resort | Martı Alsancak | İzmir |
| Martı Resort | Martı Bodrum | Muğla |

Oda tipleri: Standart (2 kişi, 1.500 TL), Deluxe (2 kişi, 2.500 TL), Suit (4 kişi, 4.500 TL). Her zincire Faz 5'teki beş varsayılan fiyat kuralı eklenir.

Veri `src/main/resources/db/dev/R__dev_seed.sql` dosyasındadır. Bu bir Flyway tekrarlanabilir migration'ıdır: `application-dev.yaml` bu klasörü Flyway'e ekler, dosya değişince yeniden çalışır ve yalnızca eksik kayıtları ekler.

## Testler

| Test sınıfı | Kapsam |
| --- | --- |
| `StayPeriodTests`, `CityKeyTests` | Tarih sınırları, çakışma, Türkçe şehir adları |
| `ReservationTests` | Oluşturma kontrolleri, fiyat toplamları, izin verilen ve verilmeyen tüm durum geçişleri, oda değişikliği |
| `HotelModelTests` | Oda/tip/otel tutarlılığı, rol kapsamı, sezon ayları (yıl dönümü dahil) |
| `PersistenceTests` (Testcontainers) | Tüm entity eşleşmeleri ve özel sorgular; her rezervasyon durumu için müsaitlik sorgusu ile veritabanı kısıtının uyumu |
| `SeedDataTests` | Örnek verinin iki kez çalıştırılabilmesi ve `city_key` değerlerinin `CityKey` ile aynı olması |
| `ArchitectureTests` | `domain` diğer katmanlara ve Spring'e bağımlı değil; `web` `persistence`'a erişmiyor |

Uygulama ve testler `Locale.ROOT` ile çalışır. Türkçe yerel ayarda `"I".toLowerCase()` noktasız "ı" verdiği için Hibernate'in ürettiği SQL bozuluyordu (`MIN` → `mın`). Türkçe metin işlemleri yerel ayarı açıkça belirtir.

## Bitti Sayılması İçin

- [x] Hibernate şema doğrulaması hatasız
- [x] Eski modeldeki FR-01 – FR-07 davranışları testlerle korunuyor
- [x] Müsaitlik sorgusu ile veritabanı kısıtı aynı sonucu veriyor
- [x] Doluluk, rezervasyonları belleğe yüklemeden hesaplanıyor
