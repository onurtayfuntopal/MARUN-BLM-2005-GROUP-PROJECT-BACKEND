-- Geliştirme için örnek veri. Yalnızca dev profilinde çalışır (application-dev.yaml).
-- Tekrar çalıştırılabilir: eksik olanı ekler, var olana dokunmaz. Dosya değişince Flyway yeniden çalıştırır.
-- Hesaplar ve roller Faz 4'te eklenecek.

-- Zincirler
INSERT INTO hotel_chain (name)
SELECT v.name
FROM (VALUES ('Lale Otelleri'), ('Martı Resort')) AS v(name)
WHERE NOT EXISTS (SELECT 1 FROM hotel_chain c WHERE c.name = v.name);

-- Oteller. city_key, CityKey.of(city) ile aynı olmalı; SeedDataTests bunu kontrol eder.
INSERT INTO hotel (chain_id, name, city, city_key, address, phone, email, star_rating)
SELECT c.id, v.name, v.city, v.city_key, v.address, v.phone, v.email, v.stars
FROM (VALUES
        ('Lale Otelleri', 'Lale Taksim', 'İstanbul', 'istanbul', 'Cumhuriyet Caddesi No: 10, Beyoğlu',
         '+90 212 555 01 01', 'taksim@lale.example', 5),
        ('Lale Otelleri', 'Lale Nilüfer', 'Bursa', 'bursa', 'Fatih Sultan Mehmet Bulvarı No: 22, Nilüfer',
         '+90 224 555 01 02', 'nilufer@lale.example', 4),
        ('Martı Resort', 'Martı Alsancak', 'İzmir', 'izmir', 'Kıbrıs Şehitleri Caddesi No: 5, Konak',
         '+90 232 555 02 01', 'alsancak@marti.example', 4),
        ('Martı Resort', 'Martı Bodrum', 'Muğla', 'mugla', 'Neyzen Tevfik Caddesi No: 40, Bodrum',
         '+90 252 555 02 02', 'bodrum@marti.example', 5)
     ) AS v(chain, name, city, city_key, address, phone, email, stars)
JOIN hotel_chain c ON c.name = v.chain
WHERE NOT EXISTS (SELECT 1 FROM hotel h WHERE h.chain_id = c.id AND h.name = v.name);

-- Her otelde beş oda tipi
INSERT INTO room_type (hotel_id, name, description, base_price, capacity)
SELECT h.id, t.name, t.description, t.base_price, t.capacity
FROM hotel h
CROSS JOIN (VALUES
        ('Tek Kişilik', 'Tek kişilik yatak, şehir manzarası ve çalışma alanı.', 1200.00, 1),
        ('Çift Kişilik', 'Çift kişilik yatak, konforlu oturma köşesi ve minibar.', 2000.00, 2),
        ('Aile', 'Geniş aile odası, bağlantılı yatak alanı ve balkon.', 3200.00, 4),
        ('Suit', 'Ayrı yatak odası ve salon, panoramik manzara ve jakuzi.', 4800.00, 4),
        ('Kral Dairesi', 'Özel teraslı lüks kral dairesi, geniş yaşam alanı ve jakuzi.', 8500.00, 6)
     ) AS t(name, description, base_price, capacity)
WHERE h.name IN ('Lale Taksim', 'Lale Nilüfer', 'Martı Alsancak', 'Martı Bodrum')
  AND NOT EXISTS (SELECT 1 FROM room_type x WHERE x.hotel_id = h.id AND x.name = t.name);

-- Her otelde on oda: 2 Tek Kişilik, 3 Çift Kişilik, 2 Aile, 2 Suit, 1 Kral Dairesi
INSERT INTO room (hotel_id, room_type_id, room_number, floor)
SELECT rt.hotel_id, rt.id, r.room_number, r.floor
FROM room_type rt
JOIN hotel h ON h.id = rt.hotel_id
JOIN (VALUES
        ('Tek Kişilik', '101', 1), ('Tek Kişilik', '102', 1),
        ('Çift Kişilik', '103', 1), ('Çift Kişilik', '104', 1), ('Çift Kişilik', '105', 1),
        ('Aile', '201', 2), ('Aile', '202', 2),
        ('Suit', '301', 3), ('Suit', '302', 3),
        ('Kral Dairesi', '401', 4)
     ) AS r(type_name, room_number, floor) ON r.type_name = rt.name
WHERE h.name IN ('Lale Taksim', 'Lale Nilüfer', 'Martı Alsancak', 'Martı Bodrum')
  AND NOT EXISTS (SELECT 1 FROM room x WHERE x.hotel_id = rt.hotel_id AND x.room_number = r.room_number);

