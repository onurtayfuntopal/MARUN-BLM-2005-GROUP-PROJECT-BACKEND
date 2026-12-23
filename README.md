# MARUN BLM 2005 Grup Projesi — Otel Zinciri ve Dinamik Rezervasyon Sistemi

Birden fazla şubesi olan otel zincirlerinin odalarını, misafirlerini, rezervasyonlarını ve **dinamik fiyatlandırmasını** yöneten sistem. Backend **Java 25 + Spring Boot** ile nesne yönelimli programlama (OOP) prensiplerine göre yazılmıştır ve yalnızca REST API sunar. Arayüz ayrı bir **Next.js** uygulamasıdır: [MARUN-BLM-2005-GROUP-PROJECT-FRONTEND](https://github.com/onurtayfuntopal/MARUN-BLM-2005-GROUP-PROJECT-FRONTEND).

**Durum:** Faz 0–7 tamamlandı.

---

## Temel Özellikler

- **Otel zinciri yönetimi:** Zincirler, oteller, oda tipleri, odalar, olanaklar ve otel/oda görselleri.
- **Dinamik fiyatlandırma:** Sezon, doluluk, erken rezervasyon, uzun konaklama ve sadakat kuralları; gece gece fiyat dökümü.
- **Rezervasyon yaşam döngüsü:** Müsaitlik araması, oluşturma, değiştirme, oda değiştirme, iptal, check-in, check-out ve gelmedi (`NO_SHOW`).
- **Ödeme (simülasyon):** Ödeme ve iade kayıtları tutulur, kart bilgisi alınmaz. 15 dakikada ödenmeyen rezervasyon otomatik iptal edilir.
- **Misafir yönetimi:** Zincire özel misafir kayıtları ve rezervasyon geçmişi.
- **Rol ve kapsam bazlı yetki:** JWT oturumu, beş rol, zincir/otel kapsamı.
- **Raporlar:** Gece gece doluluk ve ay bazında gelir.
- **Rezervasyon belgesi:** Arayüzde QR kodlu PDF.

---

## Sistem Mimarisi

![Sistem mimarisi](sunum-diyagramlari/1-sistem-mimarisi.png)

Diyagram sunucu kurulumunu gösterir. Tarayıcı Java API'ye doğrudan erişmez; istekler Next.js sunucusundan geçer (BFF, Backend for Frontend) ve oturum token'ları `HttpOnly` çerezlerde durur. Dışarıya yalnızca Nginx gateway açılır; görseller gateway üzerinden MinIO'dan salt okunur sunulur. Yerel geliştirmede gateway yoktur.

| Bölüm | Teknolojiler |
| --- | --- |
| Backend | Java 25, Spring Boot, Spring Security, Spring Data JPA, Flyway, Maven |
| Arayüz | Next.js 16, React 19, TypeScript, Tailwind CSS, Zod |
| Veri | PostgreSQL 17, MinIO |
| Altyapı | Docker Compose, Nginx, GitHub Actions |
| Test | JUnit, Testcontainers, ArchUnit, Playwright |

---

## Backend Katmanları

![Backend katmanlı mimarisi](sunum-diyagramlari/2-backend-katmanlari.png)

- `domain` diğer katmanlara ve Spring'e bağımlı değildir (JPA anotasyonlarını kullanır).
- `web` yalnızca servisleri çağırır, repository'ye erişmez; entity yerine DTO döner.
- `service` depolamayı yalnızca `FileStorage` arayüzü üzerinden kullanır; MinIO SDK yalnızca `storage` paketindedir.
- Bu kuralların çoğu [`ArchitectureTests`](src/test/java/com/marun/hotel/ArchitectureTests.java) ile zorunlu tutulur.

---

## OOP Tasarımı

| Prensip | Projedeki karşılığı |
| --- | --- |
| Kalıtım | `AbstractEntity` → `BaseEntity` / `CreatedEntity` |
| Çok biçimlilik (Strategy) | `PricingRule` arayüzü ve beş fiyat kuralı |
| Soyutlama | `FileStorage`, `PaymentGateway` arayüzleri |
| Kapsülleme | Rezervasyon durumu yalnızca `Reservation` sınıfının metotlarıyla değişir |

### Sınıf modeli

![Sınıf modeli](sunum-diyagramlari/3-sinif-modeli.png)

### Strategy deseni ve arayüzler

![Strategy ve arayüzler](sunum-diyagramlari/4-strategy-ve-arayuzler.png)

---

## Rezervasyon Akışı ve Dinamik Fiyat

![Rezervasyon akışı ve fiyat örneği](sunum-diyagramlari/5-rezervasyon-akisi.png)

Örnek verideki zincir kuralları:

| Kural | Uygulandığı yer | Çarpan |
| --- | --- | --- |
| Yaz sezonu (haziran–ağustos) | Her gece | 1.30 |
| Doluluk %80 ve üzeri | Her gece | 1.25 |
| 30 gün veya daha erken rezervasyon | Toplam | 0.90 |
| 7 gece veya daha uzun konaklama | Toplam | 0.92 |
| Aynı zincirde en az 3 tamamlanmış konaklama | Toplam | 0.95 |

Kurallar veritabanında tutulur ve arayüzden yönetilir. Bir otelde bir türün kendi kuralı varsa o tür için zincir kuralı uygulanmaz. Gecelik fiyatlar rezervasyonla birlikte saklanır; sonraki kural değişiklikleri eski kayıtları etkilemez.

Onaylı rezervasyon, girişe 48 saat veya daha fazla varsa tam iadeyle iptal edilir; daha geç iptalde ve `NO_SHOW` durumunda ilk gecenin ücreti kesilir. Aynı odanın çakışan tarihlerde iki kez satılmasını PostgreSQL `EXCLUDE` kısıtı engeller.

---

## Roller

| Rol | Kapsam | Yapabildikleri |
| --- | --- | --- |
| `SUPER_ADMIN` | Tüm sistem | Zincir açar, zincir admini atar |
| `CHAIN_ADMIN` | Kendi zinciri | Otel açar, müdür atar, fiyat kuralı ve zincir raporu yönetir |
| `HOTEL_MANAGER` | Atandığı oteller | Oda, görsel, personel, otel fiyatı ve raporu yönetir |
| `RECEPTIONIST` | Atandığı otel | Rezervasyon, check-in/out ve misafir kaydı yapar |
| `CUSTOMER` | Kendi verisi | Arama, rezervasyon, iptal yapar; geçmişini görür |

---

## Proje Yapısı

```text
MARUN-BLM-2005-GROUP-PROJECT-BACKEND/
├── docker/gateway/          # Sunucu için Nginx ayarı
├── docker/minio/            # Kaynak koddan derlenen MinIO imajı
├── docker/postgres/         # Sürümü sabitlenmiş PostgreSQL imajı
├── sunum-diyagramlari/      # Bu dosyadaki diyagramlar (PNG ve HTML)
├── src/main/java/com/marun/hotel/
│   ├── domain/              # Entity'ler, iş kuralları, fiyatlandırma, arayüzler
│   ├── persistence/         # Repository'ler ve sorgular
│   ├── storage/             # MinIO erişimi
│   ├── payment/             # Simüle ödeme sağlayıcısı
│   ├── security/            # Kimlik ve yetkilendirme
│   ├── service/             # İş akışları ve transaction'lar
│   ├── web/                 # REST controller'ları
│   └── config/              # Spring yapılandırması
├── src/main/resources/      # Ayarlar, migration'lar ve örnek veri
├── src/test/
├── docker-compose.yml       # Yerel kurulum
├── docker-compose.prod.yml  # Sunucu ayarları
├── deploy.sh                # Sunucuda güncelleme
├── Dockerfile               # Backend imajı
└── pom.xml
```

---

## Kurulum ve Çalıştırma

### Gereksinimler

- Docker Desktop (çalışır durumda)
- Backend geliştirmek için JDK 25
- Arayüz geliştirmek için Node.js 24 veya üzeri

Maven kurmak gerekmez. Komutlar PowerShell içindir; macOS ve Linux'ta `.\mvnw.cmd` yerine `./mvnw` kullanın.

Arayüz reposu bu reponun yanına klonlanmalıdır (farklı bir yer için `.env`'de `FRONTEND_PATH` verilir):

```text
blm-2005-group-project/
├── MARUN-BLM-2005-GROUP-PROJECT-BACKEND/
└── MARUN-BLM-2005-GROUP-PROJECT-FRONTEND/
```

Önce ayar dosyasını oluşturun ve içindeki şifreleri değiştirin:

```powershell
Copy-Item .env.example .env
```

### Her şeyi Docker'da çalıştırma

```powershell
docker compose --profile app up -d --build
```

İlk seferde MinIO kaynak koddan derlendiği için birkaç dakika sürer. Arayüz: <http://localhost:3000>. Örnek veri `dev` profilinde yüklenir; örnek hesaplar:

| Rol | E-posta |
| --- | --- |
| Süper admin | `admin@marun.test` |
| Zincir admini (Lale) | `lale.admin@marun.test` |
| Otel müdürü (Lale Taksim) | `taksim.mudur@marun.test` |
| Resepsiyon (Lale Taksim) | `taksim.resepsiyon@marun.test` |
| Müşteri | `musteri@marun.test` |

Hepsinin şifresi `Hotel.2026`; yalnızca geliştirme verisi içindir.

Durdurma (veriler korunur):

```powershell
docker compose --profile app down
```

### Backend geliştirme

```powershell
docker compose up -d --build     # yalnızca PostgreSQL ve MinIO
.\mvnw.cmd spring-boot:run
```

IDE'den çalıştırırken `HotelApplication` için aktif profili `dev` yapın. Arayüzü geliştirme modunda çalıştırmak için [arayüz reposunun README dosyasına](https://github.com/onurtayfuntopal/MARUN-BLM-2005-GROUP-PROJECT-FRONTEND#readme) bakın.

| Adres | İçerik |
| --- | --- |
| <http://localhost:8080/actuator/health> | Sağlık durumu |
| <http://localhost:8080/swagger-ui.html> | API dokümanı (yalnızca `dev` profili) |
| <http://localhost:9001> | MinIO konsolu |
| `localhost:5433` | PostgreSQL |

Port çakışırsa `.env` içindeki port değerlerini değiştirin. Veritabanı ilk kez oluştuktan sonra `.env`'deki şifreyi değiştirmek mevcut veritabanını etkilemez.

### Testler

Docker açık ve MinIO imajı derlenmiş olmalı:

```powershell
.\mvnw.cmd verify
```

Uçtan uca testler arayüz reposundadır (`npm run e2e`).

### Sunucuya kurulum

`.env.prod.example` dosyasını `.env` olarak kopyalayıp doldurun, sonra:

```bash
./deploy.sh
```

Betik iki repoyu günceller ve servisleri `docker-compose.prod.yml` ile birlikte yeniden kurar.

---

## Ekip Üyeleri

| Ad Soyad | Öğrenci No | Sorumluluk Alanı |
| --- | --- | --- |
| Onur Tayfun Topal | 170425022 | Sistem Mimarisi, Model Katmanı & Kullanıcı Arayüzü |
| Mehmet Ali Kayık | 170425007 | Dinamik Fiyatlandırma Motoru |
| Koray Çiftçi | 171424001 | Rezervasyon ve Otel Servisleri |
