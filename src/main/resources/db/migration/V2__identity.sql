CREATE TABLE user_account (
    id                   uuid         NOT NULL DEFAULT gen_random_uuid(),
    email                varchar(254) NOT NULL,
    password_hash        varchar(100) NOT NULL,
    full_name            varchar(150) NOT NULL,
    phone                varchar(30),
    status               varchar(20)  NOT NULL DEFAULT 'ACTIVE',
    must_change_password boolean      NOT NULL DEFAULT false,
    created_at           timestamptz  NOT NULL DEFAULT now(),
    updated_at           timestamptz  NOT NULL DEFAULT now(),
    version              bigint       NOT NULL DEFAULT 0,
    CONSTRAINT pk_user_account PRIMARY KEY (id),
    CONSTRAINT ck_user_account_status CHECK (status IN ('ACTIVE', 'DISABLED'))
);
CREATE UNIQUE INDEX ux_user_account_email ON user_account (lower(email));

CREATE TABLE role_assignment (
    id         uuid        NOT NULL DEFAULT gen_random_uuid(),
    user_id    uuid        NOT NULL,
    role       varchar(20) NOT NULL,
    chain_id   uuid,
    hotel_id   uuid,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_role_assignment PRIMARY KEY (id),
    CONSTRAINT fk_role_assignment_user FOREIGN KEY (user_id) REFERENCES user_account (id),
    CONSTRAINT fk_role_assignment_chain FOREIGN KEY (chain_id) REFERENCES hotel_chain (id),
    CONSTRAINT fk_role_assignment_hotel FOREIGN KEY (hotel_id) REFERENCES hotel (id),
    CONSTRAINT uq_role_assignment UNIQUE NULLS NOT DISTINCT (user_id, role, chain_id, hotel_id),
    -- Her rol yalnızca kendi kapsamıyla verilebilir.
    CONSTRAINT ck_role_assignment_scope CHECK (
        (role IN ('SUPER_ADMIN', 'CUSTOMER') AND chain_id IS NULL AND hotel_id IS NULL)
        OR (role = 'CHAIN_ADMIN' AND chain_id IS NOT NULL AND hotel_id IS NULL)
        OR (role IN ('HOTEL_MANAGER', 'RECEPTIONIST') AND chain_id IS NULL AND hotel_id IS NOT NULL)
    )
);
CREATE INDEX ix_role_assignment_chain ON role_assignment (chain_id);
CREATE INDEX ix_role_assignment_hotel ON role_assignment (hotel_id);

CREATE TABLE refresh_token (
    id         uuid         NOT NULL DEFAULT gen_random_uuid(),
    user_id    uuid         NOT NULL,
    -- Token'ın kendisi değil, yalnızca hash'i saklanır.
    token_hash varchar(128) NOT NULL,
    expires_at timestamptz  NOT NULL,
    revoked_at timestamptz,
    created_at timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT pk_refresh_token PRIMARY KEY (id),
    CONSTRAINT fk_refresh_token_user FOREIGN KEY (user_id) REFERENCES user_account (id),
    CONSTRAINT uq_refresh_token_hash UNIQUE (token_hash)
);
CREATE INDEX ix_refresh_token_user ON refresh_token (user_id);
