CREATE TABLE guest (
    id         uuid         NOT NULL DEFAULT gen_random_uuid(),
    chain_id   uuid         NOT NULL,
    -- Hesabı olmayan misafirlerde boştur.
    user_id    uuid,
    full_name  varchar(150) NOT NULL,
    email      varchar(254) NOT NULL,
    phone      varchar(30)  NOT NULL,
    created_at timestamptz  NOT NULL DEFAULT now(),
    updated_at timestamptz  NOT NULL DEFAULT now(),
    version    bigint       NOT NULL DEFAULT 0,
    CONSTRAINT pk_guest PRIMARY KEY (id),
    CONSTRAINT fk_guest_chain FOREIGN KEY (chain_id) REFERENCES hotel_chain (id),
    CONSTRAINT fk_guest_user FOREIGN KEY (user_id) REFERENCES user_account (id)
);
CREATE INDEX ix_guest_chain_email ON guest (chain_id, lower(email));
CREATE INDEX ix_guest_user ON guest (user_id);
CREATE UNIQUE INDEX ux_guest_chain_user ON guest (chain_id, user_id) WHERE user_id IS NOT NULL;

CREATE TABLE reservation (
    id                  uuid           NOT NULL DEFAULT gen_random_uuid(),
    code                varchar(20)    NOT NULL,
    hotel_id            uuid           NOT NULL,
    -- Satılan oda tipi. Misafir üst tipte bir odaya alınsa da değişmez.
    room_type_id        uuid           NOT NULL,
    room_id             uuid           NOT NULL,
    guest_id            uuid           NOT NULL,
    check_in_date       date           NOT NULL,
    check_out_date      date           NOT NULL,
    guest_count         integer        NOT NULL,
    status              varchar(20)    NOT NULL,
    subtotal            numeric(12, 2) NOT NULL,
    total_price         numeric(12, 2) NOT NULL,
    hold_expires_at     timestamptz,
    actual_check_in_at  timestamptz,
    actual_check_out_at timestamptz,
    cancelled_at        timestamptz,
    created_by          uuid           NOT NULL,
    created_at          timestamptz    NOT NULL DEFAULT now(),
    updated_at          timestamptz    NOT NULL DEFAULT now(),
    version             bigint         NOT NULL DEFAULT 0,
    CONSTRAINT pk_reservation PRIMARY KEY (id),
    CONSTRAINT fk_reservation_room_type FOREIGN KEY (room_type_id, hotel_id) REFERENCES room_type (id, hotel_id),
    CONSTRAINT fk_reservation_room FOREIGN KEY (room_id, hotel_id) REFERENCES room (id, hotel_id),
    CONSTRAINT fk_reservation_guest FOREIGN KEY (guest_id) REFERENCES guest (id),
    CONSTRAINT fk_reservation_created_by FOREIGN KEY (created_by) REFERENCES user_account (id),
    CONSTRAINT uq_reservation_code UNIQUE (code),
    CONSTRAINT ck_reservation_dates CHECK (check_out_date > check_in_date),
    CONSTRAINT ck_reservation_guest_count CHECK (guest_count > 0),
    CONSTRAINT ck_reservation_amounts CHECK (subtotal >= 0 AND total_price >= 0),
    CONSTRAINT ck_reservation_status CHECK (
        status IN ('PENDING', 'CONFIRMED', 'CHECKED_IN', 'CHECKED_OUT', 'CANCELLED', 'NO_SHOW')
    ),
    -- Durumun gerektirdiği zaman bilgisi eksik kalamaz.
    CONSTRAINT ck_reservation_status_times CHECK (
        (status <> 'PENDING' OR hold_expires_at IS NOT NULL)
        AND (status NOT IN ('CHECKED_IN', 'CHECKED_OUT') OR actual_check_in_at IS NOT NULL)
        AND (status <> 'CHECKED_OUT' OR actual_check_out_at IS NOT NULL)
        AND (status <> 'CANCELLED' OR cancelled_at IS NOT NULL)
    ),
    -- Çifte rezervasyon engeli. Çıkış günü aralığa dahil değildir, o gün yeni misafir girebilir.
    CONSTRAINT ex_reservation_room_dates EXCLUDE USING gist (
        room_id WITH =,
        daterange(check_in_date, check_out_date, '[)') WITH &&
    ) WHERE (status IN ('PENDING', 'CONFIRMED', 'CHECKED_IN'))
);
-- Çıkışı geciken misafir odadayken yenisi giriş yapamaz.
CREATE UNIQUE INDEX ux_reservation_room_checked_in ON reservation (room_id) WHERE status = 'CHECKED_IN';
CREATE INDEX ix_reservation_hotel_check_in ON reservation (hotel_id, check_in_date);
CREATE INDEX ix_reservation_guest ON reservation (guest_id);
CREATE INDEX ix_reservation_room ON reservation (room_id);
CREATE INDEX ix_reservation_room_type ON reservation (room_type_id);
CREATE INDEX ix_reservation_created_by ON reservation (created_by);
CREATE INDEX ix_reservation_hold_expires ON reservation (hold_expires_at) WHERE status = 'PENDING';

