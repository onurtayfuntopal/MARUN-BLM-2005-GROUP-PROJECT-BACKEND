# Faz 1 — Veritabanı

**Amaç:** Kuralların en alt katmanda da korunduğu PostgreSQL şeması.
**Önkoşul:** [Faz 0](00-setup.md)

## Genel Kurallar

- Şemayı yalnızca Flyway değiştirir. Hibernate sadece doğrular (`ddl-auto=validate`).
- `main`'e girmiş bir migration değiştirilmez, yenisi eklenir.
- Birincil anahtarlar `uuid`, para `numeric(12,2)`, gün `date`, an `timestamptz`.
- Enum değerleri `varchar` ve `CHECK` ile tutulur.
- Değişebilen tablolar (`BaseEntity`) `created_at`, `updated_at` ve `version` taşır. Aşağıda tekrar yazılmadı.
- `role_assignment`, `refresh_token` ve `payment` yalnızca `created_at` taşır; `amenity`, gece, indirim ve geçmiş tablolarında bu kolonlar yoktur.
- Kısıtlara anlamlı ad verilir (`uq_`, `ck_`, `fk_`, `ex_`, `ux_`). Business katmanı hatayı bu adlardan tanır.
- Rezervasyonu olan kayıtlar silinmez, `PASSIVE` yapılır.

## Tablolar

### Otel

| Tablo | Kolonlar | Kısıtlar |
| --- | --- | --- |
| `hotel_chain` | id, name, status | `name` benzersiz |
| `hotel` | id, chain_id, name, city, city_key, address, phone, email, star_rating, check_in_time, check_out_time, status | (chain_id, name) benzersiz; yıldız 1–5; telefon ve e-posta boş olabilir |
| `room_type` | id, hotel_id, name, description, base_price, capacity, status | (hotel_id, name) benzersiz; fiyat > 0; kapasite 1–7 |
| `room` | id, hotel_id, room_type_id, room_number, floor, status | (hotel_id, room_number) benzersiz; durum `ACTIVE`, `OUT_OF_SERVICE` veya `PASSIVE` |
| `amenity` | id, name | `name` benzersiz |
| `room_type_amenity` | room_type_id, amenity_id | Bileşik birincil anahtar |
| `media_file` | id, hotel_id, room_type_id?, object_key, content_type, size_bytes, sort_order, is_cover | `object_key` benzersiz; `room_type_id` boşsa görsel otele aittir; otel ve oda tipi başına en fazla bir kapak |

`city_key`, şehrin küçük harfli ve Türkçe karakterleri sadeleştirilmiş halidir. "İzmir", "izmir" ve "IZMIR" aynı sonucu verir.

### Kimlik

| Tablo | Kolonlar | Kısıtlar |
| --- | --- | --- |
| `user_account` | id, email, password_hash, full_name, phone, status, must_change_password | `lower(email)` benzersiz |
| `role_assignment` | id, user_id, role, chain_id?, hotel_id? | Rol–kapsam `CHECK`; aynı atama tekrar edemez (`UNIQUE NULLS NOT DISTINCT`) |
| `refresh_token` | id, user_id, token_hash, expires_at, revoked_at? | `token_hash` benzersiz |

Rol–kapsam kuralı:

| Rol | chain_id | hotel_id |
| --- | --- | --- |
| `SUPER_ADMIN`, `CUSTOMER` | boş | boş |
| `CHAIN_ADMIN` | dolu | boş |
| `HOTEL_MANAGER`, `RECEPTIONIST` | boş | dolu |

### Misafir ve rezervasyon

