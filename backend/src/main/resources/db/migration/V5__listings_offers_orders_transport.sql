-- =====================================================================
-- V5: Crop listings, offers (negotiation), orders, vehicles and
--     transport requests (Phase 5)
--
-- RULES THE APP ENFORCES (see TradeService / TransportService)
--  * Only ACTIVE (admin-verified) buyers can make offers, and only ACTIVE
--    transporters can accept trips. The status is read from the database on
--    every action, so a suspended user is stopped at once.
--  * Phone numbers are shown to the other side only after an order exists.
--  * No payments happen in the app: the order records the agreed price.
-- =====================================================================

CREATE TABLE crop_listings (
    id                      BIGINT         NOT NULL AUTO_INCREMENT,
    farmer_id               BIGINT         NOT NULL,
    crop_id                 BIGINT         NOT NULL,
    variety                 VARCHAR(60)    NULL,
    quality_grade           VARCHAR(10)    NOT NULL DEFAULT 'UNGRADED',
    quantity_quintal        DECIMAL(10, 2) NOT NULL,     -- listed at the start
    remaining_quintal       DECIMAL(10, 2) NOT NULL,     -- still unsold
    asking_price            DECIMAL(10, 2) NULL,         -- Rs per quintal; NULL = "open to offers"
    available_from          DATE           NOT NULL,
    village                 VARCHAR(100)   NOT NULL,
    district_id             BIGINT         NOT NULL,
    pickup_lat              DECIMAL(9, 6)  NOT NULL,
    pickup_lng              DECIMAL(9, 6)  NOT NULL,
    notes                   VARCHAR(500)   NULL,
    status                  VARCHAR(20)    NOT NULL DEFAULT 'OPEN',
    created_at              TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_listings_farmer FOREIGN KEY (farmer_id) REFERENCES users (id),
    CONSTRAINT fk_listings_crop FOREIGN KEY (crop_id) REFERENCES crops (id),
    CONSTRAINT fk_listings_district FOREIGN KEY (district_id) REFERENCES districts (id),
    CONSTRAINT ck_listings_status CHECK (status IN ('OPEN', 'SOLD', 'WITHDRAWN')),
    CONSTRAINT ck_listings_grade CHECK (quality_grade IN ('A', 'B', 'C', 'UNGRADED')),
    CONSTRAINT ck_listings_qty CHECK (quantity_quintal > 0 AND remaining_quintal >= 0
                                      AND remaining_quintal <= quantity_quintal)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
CREATE INDEX idx_listings_open ON crop_listings (status, crop_id, district_id);

-- One negotiation between one buyer and one listing. The current terms are on this row;
-- every step (offer, counter, accept, ...) is kept in offer_events.
CREATE TABLE offers (
    id                BIGINT         NOT NULL AUTO_INCREMENT,
    listing_id        BIGINT         NOT NULL,
    buyer_id          BIGINT         NOT NULL,
    price_per_quintal DECIMAL(10, 2) NOT NULL,
    quantity_quintal  DECIMAL(10, 2) NOT NULL,
    last_action_by    VARCHAR(10)    NOT NULL,     -- BUYER or FARMER: the other side must answer
    status            VARCHAR(20)    NOT NULL DEFAULT 'OPEN',
    created_at        TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_offers_listing FOREIGN KEY (listing_id) REFERENCES crop_listings (id),
    CONSTRAINT fk_offers_buyer FOREIGN KEY (buyer_id) REFERENCES users (id),
    CONSTRAINT ck_offers_status CHECK (status IN ('OPEN', 'ACCEPTED', 'REJECTED', 'WITHDRAWN', 'CLOSED')),
    CONSTRAINT ck_offers_by CHECK (last_action_by IN ('BUYER', 'FARMER')),
    CONSTRAINT ck_offers_positive CHECK (price_per_quintal > 0 AND quantity_quintal > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
CREATE INDEX idx_offers_listing ON offers (listing_id, status);
CREATE INDEX idx_offers_buyer ON offers (buyer_id, status);

CREATE TABLE offer_events (
    id                BIGINT         NOT NULL AUTO_INCREMENT,
    offer_id          BIGINT         NOT NULL,
    actor             VARCHAR(10)    NOT NULL,     -- BUYER, FARMER or SYSTEM (automatic close)
    action            VARCHAR(10)    NOT NULL,     -- OFFER, COUNTER, ACCEPT, REJECT, WITHDRAW, CLOSE
    price_per_quintal DECIMAL(10, 2) NULL,
    quantity_quintal  DECIMAL(10, 2) NULL,
    message           VARCHAR(300)   NULL,
    created_at        TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_offer_events_offer FOREIGN KEY (offer_id) REFERENCES offers (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE orders (
    id                BIGINT         NOT NULL AUTO_INCREMENT,
    listing_id        BIGINT         NOT NULL,
    offer_id          BIGINT         NOT NULL,
    farmer_id         BIGINT         NOT NULL,
    buyer_id          BIGINT         NOT NULL,
    crop_id           BIGINT         NOT NULL,
    quantity_quintal  DECIMAL(10, 2) NOT NULL,
    price_per_quintal DECIMAL(10, 2) NOT NULL,
    total_amount      DECIMAL(14, 2) NOT NULL,     -- quantity x price, agreed by both
    status            VARCHAR(20)    NOT NULL DEFAULT 'CONFIRMED',
    cancel_reason     VARCHAR(255)   NULL,
    created_at        TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_orders_offer UNIQUE (offer_id),
    CONSTRAINT fk_orders_listing FOREIGN KEY (listing_id) REFERENCES crop_listings (id),
    CONSTRAINT fk_orders_offer FOREIGN KEY (offer_id) REFERENCES offers (id),
    CONSTRAINT fk_orders_farmer FOREIGN KEY (farmer_id) REFERENCES users (id),
    CONSTRAINT fk_orders_buyer FOREIGN KEY (buyer_id) REFERENCES users (id),
    CONSTRAINT fk_orders_crop FOREIGN KEY (crop_id) REFERENCES crops (id),
    CONSTRAINT ck_orders_status CHECK (status IN ('CONFIRMED', 'DELIVERED', 'CANCELLED'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE vehicles (
    id                   BIGINT         NOT NULL AUTO_INCREMENT,
    transporter_id       BIGINT         NOT NULL,
    vehicle_type         VARCHAR(20)    NOT NULL,
    registration_number  VARCHAR(15)    NOT NULL,     -- e.g. KA05AB1234
    capacity_quintal     DECIMAL(10, 2) NOT NULL,
    active               BOOLEAN        NOT NULL DEFAULT TRUE,
    created_at           TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_vehicles_registration UNIQUE (registration_number),
    CONSTRAINT fk_vehicles_transporter FOREIGN KEY (transporter_id) REFERENCES users (id),
    CONSTRAINT ck_vehicles_type CHECK (vehicle_type IN ('PICKUP', 'MINI_TRUCK', 'TRUCK')),
    CONSTRAINT ck_vehicles_capacity CHECK (capacity_quintal > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- The fare is calculated and FIXED when the request is made, with its formula stored,
-- so the transporter and the requester see the same transparent number.
CREATE TABLE transport_requests (
    id                 BIGINT         NOT NULL AUTO_INCREMENT,
    order_id           BIGINT         NOT NULL,
    requested_by       BIGINT         NOT NULL,
    pickup_lat         DECIMAL(9, 6)  NOT NULL,
    pickup_lng         DECIMAL(9, 6)  NOT NULL,
    pickup_label       VARCHAR(150)   NOT NULL,
    drop_lat           DECIMAL(9, 6)  NOT NULL,
    drop_lng           DECIMAL(9, 6)  NOT NULL,
    drop_label         VARCHAR(150)   NOT NULL,
    quantity_quintal   DECIMAL(10, 2) NOT NULL,
    vehicle_type       VARCHAR(20)    NOT NULL,
    trips              INT            NOT NULL,
    distance_km        DECIMAL(8, 1)  NOT NULL,
    distance_method    VARCHAR(20)    NOT NULL,     -- OSRM_ROAD or ESTIMATE
    rate_per_km        DECIMAL(8, 2)  NOT NULL,
    fare               DECIMAL(12, 2) NOT NULL,     -- trips x distance x rate
    status             VARCHAR(20)    NOT NULL DEFAULT 'OPEN',
    transporter_id     BIGINT         NULL,
    vehicle_id         BIGINT         NULL,
    created_at         TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_transport_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_transport_requested_by FOREIGN KEY (requested_by) REFERENCES users (id),
    CONSTRAINT fk_transport_transporter FOREIGN KEY (transporter_id) REFERENCES users (id),
    CONSTRAINT fk_transport_vehicle FOREIGN KEY (vehicle_id) REFERENCES vehicles (id),
    CONSTRAINT ck_transport_status CHECK (status IN ('OPEN', 'ACCEPTED', 'PICKED_UP', 'DELIVERED', 'CANCELLED')),
    CONSTRAINT ck_transport_vehicle_type CHECK (vehicle_type IN ('PICKUP', 'MINI_TRUCK', 'TRUCK'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
CREATE INDEX idx_transport_status ON transport_requests (status);
