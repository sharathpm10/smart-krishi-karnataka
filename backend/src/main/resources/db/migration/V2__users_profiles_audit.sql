-- =====================================================================
-- V2: Users, role profiles and audit log (Phase 2)
-- Passwords are stored ONLY as BCrypt hashes, never in plain text.
-- =====================================================================

CREATE TABLE users (
    id                  BIGINT       NOT NULL AUTO_INCREMENT,
    full_name           VARCHAR(100) NOT NULL,
    phone               VARCHAR(10)  NOT NULL,            -- 10-digit Indian mobile, used to log in
    email               VARCHAR(150) NULL,
    password_hash       VARCHAR(100) NOT NULL,            -- BCrypt hash (60 chars)
    role                VARCHAR(20)  NOT NULL,
    status              VARCHAR(30)  NOT NULL,
    preferred_language  VARCHAR(2)   NOT NULL DEFAULT 'kn',
    district_id         BIGINT       NULL,
    status_note         VARCHAR(255) NULL,                -- e.g. reason given by admin
    last_login_at       TIMESTAMP    NULL,
    created_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_users_phone UNIQUE (phone),
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT fk_users_district FOREIGN KEY (district_id) REFERENCES districts (id),
    CONSTRAINT ck_users_role CHECK (role IN ('FARMER', 'BUYER', 'TRANSPORTER', 'ADMIN')),
    CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'PENDING_VERIFICATION', 'SUSPENDED', 'REJECTED')),
    CONSTRAINT ck_users_lang CHECK (preferred_language IN ('en', 'kn'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE INDEX idx_users_role_status ON users (role, status);

-- One row per farmer user
CREATE TABLE farmer_profiles (
    user_id     BIGINT        NOT NULL,
    village     VARCHAR(100)  NOT NULL,
    taluk       VARCHAR(100)  NULL,
    latitude    DECIMAL(9, 6) NULL,   -- filled later from the map (Phase 4)
    longitude   DECIMAL(9, 6) NULL,
    PRIMARY KEY (user_id),
    CONSTRAINT fk_farmer_profiles_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- One row per buyer / trader user
CREATE TABLE buyer_profiles (
    user_id              BIGINT       NOT NULL,
    business_name        VARCHAR(150) NOT NULL,
    gst_number           VARCHAR(15)  NULL,
    apmc_license_number  VARCHAR(50)  NULL,
    PRIMARY KEY (user_id),
    CONSTRAINT fk_buyer_profiles_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- One row per transport provider (vehicles come in Phase 5)
CREATE TABLE transport_profiles (
    user_id                 BIGINT      NOT NULL,
    driving_license_number  VARCHAR(20) NOT NULL,
    PRIMARY KEY (user_id),
    CONSTRAINT fk_transport_profiles_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- Who did what, and when. Never store passwords or tokens here.
CREATE TABLE audit_logs (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    user_id     BIGINT       NULL,
    action      VARCHAR(50)  NOT NULL,
    target_type VARCHAR(50)  NULL,
    target_id   BIGINT       NULL,
    details     VARCHAR(500) NULL,
    ip_address  VARCHAR(45)  NULL,
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_audit_logs_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE SET NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE INDEX idx_audit_logs_created ON audit_logs (created_at);
CREATE INDEX idx_audit_logs_user ON audit_logs (user_id);
