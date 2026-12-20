# MARUN BLM 2005 Grup Projesi — Otel Zinciri ve Dinamik Rezervasyon Sistemi

Java ile geliştirilen **Otel Zinciri ve Dinamik Rezervasyon Sistemi**, birden fazla şubeye sahip bir otel zincirinin oda envanterini, müşteri kayıtlarını, doluluk oranına ve sezona göre değişen **dinamik fiyatlandırma** kurallarını ve rezervasyon süreçlerini nesne yönelimli programlama (OOP) prensipleriyle yönetmek için tasarlanmıştır.

---

## Temel Özellikler

- **Otel Zinciri Yönetimi:** Birden fazla otel şubesinin, oda kategorilerinin ve kapasitelerinin merkezi yönetimi.
- **Dinamik Fiyatlandırma Motoru:** Doluluk oranı, sezon, erken rezervasyon ve konaklama süresine göre anlık fiyat hesaplama.
- **Rezervasyon Yaşam Döngüsü:** Müsaitlik kontrolü, rezervasyon oluşturma, güncelleme, iptal, check-in ve check-out işlemleri.
- **Müşteri Yönetimi:** Misafir profilleri, rezervasyon geçmişi ve sadakat/indirim desteği.

---

## Sistem Mimarisi

```mermaid
flowchart TD
    UI["Next.js arayüzü (BFF)"]
    API["Presentation: REST API"]
    SEC["Security: JWT, rol ve kapsam"]
    SVC["Business: servisler, dinamik fiyatlandırma"]
    DOM["Domain: entity ve iş kuralları"]
    REPO["Persistence"]
    STO["Storage"]
    PG[("PostgreSQL")]
    MIN[("MinIO")]

    UI --> SEC
    SEC --> API
    API --> SVC
    SVC --> DOM
    SVC --> REPO
    SVC --> STO
    REPO --> PG
    STO --> MIN
```

Java yalnızca REST API sunan backend'dir; ekranlar Next.js ile yazılır. Ayrıntılar ve faz planı: [docs/README.md](docs/README.md). Şu an **Faz 0 (kurulum)** ve **Faz 1 (veritabanı)** tamamlandı.

---

## Sınıf Diyagramı (OOP Tasarımı)

> Mevcut modeli gösterir. Faz 2'de [hedef veri modeline](docs/ARCHITECTURE.md#4-veri-modeli) geçilecek.

```mermaid
classDiagram
    class HotelChain {
        -String name
        -List~Hotel~ hotels
        +addHotel(Hotel hotel) void
        +findHotelsByCity(String city) List~Hotel~
        +getTotalOccupancyRate(LocalDate date) double
    }

    class Hotel {
        -String hotelId
        -String name
        -String city
        -List~Room~ rooms
        +addRoom(Room room) void
        +getAvailableRooms(LocalDate checkIn, LocalDate checkOut) List~Room~
        +getOccupancyRate(LocalDate date) double
    }

    class Room {
        -String roomNumber
        -RoomType type
        -BigDecimal basePrice
        -int capacity
        +isAvailable(LocalDate checkIn, LocalDate checkOut) boolean
    }

    class Guest {
        -String guestId
        -String fullName
        -String email
        -String phone
        +getReservationHistory() List~Reservation~
    }

    class Reservation {
        -String reservationId
        -Guest guest
        -Hotel hotel
        -Room room
        -LocalDate checkInDate
        -LocalDate checkOutDate
        -BigDecimal totalPrice
        -ReservationStatus status
        +confirm() void
        +cancel() void
        +checkIn() void
        +checkOut() void
    }

    class DynamicPricingEngine {
        +calculatePrice(Room room, double occupancyRate, LocalDate checkIn, LocalDate checkOut) double
        -getSeasonMultiplier(LocalDate date) double
        -getOccupancyMultiplier(double occupancyRate) double
    }

    HotelChain "1" *-- "many" Hotel : içerir
    Hotel "1" *-- "many" Room : barındırır
    Guest "1" --> "many" Reservation : oluşturur
    Reservation "many" --> "1" Room : rezerve eder
    Reservation ..> DynamicPricingEngine : fiyat hesaplar
```

---

## Dinamik Rezervasyon Akışı

```mermaid
sequenceDiagram
    actor M as Misafir
    participant UI as Arayüz
    participant RS as Rezervasyon Servisi
    participant HS as Otel Servisi
    participant PE as Dinamik Fiyatlandırma Motoru

    M->>UI: Şehir, tarih ve oda tipi arar
    UI->>HS: Müsait odaları sorgula
    HS-->>UI: Müsait odalar ve doluluk oranı
    UI->>PE: Dinamik fiyat hesapla
    PE-->>UI: Güncel fiyat teklifi
    UI-->>M: Oda seçenekleri ve fiyatları göster
    M->>UI: Oda seçer ve rezervasyonu onaylar
    UI->>RS: Rezervasyon oluştur
    RS->>HS: Odayı rezerve olarak işaretle
    RS-->>UI: Rezervasyon onayı ve kodu
    UI-->>M: Onay bilgisi görüntülenir
```