-- Oda tipi özellikleri
INSERT INTO room_type_amenity (room_type_id, amenity_id)
SELECT rt.id, a.id
FROM room_type rt
JOIN hotel h ON h.id = rt.hotel_id
JOIN (VALUES
        ('Tek Kişilik', 'Wi-Fi'), ('Tek Kişilik', 'Klima'), ('Tek Kişilik', 'Televizyon'),
        ('Tek Kişilik', 'Çalışma masası'),
        ('Çift Kişilik', 'Wi-Fi'), ('Çift Kişilik', 'Klima'), ('Çift Kişilik', 'Televizyon'),
        ('Çift Kişilik', 'Minibar'), ('Çift Kişilik', 'Saç kurutma makinesi'),
        ('Aile', 'Wi-Fi'), ('Aile', 'Klima'), ('Aile', 'Televizyon'), ('Aile', 'Minibar'),
        ('Aile', 'Kasa'), ('Aile', 'Balkon'),
        ('Suit', 'Wi-Fi'), ('Suit', 'Klima'), ('Suit', 'Televizyon'), ('Suit', 'Minibar'),
        ('Suit', 'Kasa'), ('Suit', 'Balkon'), ('Suit', 'Jakuzi'),
        ('Kral Dairesi', 'Wi-Fi'), ('Kral Dairesi', 'Klima'), ('Kral Dairesi', 'Televizyon'),
        ('Kral Dairesi', 'Minibar'), ('Kral Dairesi', 'Kasa'), ('Kral Dairesi', 'Balkon'),
        ('Kral Dairesi', 'Deniz manzarası'), ('Kral Dairesi', 'Jakuzi')
     ) AS m(type_name, amenity) ON m.type_name = rt.name
JOIN amenity a ON a.name = m.amenity
WHERE h.name IN ('Lale Taksim', 'Lale Nilüfer', 'Martı Alsancak', 'Martı Bodrum')
ON CONFLICT DO NOTHING;

-- Her zincirin varsayılan fiyat kuralları (Faz 5'teki tablo)
INSERT INTO pricing_rule (chain_id, type, threshold, start_month, end_month, multiplier)
SELECT c.id, p.type, p.threshold, p.start_month, p.end_month, p.multiplier
FROM hotel_chain c
CROSS JOIN (VALUES
        ('SEASON', NULL, 6, 8, 1.30),
        ('OCCUPANCY', 80, NULL, NULL, 1.25),
        ('EARLY_BOOKING', 30, NULL, NULL, 0.90),
        ('LONG_STAY', 7, NULL, NULL, 0.92),
        ('LOYALTY', 3, NULL, NULL, 0.95)
     ) AS p(type, threshold, start_month, end_month, multiplier)
WHERE c.name IN ('Lale Otelleri', 'Martı Resort')
  AND NOT EXISTS (SELECT 1 FROM pricing_rule x
                  WHERE x.chain_id = c.id AND x.hotel_id IS NULL AND x.type = p.type);

-- Her rolden birer hesap. Şifre hepsinde: Hotel.2026 (yalnızca dev ortamı için).
INSERT INTO user_account (email, password_hash, full_name)
SELECT v.email, '$2a$10$rNfe7sh45KoGdyFtvuKjluG9Iw8tFXKVHUtepZvjljs/0Ghm7b1cy', v.full_name
FROM (VALUES
        ('admin@marun.test', 'Süper Admin'),
        ('lale.admin@marun.test', 'Lale Zincir Yöneticisi'),
        ('marti.admin@marun.test', 'Martı Zincir Yöneticisi'),
        ('taksim.mudur@marun.test', 'Taksim Otel Müdürü'),
        ('taksim.resepsiyon@marun.test', 'Taksim Resepsiyon'),
        ('musteri@marun.test', 'Örnek Müşteri')
     ) AS v(email, full_name)
WHERE NOT EXISTS (SELECT 1 FROM user_account u WHERE lower(u.email) = v.email);

INSERT INTO role_assignment (user_id, role, chain_id, hotel_id)
SELECT u.id, v.role, c.id, h.id
FROM (VALUES
        ('admin@marun.test', 'SUPER_ADMIN', NULL, NULL),
        ('lale.admin@marun.test', 'CHAIN_ADMIN', 'Lale Otelleri', NULL),
        ('marti.admin@marun.test', 'CHAIN_ADMIN', 'Martı Resort', NULL),
        ('taksim.mudur@marun.test', 'HOTEL_MANAGER', NULL, 'Lale Taksim'),
        ('taksim.resepsiyon@marun.test', 'RECEPTIONIST', NULL, 'Lale Taksim'),
        ('musteri@marun.test', 'CUSTOMER', NULL, NULL)
     ) AS v(email, role, chain_name, hotel_name)
JOIN user_account u ON lower(u.email) = v.email
LEFT JOIN hotel_chain c ON c.name = v.chain_name
LEFT JOIN hotel h ON h.name = v.hotel_name
ON CONFLICT DO NOTHING;
