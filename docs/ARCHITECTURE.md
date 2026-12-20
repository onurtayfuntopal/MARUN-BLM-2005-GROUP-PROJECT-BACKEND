# Sistem Mimarisi — Otel Zinciri ve Dinamik Rezervasyon Sistemi

> **Durum:** Kararlar kesinleşti. Faz 0 ve 1 tamamlandı. Faz dokümanları için [docs/README.md](README.md) dosyasına bakın.

## 1. Kararlar

| Konu | Karar |
| --- | --- |
| Harici kütüphaneler | Kullanılacak (Spring Boot ve aşağıdaki teknolojiler) |
| Veritabanı | PostgreSQL |
| Görsel depolama | MinIO; [kaynak koddan derlenen imajla](phases/00-setup.md#minio-imajı) |
| Ödeme | Simülasyon; gerçek kart bilgisi alınmaz ve saklanmaz |
| Ücretsiz iptal | Otelin giriş saatinden 48 saat öncesine kadar |
| Sadık müşteri | Aynı zincirde tamamlanmış (`CHECKED_OUT`) en az 3 konaklama |
| Ödenmemiş rezervasyon | 15 dakika sonra otomatik iptal |
| Backend | Java ve Spring Boot; yalnızca REST API sunar, ekran üretmez |
| Arayüz | Next.js (TypeScript); backend'e yalnızca kendi sunucusu üzerinden bağlanır |

## 2. Katmanlar

```mermaid
flowchart TD
    BR["Tarayıcı"]
    UI["Next.js: sayfalar ve BFF sunucusu"]
    P["Presentation: REST controller, DTO, hata yönetimi"]
    S["Security: JWT, rol ve kapsam kontrolü"]
    B["Business: servisler, fiyatlandırma, transaction"]
    D["Domain: entity, enum, iş kuralları, arayüzler"]
    R["Persistence: repository"]
    F["Storage: FileStorage uygulaması"]
    PG[("PostgreSQL")]
    M[("MinIO")]

    BR -->|"HTTPS, HttpOnly çerez"| UI
    UI -->|"REST, Bearer JWT"| S
    BR -.->|"görsel okuma"| M
    S --> P
    P --> B
    B --> D
    B --> R
    B --> F
    R --> PG
    F --> M
```

Sistem iki uygulamadan oluşur: bu repodaki Java uygulaması (backend) ve ayrı repodaki Next.js uygulaması ([MARUN-BLM-2005-GROUP-PROJECT-FRONTEND](https://github.com/onurtayfuntopal/MARUN-BLM-2005-GROUP-PROJECT-FRONTEND)). Presentation katmanı ikisine bölünür: Java tarafı REST API'dir, Next.js tarafı ekranlardır.

Kurallar:

- Tarayıcı Java API'ye doğrudan bağlanmaz. İstekler Next.js sunucusundan geçer (BFF: Backend for Frontend); token'lar tarayıcıya hiç verilmez.
- Tarayıcının doğrudan eriştiği tek servis, herkese açık görseller için MinIO'dur.
- İş kuralı, fiyat hesabı ve yetki kararı yalnızca Java'dadır; Next.js sonucu gösterir.
- Controller yalnızca servisi çağırır, repository'ye erişmez.
- API entity döndürmez, DTO döndürür.
- Business katmanı MinIO'yu tanımaz; yalnızca `FileStorage` arayüzünü bilir.
- Domain sınıfları aynı zamanda JPA entity olarak kullanılır.
- Kapsam kontrolü (hangi zincir, hangi otel) Business katmanında da uygulanır.

**Teknolojiler:**

- **Backend:** Java 25, Maven, Spring Boot, Spring Security, Spring Data JPA, Flyway, OpenAPI/Swagger, Testcontainers
- **Arayüz:** Next.js (App Router), TypeScript, Tailwind CSS, Zod, Playwright; ayrıntılar [Faz 7](phases/07-ui.md)
- **Altyapı:** PostgreSQL, MinIO, Docker Compose

## 3. Roller ve Yetkilendirme

| Rol | Kapsam | Yapabildikleri |
| --- | --- | --- |
| `SUPER_ADMIN` | Tüm sistem | Zincir açar, zincir admini atar |
| `CHAIN_ADMIN` | Kendi zinciri | Otel açar, müdür atar, fiyat kuralı ve zincir raporu yönetir |
| `HOTEL_MANAGER` | Atandığı oteller | Oda, görsel, personel, otel fiyatı ve raporu yönetir |
| `RECEPTIONIST` | Atandığı otel | Rezervasyon, check-in/out ve misafir kaydı yapar |
| `CUSTOMER` | Kendi verisi | Arama, rezervasyon, iptal yapar; geçmişini görür |

- Rol ataması kapsamıyla birlikte tutulur: `kullanıcı + rol + zincir/otel`. Her istekte ikisi de kontrol edilir.
- Herkese açık kayıt yalnızca `CUSTOMER` hesabı oluşturur.
- Şifreler BCrypt ile saklanır.
- Access token kısa ömürlüdür. Refresh token'ın hash'i veritabanında tutulur ve iptal edilebilir.

## 4. Veri Modeli

```mermaid
erDiagram
    HOTEL_CHAIN ||--o{ HOTEL : icerir
    HOTEL_CHAIN ||--o{ GUEST : kaydeder
    HOTEL_CHAIN ||--o{ PRICING_RULE : belirler
    HOTEL ||--o{ ROOM_TYPE : tanimlar
    HOTEL ||--o{ ROOM : barindirir
    HOTEL ||--o{ MEDIA_FILE : gosterir
    ROOM_TYPE ||--o{ ROOM : siniflar
    ROOM_TYPE ||--o{ MEDIA_FILE : gosterir
    ROOM_TYPE }o--o{ AMENITY : sunar
    USER_ACCOUNT ||--o{ ROLE_ASSIGNMENT : alir
    USER_ACCOUNT ||--o{ REFRESH_TOKEN : kullanir
    USER_ACCOUNT |o--o{ GUEST : baglanir
    GUEST ||--o{ RESERVATION : yapar
    ROOM ||--o{ RESERVATION : ayrilir
    RESERVATION ||--|{ RESERVATION_NIGHT : fiyatlanir
    RESERVATION ||--o{ RESERVATION_ADJUSTMENT : indirilir
    RESERVATION ||--o{ PAYMENT : odenir
    RESERVATION ||--o{ RESERVATION_HISTORY : izlenir
```

Tablo ve kısıt ayrıntıları: [Faz 1 — Veritabanı](phases/01-database.md).

Temel kararlar:

- **Hesap ve misafir ayrıdır.** Resepsiyondan gelen misafirin hesabı olmayabilir. Misafir kaydı zincire aittir; zincirler birbirinin müşterisini görmez.
- **Oda tipi enum değil tablodur.** Her otel kendi tipini, taban fiyatını, kapasitesini ve görsellerini tanımlar.
- **Müşteri tip seçer, sistem oda atar.** Personel odayı sonradan değiştirebilir. İlk sürümde bir rezervasyon bir odadır.
- **Çifte rezervasyonu veritabanı engeller.** PostgreSQL `EXCLUDE` kısıtı, aynı odada tarihleri çakışan aktif rezervasyonları reddeder. Çıkış günü yeni giriş yapılabilir.
- **Fiyat dondurulur.** Gecelik fiyatlar rezervasyonla saklanır; kural değişikliği eski kayıtları etkilemez.

## 5. OOP Tasarımı

| Prensip | Kullanım |
| --- | --- |
| Kalıtım | `BaseEntity`: id, oluşturma/güncelleme zamanı, sürüm |
| Çok biçimlilik (Strategy) | `PricingRule` ve sezon, doluluk, erken rezervasyon, uzun konaklama, sadakat kuralları |
| Soyutlama | `FileStorage`, `PaymentGateway`, `NotificationSender` arayüzleri |
| Kapsülleme | Rezervasyon durumu yalnızca `confirm()`, `cancel()`, `checkIn()`, `checkOut()` gibi metotlarla değişir |

**Fiyatlandırma:** Sezon ve doluluk çarpanları her geceye ayrı uygulanır. Erken rezervasyon, uzun konaklama ve sadakat indirimleri toplama uygulanır.

## 6. Mevcut Modelde Yapılacak Değişiklikler

| Mevcut durum | Hedef |
| --- | --- |
| Müsaitlik ve doluluk bellekteki listelerden hesaplanıyor | Veritabanı sorgusuyla hesaplanır |
| `PENDING` rezervasyon odayı süresiz tutuyor | 15 dakika sonra otomatik iptal edilir |
| Gelmeyen misafir için durum yok | `NO_SHOW` eklenir |
| Bakımdaki oda için durum yok | Odaya `OUT_OF_SERVICE` durumu eklenir |
| `RoomType` enum, fiyat ve kapasite `Room` içinde | `RoomType` entity olur; fiyat ve kapasite ona taşınır |

## 7. Görsel Depolama

- Dosya MinIO'da; anahtar, tür, boyut ve sıra bilgisi PostgreSQL'de tutulur.
- Yükleme backend üzerinden geçer; yetki, dosya türü ve boyut orada kontrol edilir.
- Otel ve oda görselleri herkese açık okunur, yazma yalnızca backend'e açıktır.

## 8. Uygulama Sırası

En alt katmandan en üste doğru ilerlenir. Her faz, altındaki fazların bitmiş olmasına dayanır.

| Faz | Katman | Bitti sayılması için |
| --- | --- | --- |
| [0](phases/00-setup.md) | Proje iskeleti ve altyapı | Uygulama, PostgreSQL ve MinIO ayağa kalkıyor |
| [1](phases/01-database.md) | Veritabanı şeması | Çakışan rezervasyonu veritabanı reddediyor |
| [2](phases/02-domain-persistence.md) | Domain ve persistence | Entity'ler şemayla uyumlu, sorgular testli |
| [3](phases/03-storage.md) | Görsel depolama | Görsel yüklenip okunabiliyor ve silinebiliyor |
| [4](phases/04-security.md) | Kimlik ve yetkilendirme | Müdür başka otele erişemiyor |
| [5](phases/05-business.md) | İş kuralları | Rezervasyon akışı servis seviyesinde çalışıyor |
| [6](phases/06-api.md) | REST API | Uçtan uca rezervasyon HTTP ile yapılıyor |
| [7](phases/07-ui.md) | Next.js arayüzü | Her rol ana akışını ekrandan tamamlıyor |
