# Faz 0 — Kurulum ve Altyapı

**Amaç:** Her ekip üyesinin aynı ortamı aynı komutlarla çalıştırabilmesi.
**Önkoşul:** JDK 25 ve Docker. Maven kurmak gerekmez, Maven Wrapper kullanılır. Arayüz geliştirenler için Faz 7'de Node.js gerekir.

## Bağımlılıklar

| Bağımlılık | Amaç | Kullanıldığı faz |
| --- | --- | --- |
| Spring Boot Web, Validation | REST API ve girdi doğrulama | 6 |
| Spring Boot Data JPA | Entity ve repository | 2 |
| Spring Boot Security, OAuth2 Resource Server | Şifreleme, JWT üretme ve doğrulama | 4, 6 |
| Spring Boot Actuator | Sağlık kontrolü | 0 |
| PostgreSQL JDBC Driver | Veritabanı bağlantısı | 1 |
| Flyway (PostgreSQL modülüyle) | Şema sürümleme | 1 |
| MinIO Java SDK, `okhttp-jvm` | Nesne depolama | 3 |
| springdoc-openapi | Swagger arayüzü | 6 |
| Spring Boot Test, Testcontainers | Gerçek PostgreSQL ve MinIO ile test | 1+ |
| ArchUnit | Katman kurallarını test etme | 2+ |

Spring Boot'un yönettiği sürümler elle yazılmaz. Diğerleri `pom.xml` içinde sabitlenir. Java hedef sürümü 25'tir (LTS). Daha eski bir JDK ile proje derlenmez.

`okhttp-jvm`, MinIO SDK'nın Maven'da eksik kalan bağımlılığıdır. SDK güncellenirse sürümü birlikte güncellenir.

## Docker Compose

| Servis | Port | Not |
| --- | --- | --- |
| `postgres` | 5433 | `docker/postgres` imajı (sabit sürüm ve sağlık kontrolü); kalıcı volume |
| `minio` | 9000 (API), 9001 (konsol) | Kaynak koddan derlenir; kalıcı volume, healthcheck |
| `backend` | 8080 | `app` profiliyle; geliştirirken IDE'den çalıştırılır |
| `frontend` | 3000 | `app` profiliyle; yandaki arayüz reposundan (`FRONTEND_PATH`) derlenen Next.js `standalone` imajı, backend'e `web` ağı üzerinden bağlanır |

- İmajlarda `latest` kullanılmaz, sürüm sabitlenir. PostgreSQL 15 veya üzeri gerekir.
- Portlar `.env` ile değiştirilebilir. PostgreSQL, makinedeki başka bir kurulumla çakışmasın diye 5433'tedir.

### MinIO imajı

**Karar:** MinIO kaynak koddan derlenir.

**Neden:** MinIO'nun GitHub deposu 25 Nisan 2026'da arşivlendi ve topluluk sürümü yalnızca kaynak kod olarak dağıtılıyor. 16 Aralık 2026'da `minio/minio` imajı Docker Hub'dan ve Quay'den çekilemedi. Deponun kendi `Dockerfile`'ı da bu imajı temel aldığı için kullanılamaz; projeye kendi `Dockerfile`'ımız eklenir.

| Konu | Karar |
| --- | --- |
| Yer | `docker/minio/Dockerfile` |
| Sürüm | `RELEASE.2025-10-15T17-29-55Z` (son sürüm) |
| Commit | `9e49d5e7a648f00e26f2246f4dc28e6b07f8c84a`; derleme bu commit'i doğrular |
| 1. aşama | Resmi `golang` imajında (Go 1.24) kaynak kod derlenir |
| 2. aşama | Küçük bir Linux imajına yalnızca `minio` dosyası ve sağlık kontrolü aracı kopyalanır; root olmayan kullanıcıyla çalışır |
| İmaj adı | `marun-hotel/minio`, etiketi MinIO sürümü |
| Dağıtım | Herkes Docker Compose ile kendi makinesinde derler; imaj bir registry'ye gönderilmez |
| Testler ve CI | Testcontainers aynı imajı kullanır; CI imajı testlerden önce derler ve önbelleğe alır |

- İlk derleme internet gerektirir ve sonrakilerden uzun sürer. Sonrasında Docker önbelleği kullanılır.
- **Güvenlik:** Depo arşivlendiği için yeni güvenlik düzeltmesi gelmez. Geliştirme ve sunum için kabul edilir; portlar yalnızca `127.0.0.1`'e açılır.
- **Lisans:** AGPL v3. Kaynak kod değiştirilmeden, ayrı bir servis olarak kullanılır.
- **Yedek plan:** Derleme sürdürülemezse S3 uyumlu başka bir sunucuya geçilir. İş katmanı `FileStorage` arayüzü sayesinde etkilenmez.

