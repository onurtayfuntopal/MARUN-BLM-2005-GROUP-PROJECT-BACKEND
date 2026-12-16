# Faz 3 — Görsel Depolama

**Amaç:** Otel ve oda tipi görsellerini MinIO'da güvenli ve tutarlı saklamak.
**Önkoşul:** [Faz 2](02-domain-persistence.md)

## Tasarım

```mermaid
flowchart LR
    S["MediaService"] --> I["FileStorage (arayüz)"]
    I -.-> M["MinioFileStorage"]
    I -.-> T["InMemoryFileStorage (test)"]
    S --> R["MediaFileRepository"]
    M --> B[("MinIO")]
    R --> P[("PostgreSQL")]
```

`FileStorage` üç işlem sunar: kaydet, sil, herkese açık adresi üret. MinIO sınıfları `storage` paketinin dışına çıkmaz.

| Konu | Karar |
| --- | --- |
| Bucket | Tek bucket, `MINIO_BUCKET`; uygulama açılışta yoksa oluşturur |
| Erişim | Nesneler herkese açık okunur; listeleme ve yazma kapalı |
| Anahtar | `hotels/{hotelId}/{uuid}.{uzantı}`; kullanıcının dosya adı kullanılmaz |
| Adres | `MEDIA_PUBLIC_BASE_URL` + bucket + anahtar; veritabanında tam adres saklanmaz |

Bu bucket'a yalnızca otel ve oda görselleri konur. Kimlik belgesi gibi kişisel dosyalar sistemde tutulmaz.

## Yükleme Kuralları

- JPEG, PNG veya WebP. Tür, dosyanın ilk baytlarından doğrulanır; uzantıya ve istemcinin bildirdiği türe güvenilmez.
- Dosya başına en fazla 5 MB, otel ve oda tipi başına en fazla 10 görsel.
- Her otel ve oda tipi için en fazla bir kapak görseli. Kapak silinirse sıradaki görsel kapak olur.

## Tutarlılık

PostgreSQL ve MinIO ortak transaction paylaşmaz. Bu yüzden sıra önemlidir:

| İşlem | Sıra | Hata olursa |
| --- | --- | --- |
| Yükleme | Önce MinIO, sonra veritabanı | Veritabanı kaydı başarısızsa nesne silinir |
| Silme | Önce veritabanı, commit sonrası MinIO | Nesne sahipsiz kalır, loglanır; kullanıcı kırık görsel görmez |

## Görevler

- [ ] `FileStorage` için MinIO ve test uygulamalarını yaz
- [ ] Bucket oluşturma ve okuma politikasını ekle
- [ ] Dosya doğrulayıcıyı yaz
- [ ] `MediaService`: yükle, sil, sırala, kapak seç

Yetki kontrolü Faz 4'teki `AccessPolicy` hazır olunca `MediaService`'e eklenir.

## Bitti Sayılması İçin

- [ ] Yüklenen görsel adresinden okunabiliyor, silinince okunamıyor
- [ ] Uzantısı `.jpg` yapılmış metin dosyası reddediliyor
- [ ] Boyut ve adet sınırları uygulanıyor
- [ ] Veritabanı hatasında MinIO'da sahipsiz nesne kalmıyor
- [ ] `service` paketinde MinIO bağımlılığı yok (ArchUnit)