| Tablo | Kolonlar | Kısıtlar |
| --- | --- | --- |
| `guest` | id, chain_id, user_id?, full_name, email, phone | `user_id` doluysa (chain_id, user_id) benzersiz |
| `reservation` | id, code, hotel_id, room_type_id, room_id, guest_id, check_in_date, check_out_date, guest_count, status, subtotal, total_price, hold_expires_at?, actual_check_in_at?, actual_check_out_at?, cancelled_at?, created_by | `code` benzersiz; çıkış > giriş; tutarlar ≥ 0; kişi sayısı > 0; durumun gerektirdiği zaman alanı dolu |
| `reservation_night` | reservation_id, night_date, base_price, season_multiplier, occupancy_multiplier, price | (reservation_id, night_date) birincil anahtar |
| `reservation_adjustment` | id, reservation_id, rule_type, multiplier, amount | Tutar toplama etkidir, indirimde negatiftir; kural türü rezervasyon başına bir kez |
| `reservation_history` | id, reservation_id, from_status?, to_status, changed_by?, changed_at, note? | Yalnızca ekleme yapılır; sistem işlemlerinde `changed_by` boştur |
| `payment` | id, reservation_id, type, amount, status, provider_ref?, idempotency_key | Tür `CHARGE` veya `REFUND`; durum `SUCCEEDED` veya `DECLINED`; tutar > 0; `idempotency_key` benzersiz; kart bilgisi kolonu yok |

`reservation.room_type_id` satılan tiptir. Personel misafiri üst tipte bir odaya alsa da değişmez.

### Fiyat kuralı

| Tablo | Kolonlar | Kısıtlar |
| --- | --- | --- |
| `pricing_rule` | id, chain_id, hotel_id?, type, threshold?, start_month?, end_month?, multiplier, active | Çarpan > 0; `SEASON` için aylar, diğer türler için eşik zorunlu; aynı kapsam, tür ve eşikte tek aktif kural |

Başlangıç ayı bitişten büyükse sezon yıl sonunu aşar (örneğin 12–2). Çakışan sezonları Faz 5'te servis engeller.

## Kritik Kısıtlar

**Çifte rezervasyon engeli** (`btree_gist` eklentisi gerekir):

```sql
EXCLUDE USING gist (
    room_id WITH =,
    daterange(check_in_date, check_out_date, '[)') WITH &&
) WHERE (status IN ('PENDING', 'CONFIRMED', 'CHECKED_IN'))
```

- `[)` aralığı sayesinde çıkış günü yeni misafir girebilir.
- `CHECKED_OUT`, `CANCELLED` ve `NO_SHOW` odayı tutmaz. Erken çıkışta kalan geceler satışa açılır.

**Odada tek misafir:** `CHECKED_IN` durumundaki kayıtlar için `room_id` üzerinde kısmi benzersiz indeks. Önceki misafir çıkmadan yenisi giriş yapamaz.

**Otel tutarlılığı:** Bileşik yabancı anahtarlar, oda ile oda tipinin ve rezervasyon ile odasının aynı otele, otel fiyat kuralının da doğru zincire ait olmasını garanti eder. Misafirin otelin zincirine ait olması Faz 5'te serviste kontrol edilir.

## İndeksler

| Tablo | İndeks | Kullanım |
| --- | --- | --- |
| `hotel` | city_key | Şehir araması |
| `reservation` | (hotel_id, check_in_date) | Günlük giriş listesi |
| `reservation` | guest_id | Rezervasyon geçmişi |
| `reservation` | hold_expires_at, yalnızca `PENDING` | Süre dolumu işi |
| `guest` | (chain_id, lower(email)) | Misafir arama |

Diğer yabancı anahtar kolonları da indekslenir; eksik kalanı bir test yakalar.

## Migration Sırası

Dosyalar `src/main/resources/db/migration` altındadır:

1. `V1__hotel.sql` — eklenti, otel ve görsel tabloları
2. `V2__identity.sql` — kimlik tabloları
3. `V3__reservation.sql` — misafir, rezervasyon ve ödeme tabloları, kritik kısıtlar
4. `V4__pricing.sql` — fiyat kuralları
5. `V5__amenities.sql` — sabit özellik listesi (Wi-Fi, klima vb.)

Testler: `DatabaseSchemaTests`.

## Bitti Sayılması İçin

- [x] Migration'lar boş veritabanında hatasız çalışıyor
- [x] Aynı odada çakışan iki aktif rezervasyon reddediliyor
- [x] Çıkış günü başlayan yeni rezervasyon kabul ediliyor
- [x] İptal edilen rezervasyonun tarihleri yeniden satılabiliyor
- [x] Kapsamsız `HOTEL_MANAGER` ataması reddediliyor
- [x] Başka otelin oda tipine bağlı oda reddediliyor
