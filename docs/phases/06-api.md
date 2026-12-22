# Faz 6 — REST API

**Amaç:** Business katmanını, Next.js arayüzünün kullanacağı bir REST API ile dışarı açmak.
**Önkoşul:** [Faz 5](05-business.md)

## Genel Kurallar

- Tüm adresler `/api/v1` ile başlar.
- Controller'da iş kuralı yoktur: isteği doğrular, servisi çağırır, yanıtı DTO'ya çevirir.
- Tarih `YYYY-MM-DD`, an UTC ISO-8601, tutar ondalık metindir (`"3933.00"`).
- Listeler `page`, `size` (en fazla 100) ve `sort` alır.
- Giriş gerektirmeyen adresler ayrıca listelenir; geri kalan her şey varsayılan olarak kapalıdır.
- OpenAPI dokümanı arayüzle sözleşmedir. Next.js'in TypeScript tipleri bu dokümandan üretilir; alan adı veya tip değişikliği arayüzü de etkiler.

## Endpoint'ler

### Kimlik

| Metot | Adres | Erişim |
| --- | --- | --- |
| POST | `/auth/register` | Herkes |
| POST | `/auth/login`, `/auth/refresh`, `/auth/logout` | Herkes |
| GET, PATCH | `/me` | Giriş yapan |
| POST | `/me/password` | Giriş yapan |

### Arama (herkese açık)

| Metot | Adres | Açıklama |
| --- | --- | --- |
| GET | `/cities` | Otel açılabilecek 81 il, Türkçe alfabe sırasıyla |
| GET | `/hotels?city=` | Otel listesi |
| GET | `/hotels/{id}` | Detay, oda tipleri, görseller |
| GET | `/availability?city=&hotelId=&checkIn=&checkOut=&guests=` | Müsait tipler ve fiyat |
| POST | `/quotes` | Ayrıntılı fiyat dökümü; giriş yapılmışsa sadakat dahil |

### Rezervasyon

| Metot | Adres | Erişim |
| --- | --- | --- |
| POST | `/reservations` | Müşteri, personel |
| GET | `/reservations` | Müşteri kendi, personel kapsamındaki kayıtlar |
| GET, PATCH | `/reservations/{id}` | Sahibi, personel |
| POST | `/reservations/{id}/payments` | Sahibi, personel; `Idempotency-Key` başlığı zorunlu |
| POST | `/reservations/{id}/cancel` | Sahibi, personel |
| POST | `/reservations/{id}/check-in`, `/check-out`, `/no-show` | Personel |
| POST | `/reservations/{id}/room` | Personel |

### Yönetim

| Metot | Adres | Erişim |
| --- | --- | --- |
| GET, POST, PATCH | `/admin/chains` | `SUPER_ADMIN`; düzenleme `CHAIN_ADMIN` |
| GET, POST, PATCH | `/admin/hotels` | `CHAIN_ADMIN`; düzenleme `HOTEL_MANAGER` |
| GET, POST, PATCH | `/admin/hotels/{id}/room-types`, `/rooms` | `HOTEL_MANAGER` |
| POST | `/admin/rooms/{id}/status` | `RECEPTIONIST` ve üstü |
| POST, PATCH, DELETE | `/admin/hotels/{id}/media` | `HOTEL_MANAGER` |
| GET, POST, PATCH | `/admin/pricing-rules` | Kapsamına göre |
| GET, POST, PATCH | `/admin/guests` | `RECEPTIONIST` ve üstü |
| POST | `/admin/guests/{id}/link-account` | `RECEPTIONIST` ve üstü |
| GET, POST, PATCH | `/admin/users` | `HOTEL_MANAGER` ve üstü |
| POST, DELETE | `/admin/users/{id}/roles` | `HOTEL_MANAGER` ve üstü |
| GET | `/admin/reports/occupancy`, `/revenue`, `/daily` | Yetki matrisine göre; `/daily` resepsiyona da açık |

