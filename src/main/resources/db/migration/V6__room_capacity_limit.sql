-- Bir oda tipinin kapasitesi en fazla 7 kişidir (RoomType.MAX_CAPACITY).
-- Daha büyük kapasiteyle açılmış oda tipleri sınıra indirilir; mevcut rezervasyonların kişi sayısı değişmez.
UPDATE room_type SET capacity = 7 WHERE capacity > 7;

ALTER TABLE room_type DROP CONSTRAINT ck_room_type_capacity;
ALTER TABLE room_type ADD CONSTRAINT ck_room_type_capacity CHECK (capacity BETWEEN 1 AND 7);
