# Sistem Mimarisi — Otel Zinciri ve Dinamik Rezervasyon Sistemi

> **Durum: Taslak.** Bu doküman hedef mimariyi anlatır, henüz uygulanmamıştır. Teknoloji seçimleri 1. bölümdeki onaylara bağlıdır.

## 1. Onay Bekleyen Konular

| Konu | Neden önemli | Kimden |
| --- | --- | --- |
| Harici kütüphane kullanımı | [REQUIREMENTS.md](../REQUIREMENTS.md) "harici kütüphane yok" ve "veriler bellekte saklanır" diyor; Spring Boot, PostgreSQL sürücüsü ve MinIO SDK bununla çelişiyor | Hoca / ekip |
| Arayüz: Next.js veya JavaFX | Yalnızca son fazı etkiler; ikisi de aynı REST API'yi kullanır | Hoca |
| Ödeme | Öneri: simülasyon | Ekip |
| Ücretsiz iptal süresi | Öneri: girişten 48 saat öncesine kadar | Ekip |
| Sadık müşteri tanımı | Öneri: aynı zincirde tamamlanmış en az 3 konaklama | Ekip |

## 2. Katmanlar

```mermaid
flowchart TD
    UI["Arayüz (Next.js veya JavaFX)"]
    P["Presentation: REST controller, DTO, hata yönetimi"]
    S["Security: JWT, rol ve kapsam kontrolü"]
    B["Business: servisler, fiyatlandırma, transaction"]
    D["Domain: entity, enum, iş kuralları, arayüzler"]
    R["Persistence: repository"]
    F["Storage: FileStorage uygulaması"]
    PG[("PostgreSQL")]
    M[("MinIO")]

    UI -->|REST| S
    S --> P
    P --> B
    B --> D
    B --> R
    B --> F
    R --> PG
    F --> M
```

Kurallar:

- Controller yalnızca servisi çağırır, repository'ye erişmez.
- API entity döndürmez, DTO döndürür.
- Business katmanı MinIO'yu tanımaz; yalnızca `FileStorage` arayüzünü bilir.
- Domain sınıfları aynı zamanda JPA entity olarak kullanılır.
- Kapsam kontrolü (hangi zincir, hangi otel) Business katmanında da uygulanır.

**Önerilen teknolojiler:** Java 17+, Spring Boot, Spring Security, Spring Data JPA, Flyway, OpenAPI/Swagger, Testcontainers, PostgreSQL, MinIO, Docker Compose.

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
    RESERVATION ||--o{ PAYMENT : odenir
    RESERVATION ||--o{ RESERVATION_HISTORY : izlenir
```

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
| `PENDING` rezervasyon odayı süresiz tutuyor | 15 dakika sonra otomatik iptal edilir (öneri) |
| Gelmeyen misafir için durum yok | `NO_SHOW` eklenir |
| Bakımdaki oda için durum yok | Odaya `OUT_OF_SERVICE` durumu eklenir |
| `RoomType` enum, fiyat ve kapasite `Room` içinde | `RoomType` entity olur; fiyat ve kapasite ona taşınır |

## 7. Görsel Depolama

- Dosya MinIO'da; anahtar, tür, boyut ve sıra bilgisi PostgreSQL'de tutulur.
- Yükleme backend üzerinden geçer; yetki, dosya türü ve boyut orada kontrol edilir.
- Otel ve oda görselleri herkese açık okunur, yazma yalnızca backend'e açıktır.

## 8. Uygulama Sırası

| Faz | İçerik | Bitti sayılması için |
| --- | --- | --- |
| 0 | Proje iskeleti, Docker Compose | Servisler ayağa kalkıyor |
| 1 | Domain, veritabanı şeması, repository, MinIO | Çakışma testi geçiyor |
| 2 | Hesap, rol, kapsam, JWT | Müdür başka otele erişemiyor |
| 3 | Otel, misafir, fiyat, rezervasyon servisleri | İş kuralı testleri geçiyor |
| 4 | REST endpoint'leri, Swagger | Uçtan uca rezervasyon yapılıyor |
| 5 | Next.js veya JavaFX | Ana akışlar ekrandan çalışıyor |
