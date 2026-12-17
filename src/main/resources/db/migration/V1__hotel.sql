-- Çifte rezervasyon kısıtında uuid ile tarih aralığını aynı indekste kullanmak için gerekir.
CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE hotel_chain (
    id         uuid         NOT NULL DEFAULT gen_random_uuid(),
    name       varchar(150) NOT NULL,
    status     varchar(20)  NOT NULL DEFAULT 'ACTIVE',
    created_at timestamptz  NOT NULL DEFAULT now(),
    updated_at timestamptz  NOT NULL DEFAULT now(),
    version    bigint       NOT NULL DEFAULT 0,
    CONSTRAINT pk_hotel_chain PRIMARY KEY (id),
    CONSTRAINT uq_hotel_chain_name UNIQUE (name),
    CONSTRAINT ck_hotel_chain_status CHECK (status IN ('ACTIVE', 'PASSIVE'))
);

CREATE TABLE hotel (
    id             uuid         NOT NULL DEFAULT gen_random_uuid(),
    chain_id       uuid         NOT NULL,
    name           varchar(150) NOT NULL,
    city           varchar(100) NOT NULL,
    -- Şehir adının küçük harfli ve Türkçe karakterleri sadeleştirilmiş hali; arama bununla yapılır.
    city_key       varchar(100) NOT NULL,
    address        varchar(500) NOT NULL,
    phone          varchar(30),
    email          varchar(254),
    star_rating    integer      NOT NULL,
    check_in_time  time         NOT NULL DEFAULT '14:00',
    check_out_time time         NOT NULL DEFAULT '12:00',
    status         varchar(20)  NOT NULL DEFAULT 'ACTIVE',
    created_at     timestamptz  NOT NULL DEFAULT now(),
    updated_at     timestamptz  NOT NULL DEFAULT now(),
    version        bigint       NOT NULL DEFAULT 0,
    CONSTRAINT pk_hotel PRIMARY KEY (id),
    CONSTRAINT fk_hotel_chain FOREIGN KEY (chain_id) REFERENCES hotel_chain (id),
    CONSTRAINT uq_hotel_name UNIQUE (chain_id, name),
    -- Fiyat kuralının otel ve zincirinin tutarlılığını garanti eden bileşik anahtar için.
    CONSTRAINT uq_hotel_id_chain UNIQUE (id, chain_id),
    CONSTRAINT ck_hotel_star_rating CHECK (star_rating BETWEEN 1 AND 5),
    CONSTRAINT ck_hotel_status CHECK (status IN ('ACTIVE', 'PASSIVE'))
);
CREATE INDEX ix_hotel_city_key ON hotel (city_key);

CREATE TABLE room_type (
    id          uuid           NOT NULL DEFAULT gen_random_uuid(),
    hotel_id    uuid           NOT NULL,
    name        varchar(100)   NOT NULL,
    description varchar(2000),
    base_price  numeric(12, 2) NOT NULL,
    capacity    integer        NOT NULL,
    status      varchar(20)    NOT NULL DEFAULT 'ACTIVE',
    created_at  timestamptz    NOT NULL DEFAULT now(),
    updated_at  timestamptz    NOT NULL DEFAULT now(),
    version     bigint         NOT NULL DEFAULT 0,
    CONSTRAINT pk_room_type PRIMARY KEY (id),
    CONSTRAINT fk_room_type_hotel FOREIGN KEY (hotel_id) REFERENCES hotel (id),
    CONSTRAINT uq_room_type_name UNIQUE (hotel_id, name),
    CONSTRAINT uq_room_type_id_hotel UNIQUE (id, hotel_id),
    CONSTRAINT ck_room_type_base_price CHECK (base_price > 0),
    CONSTRAINT ck_room_type_capacity CHECK (capacity > 0),
    CONSTRAINT ck_room_type_status CHECK (status IN ('ACTIVE', 'PASSIVE'))
);