## Yapılandırma

Gizli değerler repoya girmez. `.env.example` commit edilir, `.env` `.gitignore`'a eklenir.

| Değişken | Açıklama |
| --- | --- |
| `DB_NAME`, `DB_USER`, `DB_PASSWORD`, `DB_PORT` | PostgreSQL |
| `DB_URL` | İsteğe bağlı; verilmezse yukarıdakilerden oluşturulur |
| `MINIO_ACCESS_KEY`, `MINIO_SECRET_KEY`, `MINIO_PORT`, `MINIO_CONSOLE_PORT` | MinIO |
| `BACKEND_PORT` | Docker'da çalışan backend |
| `MINIO_ENDPOINT`, `MINIO_BUCKET` | Backend'in MinIO adresi (varsayılan `http://localhost:9000`, Docker içinde `http://minio:9000`) ve bucket (varsayılan `hotel-media`) |
| `MEDIA_PUBLIC_BASE_URL` | Görsellerin tarayıcıdan erişilen adresi (varsayılan `http://localhost:9000`) |
| `JWT_SECRET` | Access token imza anahtarı, en az 32 karakter; varsayılanı yok, verilmezse uygulama açılmaz |
| `SUPER_ADMIN_EMAIL`, `SUPER_ADMIN_PASSWORD` | İsteğe bağlı; sistemde hiç süper admin yoksa açılışta bu hesap oluşturulur |
| `app.jobs.enabled` | Zamanlanmış işler (ödeme süresi dolan rezervasyonları her dakika iptal eden iş); varsayılan `true`, testlerde `false` |
| `TRUSTED_PROXIES` | `X-Forwarded-For` başlığına güvenilen adresler (Next.js sunucusu), IP veya CIDR, virgülle; uygulamada varsayılan `127.0.0.1,::1`, Docker Compose'da Next.js konteynerinin sabit adresi `172.31.250.3` |
| `FRONTEND_PORT` | Docker'da çalışan arayüz (varsayılan 3000) |
| `FRONTEND_PATH` | Arayüz reposunun klasörü (varsayılan `../MARUN-BLM-2005-GROUP-PROJECT-FRONTEND`) |
| `COOKIE_SECURE` | Oturum çerezlerinde `Secure` bayrağı; Docker Compose'da yerel HTTP için `false`, HTTPS arkasında `true` |

Varsayılan ayarlar canlı ortam için güvenlidir. Swagger, ayrıntılı sağlık bilgisi ve ileride örnek veri yalnızca `dev` profilinde açılır. Testler varsayılan ayarlarla ve Testcontainers ile çalışır.

## Paket Yapısı

```text
src/main/java/com/marun/hotel/
├── domain/        # Faz 2'de: common, hotel, guest, reservation, pricing, identity, media
├── persistence/   # repository arayüzleri ve sorgular
├── storage/       # MinioFileStorage
├── security/      # token, şifreleme, kapsam kontrolü
├── service/       # iş kuralları, fiyatlandırma, zamanlanmış işler
├── web/           # controller, DTO, hata yönetimi
└── config/        # Spring yapılandırması
src/main/resources/db/migration/   # Flyway dosyaları
src/test/java/com/marun/hotel/
docker/minio/Dockerfile
docker/postgres/Dockerfile
Dockerfile                         # backend
```

## Görevler

- [x] `docker/minio/Dockerfile` dosyasını yaz ve Compose'a bağla
- [x] Derlenen MinIO'da bucket oluşturma, yükleme, herkese açık okuma ve silmeyi dene
- [x] Maven projesini ve wrapper'ı oluştur
- [x] Mevcut `src/model` sınıflarını `domain` paketine taşı; davranış değişikliği Faz 2'de yapılır
- [x] Docker Compose, `.env.example` ve profilleri ekle
- [x] `.gitignore`'a `target/` ve `.env` ekle
- [x] GitHub Actions ile her PR'da derleme ve test çalıştır
- [x] `REQUIREMENTS.md` içindeki "harici kütüphane yok" ve "bellekte saklanır" maddelerini yeni kararlara göre güncelle
- [x] `README.md` içindeki mimari ve kurulum bölümlerini güncelle

## Bitti Sayılması İçin

- [x] Temiz bir klonda `docker compose up -d --build` sonrası iki servis de sağlıklı
- [x] `./mvnw verify` başarılı
- [x] `/actuator/health` `UP` dönüyor
- [x] Repoda gizli değer yok