---

## Rezervasyon Yaşam Döngüsü

```mermaid
stateDiagram-v2
    [*] --> Pending : Rezervasyon Talebi
    Pending --> Confirmed : Onaylandı
    Pending --> Cancelled : İptal Edildi
    Confirmed --> CheckedIn : Giriş Yapıldı (Check-in)
    Confirmed --> Cancelled : İptal Edildi
    CheckedIn --> CheckedOut : Çıkış Yapıldı (Check-out)
    CheckedOut --> [*]
    Cancelled --> [*]
```

---

## Proje Yapısı

```text
MARUN-BLM-2005-GROUP-PROJECT-BACKEND/
├── docker/minio/            # Kaynak koddan derlenen MinIO imajı
├── docker/postgres/         # Sürümü sabitlenmiş PostgreSQL imajı
├── docs/                    # Mimari ve faz dokümanları
├── src/main/java/com/marun/hotel/
│   ├── domain/              # HotelChain, Hotel, Room, Guest, Reservation
│   ├── persistence/         # Repository'ler
│   ├── storage/             # MinIO erişimi
│   ├── security/            # Kimlik ve yetkilendirme
│   ├── service/             # İş kuralları, fiyatlandırma
│   ├── web/                 # REST controller'ları
│   └── config/              # Spring yapılandırması
├── src/main/resources/      # Ayarlar ve veritabanı migration'ları
├── src/test/
├── docker-compose.yml
├── Dockerfile               # Backend imajı
└── pom.xml
```

---

## Kurulum ve Çalıştırma

### Gereksinimler

- JDK 25
- Docker Desktop (çalışır durumda)
- Arayüz geliştirmek için Node.js 24 veya üzeri (Faz 7'den itibaren)

Maven kurmak gerekmez. Komutlar PowerShell içindir; macOS ve Linux'ta `.\mvnw.cmd` yerine `./mvnw` kullanın.

### İlk kurulum

1. Ayar dosyasını oluşturun ve içindeki şifreleri değiştirin:

   ```powershell
   Copy-Item .env.example .env
   ```

2. PostgreSQL ve MinIO'yu başlatın. İlk seferde MinIO kaynak koddan derlendiği için birkaç dakika sürer:

   ```powershell
   docker compose up -d --build
   ```

3. Backend'i başlatın:

   ```powershell
   .\mvnw.cmd spring-boot:run
   ```

IDE'den çalıştırırken `HotelApplication` için aktif profili `dev` yapın.

| Adres | İçerik |
| --- | --- |
| <http://localhost:8080/actuator/health> | Sağlık durumu |
| <http://localhost:8080/swagger-ui.html> | API dokümanı |
| <http://localhost:9001> | MinIO konsolu |
| `localhost:5433` | PostgreSQL |

### Diğer komutlar

Testler (Docker açık ve MinIO imajı derlenmiş olmalı):

```powershell
.\mvnw.cmd verify
```

Backend ve arayüz dahil her şeyi Docker'da çalıştırma (arayüz: <http://localhost:3000>; örnek hesaplar ve sunum akışı [docs/DEMO.md](docs/DEMO.md)'de). Arayüz ayrı repodadır: [MARUN-BLM-2005-GROUP-PROJECT-FRONTEND](https://github.com/onurtayfuntopal/MARUN-BLM-2005-GROUP-PROJECT-FRONTEND). Bu reponun yanına klonlanmalıdır:

```text
blm-2005-group-project/
├── MARUN-BLM-2005-GROUP-PROJECT-BACKEND/
└── MARUN-BLM-2005-GROUP-PROJECT-FRONTEND/
```

Farklı bir yer için `.env`'de `FRONTEND_PATH` verilir.

```powershell
docker compose --profile app up -d --build
```

Arayüzü geliştirme modunda çalıştırma ve uçtan uca testler için arayüz reposunun [README dosyası](https://github.com/onurtayfuntopal/MARUN-BLM-2005-GROUP-PROJECT-FRONTEND#readme).

Durdurma (veriler korunur):

```powershell
docker compose --profile app down
```

Port çakışırsa `.env` içindeki port değerlerini değiştirin. Veritabanı ilk kez oluştuktan sonra `.env`'deki şifreyi değiştirmek mevcut veritabanını etkilemez.

---

## Ekip Üyeleri

| Ad Soyad | Öğrenci No | Sorumluluk Alanı |
| --- | --- | --- |
| Onur Tayfun Topal | 170425022 | Sistem Mimarisi, Model Katmanı & Kullanıcı Arayüzü |
| Mehmet Ali Kayık | 170425007 | Dinamik Fiyatlandırma Motoru |
| Koray Çiftçi | 171424001 | Rezervasyon ve Otel Servisleri |
