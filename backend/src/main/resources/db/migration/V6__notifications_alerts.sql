-- =====================================================================
-- Phase 7: in-app notifications and price alerts
-- Notifications are shown inside the app only (no SMS or e-mail is sent).
-- The text is NOT stored: the frontend writes it in English or Kannada
-- from the type and the numbers below.
-- =====================================================================

CREATE TABLE notifications (
    id          BIGINT         NOT NULL AUTO_INCREMENT,
    user_id     BIGINT         NOT NULL,              -- who sees it
    type        VARCHAR(40)    NOT NULL,              -- e.g. OFFER_RECEIVED, PRICE_ALERT
    crop_id     BIGINT         NULL,
    market_id   BIGINT         NULL,
    price       DECIMAL(10, 2) NULL,                  -- Rs per quintal, when it matters
    quantity    DECIMAL(10, 2) NULL,                  -- quintal, when it matters
    ref_id      BIGINT         NULL,                  -- offer, order, trip or alert id
    is_demo     BOOLEAN        NOT NULL DEFAULT FALSE,-- the price behind it is DEMO data
    read_at     TIMESTAMP      NULL,
    created_at  TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_notifications_crop FOREIGN KEY (crop_id) REFERENCES crops (id),
    CONSTRAINT fk_notifications_market FOREIGN KEY (market_id) REFERENCES markets (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
CREATE INDEX idx_notifications_user ON notifications (user_id, read_at, id);

-- "Tell me when the modal price of <crop> (at <market>, or any market) goes above / below Rs X."
CREATE TABLE price_alerts (
    id                 BIGINT         NOT NULL AUTO_INCREMENT,
    user_id            BIGINT         NOT NULL,
    crop_id            BIGINT         NOT NULL,
    market_id          BIGINT         NULL,           -- NULL = any market
    direction          VARCHAR(10)    NOT NULL,       -- ABOVE or BELOW
    threshold_price    DECIMAL(10, 2) NOT NULL,
    active             BOOLEAN        NOT NULL DEFAULT TRUE,
    last_triggered_on  DATE           NULL,           -- fires at most once per price day
    created_at         TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_alerts_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_alerts_crop FOREIGN KEY (crop_id) REFERENCES crops (id),
    CONSTRAINT fk_alerts_market FOREIGN KEY (market_id) REFERENCES markets (id),
    CONSTRAINT ck_alerts_direction CHECK (direction IN ('ABOVE', 'BELOW')),
    CONSTRAINT ck_alerts_threshold CHECK (threshold_price > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
CREATE INDEX idx_alerts_crop ON price_alerts (crop_id, active);