CREATE TABLE room (
    id           uuid        NOT NULL DEFAULT gen_random_uuid(),
    hotel_id     uuid        NOT NULL,
    room_type_id uuid        NOT NULL,
    room_number  varchar(20) NOT NULL,
    floor        integer     NOT NULL,
    status       varchar(20) NOT NULL DEFAULT 'ACTIVE',
    created_at   timestamptz NOT NULL DEFAULT now(),
    updated_at   timestamptz NOT NULL DEFAULT now(),
    version      bigint      NOT NULL DEFAULT 0,
    CONSTRAINT pk_room PRIMARY KEY (id),
    -- Oda yalnızca kendi otelinin oda tipine bağlanabilir.
    CONSTRAINT fk_room_room_type FOREIGN KEY (room_type_id, hotel_id) REFERENCES room_type (id, hotel_id),
    CONSTRAINT uq_room_number UNIQUE (hotel_id, room_number),
    CONSTRAINT uq_room_id_hotel UNIQUE (id, hotel_id),
    CONSTRAINT ck_room_status CHECK (status IN ('ACTIVE', 'OUT_OF_SERVICE', 'PASSIVE'))
);
CREATE INDEX ix_room_room_type ON room (room_type_id);

CREATE TABLE amenity (
    id   uuid         NOT NULL DEFAULT gen_random_uuid(),
    name varchar(100) NOT NULL,
    CONSTRAINT pk_amenity PRIMARY KEY (id),
    CONSTRAINT uq_amenity_name UNIQUE (name)
);

CREATE TABLE room_type_amenity (
    room_type_id uuid NOT NULL,
    amenity_id   uuid NOT NULL,
    CONSTRAINT pk_room_type_amenity PRIMARY KEY (room_type_id, amenity_id),
    CONSTRAINT fk_room_type_amenity_room_type FOREIGN KEY (room_type_id) REFERENCES room_type (id),
    CONSTRAINT fk_room_type_amenity_amenity FOREIGN KEY (amenity_id) REFERENCES amenity (id)
);
CREATE INDEX ix_room_type_amenity_amenity ON room_type_amenity (amenity_id);

CREATE TABLE media_file (
    id           uuid         NOT NULL DEFAULT gen_random_uuid(),
    hotel_id     uuid         NOT NULL,
    -- Boşsa görsel otele, doluysa oda tipine aittir.
    room_type_id uuid,
    object_key   varchar(255) NOT NULL,
    content_type varchar(50)  NOT NULL,
    size_bytes   bigint       NOT NULL,
    sort_order   integer      NOT NULL DEFAULT 0,
    is_cover     boolean      NOT NULL DEFAULT false,
    created_at   timestamptz  NOT NULL DEFAULT now(),
    updated_at   timestamptz  NOT NULL DEFAULT now(),
    version      bigint       NOT NULL DEFAULT 0,
    CONSTRAINT pk_media_file PRIMARY KEY (id),
    CONSTRAINT fk_media_file_hotel FOREIGN KEY (hotel_id) REFERENCES hotel (id),
    CONSTRAINT fk_media_file_room_type FOREIGN KEY (room_type_id, hotel_id) REFERENCES room_type (id, hotel_id),
    CONSTRAINT uq_media_file_object_key UNIQUE (object_key),
    CONSTRAINT ck_media_file_content_type CHECK (content_type IN ('image/jpeg', 'image/png', 'image/webp')),
    CONSTRAINT ck_media_file_size CHECK (size_bytes > 0),
    CONSTRAINT ck_media_file_sort_order CHECK (sort_order >= 0)
);
CREATE INDEX ix_media_file_hotel ON media_file (hotel_id);
CREATE INDEX ix_media_file_room_type ON media_file (room_type_id);
-- Otel ve oda tipi başına en fazla bir kapak görseli.
CREATE UNIQUE INDEX ux_media_file_hotel_cover ON media_file (hotel_id) WHERE is_cover AND room_type_id IS NULL;
CREATE UNIQUE INDEX ux_media_file_room_type_cover ON media_file (room_type_id) WHERE is_cover;
