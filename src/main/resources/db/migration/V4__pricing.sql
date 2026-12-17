CREATE TABLE pricing_rule (
    id          uuid          NOT NULL DEFAULT gen_random_uuid(),
    chain_id    uuid          NOT NULL,
    -- Boşsa kural tüm zincir içindir.
    hotel_id    uuid,
    type        varchar(20)   NOT NULL,
    -- OCCUPANCY: yüzde, EARLY_BOOKING: gün, LONG_STAY: gece, LOYALTY: tamamlanmış konaklama sayısı
    threshold   integer,
    -- Yalnızca SEASON. Başlangıç bitişten büyükse sezon yıl sonunu aşar (örneğin 12-2).
    start_month integer,
    end_month   integer,
    multiplier  numeric(6, 4) NOT NULL,
    active      boolean       NOT NULL DEFAULT true,
    created_at  timestamptz   NOT NULL DEFAULT now(),
    updated_at  timestamptz   NOT NULL DEFAULT now(),
    version     bigint        NOT NULL DEFAULT 0,
    CONSTRAINT pk_pricing_rule PRIMARY KEY (id),
    CONSTRAINT fk_pricing_rule_chain FOREIGN KEY (chain_id) REFERENCES hotel_chain (id),
    -- Otel kuralı yalnızca otelin kendi zincirinde tanımlanabilir.
    CONSTRAINT fk_pricing_rule_hotel FOREIGN KEY (hotel_id, chain_id) REFERENCES hotel (id, chain_id),
    CONSTRAINT ck_pricing_rule_type CHECK (
        type IN ('SEASON', 'OCCUPANCY', 'EARLY_BOOKING', 'LONG_STAY', 'LOYALTY')
    ),
    CONSTRAINT ck_pricing_rule_multiplier CHECK (multiplier > 0),
    CONSTRAINT ck_pricing_rule_parameters CHECK (
        (type = 'SEASON' AND threshold IS NULL AND start_month IS NOT NULL AND end_month IS NOT NULL)
        OR (type <> 'SEASON' AND threshold IS NOT NULL AND start_month IS NULL AND end_month IS NULL)
    ),
    CONSTRAINT ck_pricing_rule_months CHECK (start_month BETWEEN 1 AND 12 AND end_month BETWEEN 1 AND 12),
    CONSTRAINT ck_pricing_rule_threshold CHECK (threshold > 0 AND (type <> 'OCCUPANCY' OR threshold <= 100))
);
CREATE INDEX ix_pricing_rule_chain ON pricing_rule (chain_id);
CREATE INDEX ix_pricing_rule_hotel ON pricing_rule (hotel_id);
-- Aynı kapsamda aynı eşiğe sahip iki aktif kural hangi çarpanın geçerli olduğunu belirsiz bırakır.
CREATE UNIQUE INDEX ux_pricing_rule_active_threshold
    ON pricing_rule (chain_id, hotel_id, type, threshold) NULLS NOT DISTINCT
    WHERE active AND type <> 'SEASON';
