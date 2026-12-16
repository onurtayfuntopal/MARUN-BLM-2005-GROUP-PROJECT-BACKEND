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
    UI["Kullanıcı Arayüzü (CLI / GUI)"]
    Controller["Uygulama Kontrolcüsü"]
    HotelSvc["Otel ve Oda Servisi"]
    ResSvc["Rezervasyon Servisi"]
    PriceEngine["Dinamik Fiyatlandırma Motoru"]
    GuestSvc["Müşteri Servisi"]
    Repo["Veri Katmanı (Bellek / Dosya / Veritabanı)"]

    UI --> Controller
    Controller --> HotelSvc
    Controller --> ResSvc
    Controller --> GuestSvc
    ResSvc --> HotelSvc
    ResSvc --> PriceEngine
    HotelSvc --> Repo
    ResSvc --> Repo
    GuestSvc --> Repo
```

---

## Sınıf Diyagramı (OOP Tasarımı)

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

## Önerilen Proje Yapısı

```text
MARUN-BLM-2005-GROUP-PROJECT/
├── src/
│   ├── model/          # HotelChain, Hotel, Room, Guest, Reservation
│   ├── service/        # HotelService, ReservationService, DynamicPricingEngine
│   ├── repository/     # Veri saklama ve erişim sınıfları
│   └── Main.java       # Uygulama giriş noktası
├── README.md
├── REQUIREMENTS.md
└── .gitignore
```

---

## Kurulum ve Çalıştırma

### Gereksinimler

- Java Development Kit (JDK) 17 veya üzeri

### Derleme ve Çalıştırma

```bash
# Depoyu klonlayın
git clone <repo-url>
cd MARUN-BLM-2005-GROUP-PROJECT

# Kaynak kodları derleyin
javac -encoding UTF-8 -d out -sourcepath src src/Main.java

# Uygulamayı çalıştırın
java -cp out Main
```

---

## Ekip Üyeleri

| Ad Soyad | Öğrenci No | Sorumluluk Alanı |
| --- | --- | --- |
| Onur Tayfun Topal | 170425022 | Sistem Mimarisi, Model Katmanı & Kullanıcı Arayüzü |
| Mehmet Ali Kayık | 170425007 | Dinamik Fiyatlandırma Motoru |
| Koray Çiftçi | 171424001 | Rezervasyon ve Otel Servisleri |
