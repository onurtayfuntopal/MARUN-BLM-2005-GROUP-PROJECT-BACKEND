# Faz 3 — Görsel Depolama

**Amaç:** Otel ve oda tipi görsellerini MinIO'da güvenli ve tutarlı saklamak.
**Önkoşul:** [Faz 2](02-domain-persistence.md)

## Tasarım

```mermaid
flowchart LR
    S["MediaService"] --> I["FileStorage (arayüz)"]
    I -.-> M["MinioFileStorage"]
    S --> R["MediaFileRepository"]
    M --> B[("MinIO")]
    R --> P[("PostgreSQL")]
```

`FileStorage` üç işlem sunar: kaydet, sil, herkese açık adresi üret. Arayüz `domain.media` paketinde, MinIO uygulaması `storage` paketindedir. MinIO sınıfları `storage` paketinin dışına çıkmaz; `service` paketi `storage`'a hiç bağımlı değildir (ikisi de ArchUnit ile denetlenir).

Testler de gerçek MinIO ile çalışır: `TestcontainersConfiguration` PostgreSQL'in yanında projenin MinIO imajını da başlatır. Bu yüzden ayrı bir bellek içi depolama sınıfı yazılmadı.

| Sınıf | Paket | Görev |
| --- | --- | --- |
| `ImageType` | `domain.media` | Türü dosyanın ilk baytlarından anlar: JPEG, PNG, WebP |
| `StorageProperties` | `storage` | `app.storage.*` ayarları; açılışta doğrulanır |
| `MinioFileStorage` | `storage` | Kaydet, sil, adres üret; açılışta bucket'ı ve politikasını hazırlar |
| `StorageException` | `storage` | MinIO hatası; iş kuralı hatası değildir, Faz 6'da 503'e çevrilir |
| `MediaService` | `service` | Yükle, sil, sırala, kapak seç; MinIO işlemlerini transaction sonucuna bağlar |
| `MediaImage` | `service` | Dışarıya verilen görsel: kimlik, adres, tür, boyut, sıra, kapak |

| Konu | Karar |
| --- | --- |
| Bucket | Tek bucket, `MINIO_BUCKET`; uygulama açılışta yoksa oluşturur |
| Erişim | Nesneler herkese açık okunur; listeleme ve yazma kapalı |
| Anahtar | Otel: `hotels/{hotelId}/{uuid}.{uzantı}`, oda tipi: `hotels/{hotelId}/room-types/{roomTypeId}/{uuid}.{uzantı}`. Uzantı içerikten bulunan türden gelir; kullanıcının dosya adı kullanılmaz |
| Adres | `MEDIA_PUBLIC_BASE_URL` + bucket + anahtar; veritabanında tam adres saklanmaz |

Bu bucket'a yalnızca otel ve oda görselleri konur. Kimlik belgesi gibi kişisel dosyalar sistemde tutulmaz.

Backend şu an MinIO'ya kök kullanıcıyla bağlanır. Canlı ortamda yalnızca bu bucket'a yetkili ayrı bir kullanıcı açılmalıdır.

## Yükleme Kuralları

- JPEG, PNG veya WebP. Tür, dosyanın ilk baytlarından doğrulanır; uzantıya ve istemcinin bildirdiği türe güvenilmez.
- Dosya başına en fazla 5 MB, otel ve oda tipi başına en fazla 10 görsel. Boyut, istemcinin bildirdiğine değil okunan içeriğe göre ölçülür; en fazla 5 MB + 1 bayt okunur.
- Her otel ve oda tipi için en fazla bir kapak görseli. İlk yüklenen görsel kapak olur; kapak silinirse sıradaki görsel kapak olur.
- Silmeden sonra sıra numaraları 0'dan yeniden verilir. Sıralama isteği, görsellerin tamamını birer kez içermelidir.
- Aynı otelin görsel işlemleri otel satırı kilitlenerek (`HotelRepository.findByIdForUpdate`) sıraya sokulur; eş zamanlı iki yükleme sınırı aşamaz.

| Hata | Kod |
| --- | --- |
| Desteklenmeyen tür | `UNSUPPORTED_FILE` |
| 5 MB'tan büyük | `FILE_TOO_LARGE` |
| 10 görsel sınırı | `MEDIA_LIMIT` |
| Boş dosya, hatalı sıralama listesi | `VALIDATION_FAILED` |
| Otel, oda tipi veya görsel yok | `NOT_FOUND` |

## Tutarlılık

PostgreSQL ve MinIO ortak transaction paylaşmaz. Bu yüzden sıra önemlidir:

| İşlem | Sıra | Hata olursa |
| --- | --- | --- |
| Yükleme | Önce MinIO, sonra veritabanı | Veritabanı kaydı başarısızsa nesne silinir |
| Silme | Önce veritabanı, commit sonrası MinIO | Nesne sahipsiz kalır, loglanır; kullanıcı kırık görsel görmez |

Bu sıra Spring'in transaction senkronizasyonuyla kurulur: yüklemede dosya transaction geri alınırsa (commit hatası dahil) silinir; silmede dosya yalnızca commit başarılı olursa silinir. Silme geri alınırsa dosya yerinde kalır.

## Görevler

- [x] `FileStorage` için MinIO uygulamasını yaz (testler gerçek MinIO kullanır)
- [x] Bucket oluşturma ve okuma politikasını ekle
- [x] Dosya doğrulayıcıyı yaz
- [x] `MediaService`: yükle, sil, sırala, kapak seç

Görselleri değiştiren her metot `CurrentUser` alır ve otelde `HOTEL_EDIT` yetkisini kontrol eder (Faz 4). Listeleme herkese açıktır.

## Bitti Sayılması İçin

- [x] Yüklenen görsel adresinden okunabiliyor, silinince okunamıyor
- [x] Uzantısı `.jpg` yapılmış metin dosyası reddediliyor
- [x] Boyut ve adet sınırları uygulanıyor
- [x] Veritabanı hatasında MinIO'da sahipsiz nesne kalmıyor
- [x] `service` paketinde MinIO bağımlılığı yok (ArchUnit)

## Testler

| Test sınıfı | Kapsam |
| --- | --- |
| `ImageTypeTests` | Desteklenen türlerin tanınması; metin, GIF, WAV ve eksik başlığın reddi |
| `MediaServiceTests` | Yükle, herkese açık oku, sil; tür, boyut ve adet sınırları; kapak ve sıralama; yükleme ve silme geri alındığında MinIO'nun tutarlı kalması |
| `MinioImageTests` | Projenin MinIO imajının SDK ile çalışması, okuma politikası ve kapalı listeleme |