Düzenleme adresleri kaynağın kimliğini alır, örneğin `/admin/hotels/{id}`. Üst roller alt rollerin işlemlerini kendi kapsamlarında yapabilir. Kesin kurallar [yetki matrisindedir](04-security.md#yetki-matrisi).

## Hata Biçimi

Tüm hatalar RFC 9457 `application/problem+json` biçimindedir ve arayüzün kullanacağı sabit bir `code` taşır.

| Durum | Anlam | Örnek `code` |
| --- | --- | --- |
| 400 | Geçersiz girdi; alan listesi döner | `VALIDATION_FAILED` |
| 401 | Giriş yok veya token geçersiz | `UNAUTHENTICATED` |
| 403 | Rol yetersiz | `FORBIDDEN` |
| 404 | Kayıt yok veya kapsam dışı | `NOT_FOUND` |
| 409 | Durum çakışması | `NO_ROOM_AVAILABLE`, `PRICE_CHANGED`, `INVALID_STATUS`, `HOLD_EXPIRED` |
| 413, 415 | Dosya çok büyük veya türü desteklenmiyor | `FILE_TOO_LARGE`, `UNSUPPORTED_FILE` |
| 422 | Ödeme reddedildi | `PAYMENT_DECLINED` |
| 429 | Çok fazla giriş denemesi | `TOO_MANY_ATTEMPTS` |

Beklenmeyen hatalarda ayrıntı istemciye gönderilmez, yalnızca loglanır.

## Güvenlik

- JWT `Authorization: Bearer` başlığından okunur; sunucu oturumu tutulmaz.
- Geçici şifreli hesap, şifresini değiştirene kadar yalnızca `/me` adreslerini kullanabilir.
- Token'lar yanıt gövdesinde döner. Bunları yalnızca Next.js sunucusu alır ve tarayıcıda `HttpOnly` çerezde saklar ([Faz 7](07-ui.md#oturum)).
- API'yi yalnızca Next.js sunucusu çağırdığı için CORS kapalı kalır.
- Giriş denemesi sınırı istemci IP'sine göre uygulanır. Next.js, gerçek istemci IP'sini `X-Forwarded-For` ile iletir; backend bu başlığa yalnızca Next.js sunucusundan geldiğinde güvenir.
- Swagger yalnızca `dev` profilinde açıktır.

## Bitti Sayılması İçin

- [x] Tüm endpoint'ler Swagger'da örnekleriyle görünüyor
- [x] OpenAPI dokümanı `/v3/api-docs` adresinden alınabiliyor ve tip üretimi hatasız
- [x] Müşteri akışı uçtan uca HTTP testinden geçiyor
- [x] Token'sız istek, açık adresler dışında `401` alıyor
- [x] Kapsam dışı kayıt `404` dönüyor
- [x] Hiçbir yanıtta şifre hash'i veya entity iç alanı yok

## Uygulama Notları

- Controller'lar `web` paketinde: `AuthController` (kimlik ve `/me`), `CatalogController` (arama), `ReservationController`, `AdminHotelController` (zincir, otel, oda, görsel), `AdminOperationsController` (fiyat kuralı, misafir, personel, rapor). İş kuralı yok; yetki ve kapsam kontrolü servislerde.
- Kimlik: JWT'nin `sub` alanı kullanıcı kimliği. `JwtCurrentUserConverter` her istekte kullanıcıyı ve rollerini veritabanından yükler; devre dışı hesabın token'ı hemen `401` alır.
- Hatalar `ApiExceptionHandler` ve `ProblemResponses` ile `application/problem+json`; her yanıtta `code` alanı var. Alan hatalarında `errors: [{field, message}]` döner; `5xx` ayrıntısı gizlenir.
- Tutarlar JSON'da ve OpenAPI'de ondalık metin (`"2000.00"`); ayar `ApiDocsConfig` içinde.
- Sayfalı listeler `{content, page, size, totalElements, totalPages}` döner; sayfa boyutu en fazla 100 (`spring.data.web.pageable.max-page-size`).
- `X-Forwarded-For` yalnızca `TRUSTED_PROXIES` adreslerinden gelen isteklerde okunur (IP veya CIDR, virgülle; varsayılan `127.0.0.1,::1`). Faz 7'de Next.js servisinin adresi verilir.
- Kısmi güncellemelerde (`PATCH`) verilmeyen alan değişmez. Oda durumu `POST /admin/rooms/{id}/status` ile `ACTIVE` veya `OUT_OF_SERVICE` yapılır.
- Ek uçlar: `GET /reservations/by-code/{code}`, `GET /reservations/{id}/payments`, `GET /admin/amenities`, `GET /admin/guests/{id}/reservations`.
- Testler: `CustomerFlowApiTests` (arama → rezervasyon → ödeme → giriş → çıkış, gerçek HTTP), `ApiSecurityTests` (OpenAPI'deki her işlemin token'sız `401` alması, kapsam dışı `404`, geçici şifre, hata biçimi, giriş sınırı, OpenAPI şemalarında entity ve hash olmaması).
- OpenAPI'den `openapi-typescript` 7 ile tip üretimi denendi, hatasız. Yanıt alanları üretilen tiplerde isteğe bağlı (`?`) görünür.