CREATE TABLE reservation_night (
    reservation_id       uuid           NOT NULL,
    night_date           date           NOT NULL,
    base_price           numeric(12, 2) NOT NULL,
    season_multiplier    numeric(6, 4)  NOT NULL DEFAULT 1,
    occupancy_multiplier numeric(6, 4)  NOT NULL DEFAULT 1,
    price                numeric(12, 2) NOT NULL,
    CONSTRAINT pk_reservation_night PRIMARY KEY (reservation_id, night_date),
    CONSTRAINT fk_reservation_night_reservation FOREIGN KEY (reservation_id) REFERENCES reservation (id),
    CONSTRAINT ck_reservation_night_prices CHECK (base_price > 0 AND price >= 0),
    CONSTRAINT ck_reservation_night_multipliers CHECK (season_multiplier > 0 AND occupancy_multiplier > 0)
);

CREATE TABLE reservation_adjustment (
    id             uuid           NOT NULL DEFAULT gen_random_uuid(),
    reservation_id uuid           NOT NULL,
    rule_type      varchar(20)    NOT NULL,
    multiplier     numeric(6, 4)  NOT NULL,
    -- Toplama etkisi; indirimde negatiftir.
    amount         numeric(12, 2) NOT NULL,
    CONSTRAINT pk_reservation_adjustment PRIMARY KEY (id),
    CONSTRAINT fk_reservation_adjustment_reservation FOREIGN KEY (reservation_id) REFERENCES reservation (id),
    CONSTRAINT uq_reservation_adjustment_rule UNIQUE (reservation_id, rule_type),
    CONSTRAINT ck_reservation_adjustment_rule CHECK (rule_type IN ('EARLY_BOOKING', 'LONG_STAY', 'LOYALTY')),
    CONSTRAINT ck_reservation_adjustment_multiplier CHECK (multiplier > 0)
);

CREATE TABLE reservation_history (
    id             uuid        NOT NULL DEFAULT gen_random_uuid(),
    reservation_id uuid        NOT NULL,
    from_status    varchar(20),
    to_status      varchar(20) NOT NULL,
    -- Sistem işlemlerinde boştur.
    changed_by     uuid,
    changed_at     timestamptz NOT NULL DEFAULT now(),
    note           varchar(500),
    CONSTRAINT pk_reservation_history PRIMARY KEY (id),
    CONSTRAINT fk_reservation_history_reservation FOREIGN KEY (reservation_id) REFERENCES reservation (id),
    CONSTRAINT fk_reservation_history_changed_by FOREIGN KEY (changed_by) REFERENCES user_account (id),
    CONSTRAINT ck_reservation_history_from CHECK (
        from_status IN ('PENDING', 'CONFIRMED', 'CHECKED_IN', 'CHECKED_OUT', 'CANCELLED', 'NO_SHOW')
    ),
    CONSTRAINT ck_reservation_history_to CHECK (
        to_status IN ('PENDING', 'CONFIRMED', 'CHECKED_IN', 'CHECKED_OUT', 'CANCELLED', 'NO_SHOW')
    )
);
CREATE INDEX ix_reservation_history_reservation ON reservation_history (reservation_id, changed_at);
CREATE INDEX ix_reservation_history_changed_by ON reservation_history (changed_by);

-- Ödeme simülasyondur; kart bilgisi için kolon bilerek yoktur.
CREATE TABLE payment (
    id              uuid           NOT NULL DEFAULT gen_random_uuid(),
    reservation_id  uuid           NOT NULL,
    type            varchar(20)    NOT NULL,
    amount          numeric(12, 2) NOT NULL,
    status          varchar(20)    NOT NULL,
    provider_ref    varchar(100),
    idempotency_key varchar(100)   NOT NULL,
    created_at      timestamptz    NOT NULL DEFAULT now(),
    CONSTRAINT pk_payment PRIMARY KEY (id),
    CONSTRAINT fk_payment_reservation FOREIGN KEY (reservation_id) REFERENCES reservation (id),
    CONSTRAINT uq_payment_idempotency_key UNIQUE (idempotency_key),
    CONSTRAINT ck_payment_type CHECK (type IN ('CHARGE', 'REFUND')),
    CONSTRAINT ck_payment_status CHECK (status IN ('SUCCEEDED', 'DECLINED')),
    CONSTRAINT ck_payment_amount CHECK (amount > 0)
);
CREATE INDEX ix_payment_reservation ON payment (reservation_id);
