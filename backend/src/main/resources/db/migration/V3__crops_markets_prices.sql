-- =====================================================================
-- V3: Crops, varieties, APMC markets, price sources and daily prices (Phase 3)
--
-- HONESTY RULES BUILT INTO THE TABLES
--  * Every price row points to a price_source, and every source says
--    whether it is DEMO data (is_demo = TRUE) or real data.
--  * Every price row has the date the market reported it (price_date)
--    and the time it entered our system (created_at).
--  * Prices are only added by an admin upload (no scraping).
--
-- The crop and market lists below are a starting set. Check the names
-- against the Karnataka State Agricultural Marketing Board / Agmarknet
-- lists before using them in your report, and add more with V4__..., V5__...
-- All prices are in Indian Rupees per quintal (100 kg), as Agmarknet reports them.
-- =====================================================================

CREATE TABLE crops (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    code        VARCHAR(20)  NOT NULL,
    name_en     VARCHAR(100) NOT NULL,
    name_kn     VARCHAR(100) NOT NULL,
    category    VARCHAR(20)  NOT NULL,
    unit        VARCHAR(20)  NOT NULL DEFAULT 'QUINTAL',
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_crops_code UNIQUE (code),
    CONSTRAINT ck_crops_category CHECK (category IN
        ('CEREAL', 'PULSE', 'OILSEED', 'VEGETABLE', 'FRUIT', 'PLANTATION', 'FIBRE', 'SPICE'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE crop_varieties (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    crop_id     BIGINT       NOT NULL,
    name        VARCHAR(60)  NOT NULL,         -- as written in the market report, e.g. "Local", "Hybrid"
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_crop_varieties UNIQUE (crop_id, name),
    CONSTRAINT fk_crop_varieties_crop FOREIGN KEY (crop_id) REFERENCES crops (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE markets (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    code         VARCHAR(20)   NOT NULL,
    name_en      VARCHAR(120)  NOT NULL,
    name_kn      VARCHAR(120)  NOT NULL,
    district_id  BIGINT        NOT NULL,
    market_type  VARCHAR(20)   NOT NULL DEFAULT 'APMC',
    latitude     DECIMAL(9, 6) NULL,           -- filled in Phase 4 (maps and distance)
    longitude    DECIMAL(9, 6) NULL,
    active       BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at   TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_markets_code UNIQUE (code),
    CONSTRAINT fk_markets_district FOREIGN KEY (district_id) REFERENCES districts (id),
    CONSTRAINT ck_markets_type CHECK (market_type IN ('APMC', 'SUB_YARD'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- Where a price came from. is_demo = TRUE means "made-up numbers for testing only".
CREATE TABLE price_sources (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    code         VARCHAR(30)   NOT NULL,
    name         VARCHAR(150)  NOT NULL,
    website      VARCHAR(255)  NULL,
    is_demo      BOOLEAN       NOT NULL,
    description  VARCHAR(500)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_price_sources_code UNIQUE (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- One row per CSV file an admin uploads, so an upload can be traced and undone.
CREATE TABLE price_import_batches (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    source_id         BIGINT        NOT NULL,
    source_reference  VARCHAR(255)  NOT NULL,  -- e.g. "Agmarknet report for Kolar, downloaded 02-12-2026"
    file_name         VARCHAR(255)  NOT NULL,
    rows_total        INT           NOT NULL,
    rows_imported     INT           NOT NULL,
    rows_duplicate    INT           NOT NULL,
    uploaded_by       BIGINT        NOT NULL,
    created_at        TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT fk_price_batches_source FOREIGN KEY (source_id) REFERENCES price_sources (id),
    CONSTRAINT fk_price_batches_user FOREIGN KEY (uploaded_by) REFERENCES users (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE daily_prices (
    id                BIGINT         NOT NULL AUTO_INCREMENT,
    market_id         BIGINT         NOT NULL,
    crop_id           BIGINT         NOT NULL,
    variety_id        BIGINT         NOT NULL,
    price_date        DATE           NOT NULL,   -- the day the market reported this price
    min_price         DECIMAL(10, 2) NOT NULL,   -- Rs per quintal
    max_price         DECIMAL(10, 2) NOT NULL,
    modal_price       DECIMAL(10, 2) NOT NULL,   -- the most common price that day
    arrival_quintal   DECIMAL(12, 2) NULL,       -- quantity that arrived, if reported
    source_id         BIGINT         NOT NULL,
    batch_id          BIGINT         NOT NULL,
    created_at        TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_daily_prices UNIQUE (market_id, crop_id, variety_id, price_date, source_id),
    CONSTRAINT fk_daily_prices_market FOREIGN KEY (market_id) REFERENCES markets (id),
    CONSTRAINT fk_daily_prices_crop FOREIGN KEY (crop_id) REFERENCES crops (id),
    CONSTRAINT fk_daily_prices_variety FOREIGN KEY (variety_id) REFERENCES crop_varieties (id),
    CONSTRAINT fk_daily_prices_source FOREIGN KEY (source_id) REFERENCES price_sources (id),
    CONSTRAINT fk_daily_prices_batch FOREIGN KEY (batch_id) REFERENCES price_import_batches (id) ON DELETE CASCADE,
    CONSTRAINT ck_daily_prices_positive CHECK (min_price > 0 AND max_price > 0 AND modal_price > 0),
    CONSTRAINT ck_daily_prices_order CHECK (min_price <= modal_price AND modal_price <= max_price)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE INDEX idx_daily_prices_crop_date ON daily_prices (crop_id, price_date);
CREATE INDEX idx_daily_prices_market_crop_date ON daily_prices (market_id, crop_id, price_date);

-- ---------------------------------------------------------------------
-- Reference data
-- ---------------------------------------------------------------------
INSERT INTO price_sources (code, name, website, is_demo, description) VALUES
('DEMO',      'DEMO sample data (not real prices)', NULL, TRUE,
 'Made-up numbers for testing the app. Never use them for real decisions.'),
('AGMARKNET', 'Agmarknet (Government of India)', 'https://agmarknet.gov.in', FALSE,
 'Admin downloads the official report and uploads it as CSV.'),
('KSAMB',     'Karnataka State Agricultural Marketing Board', NULL, FALSE,
 'Admin copies the official Karnataka APMC report into CSV.'),
('APMC_BOARD','APMC notice board / office', NULL, FALSE,
 'Admin enters prices from an APMC''s own published rate list.');

INSERT INTO crops (code, name_en, name_kn, category) VALUES
('PADDY',      'Paddy',          'ಭತ್ತ',                 'CEREAL'),
('RAGI',       'Ragi',           'ರಾಗಿ',                 'CEREAL'),
('MAIZE',      'Maize',          'ಮೆಕ್ಕೆಜೋಳ',            'CEREAL'),
('JOWAR',      'Jowar',          'ಜೋಳ',                  'CEREAL'),
('TUR',        'Tur (Red gram)', 'ತೊಗರಿ',                'PULSE'),
('BENGALGRAM', 'Bengal gram',    'ಕಡಲೆ',                 'PULSE'),
('GREENGRAM',  'Green gram',     'ಹೆಸರು',                'PULSE'),
('GROUNDNUT',  'Groundnut',      'ಶೇಂಗಾ',                'OILSEED'),
('SUNFLOWER',  'Sunflower',      'ಸೂರ್ಯಕಾಂತಿ',           'OILSEED'),
('ONION',      'Onion',          'ಈರುಳ್ಳಿ',              'VEGETABLE'),
('TOMATO',     'Tomato',         'ಟೊಮೆಟೊ',               'VEGETABLE'),
('POTATO',     'Potato',         'ಆಲೂಗಡ್ಡೆ',             'VEGETABLE'),
('GREENCHILLI','Green chilli',   'ಹಸಿ ಮೆಣಸಿನಕಾಯಿ',       'VEGETABLE'),
('BANANA',     'Banana',         'ಬಾಳೆಹಣ್ಣು',            'FRUIT'),
('COCONUT',    'Coconut',        'ತೆಂಗಿನಕಾಯಿ',           'PLANTATION'),
('ARECANUT',   'Arecanut',       'ಅಡಿಕೆ',                'PLANTATION'),
('COTTON',     'Cotton',         'ಹತ್ತಿ',                'FIBRE'),
('DRYCHILLI',  'Dry chilli',     'ಒಣ ಮೆಣಸಿನಕಾಯಿ',        'SPICE'),
('TURMERIC',   'Turmeric',       'ಅರಿಶಿನ',               'SPICE');

-- Every crop gets a general variety, used when a report does not name one.
INSERT INTO crop_varieties (crop_id, name) SELECT id, 'Other' FROM crops;

INSERT INTO markets (code, name_en, name_kn, district_id) VALUES
('BLR-APMC', 'Bengaluru APMC',     'ಬೆಂಗಳೂರು ಎಪಿಎಂಸಿ',     (SELECT id FROM districts WHERE code = 'BRU')),
('MYS-APMC', 'Mysuru APMC',        'ಮೈಸೂರು ಎಪಿಎಂಸಿ',       (SELECT id FROM districts WHERE code = 'MYS')),
('MDY-APMC', 'Mandya APMC',        'ಮಂಡ್ಯ ಎಪಿಎಂಸಿ',        (SELECT id FROM districts WHERE code = 'MDY')),
('KLR-APMC', 'Kolar APMC',         'ಕೋಲಾರ ಎಪಿಎಂಸಿ',        (SELECT id FROM districts WHERE code = 'KLR')),
('CBP-APMC', 'Chikkaballapur APMC','ಚಿಕ್ಕಬಳ್ಳಾಪುರ ಎಪಿಎಂಸಿ', (SELECT id FROM districts WHERE code = 'CBP')),
('TMK-APMC', 'Tumakuru APMC',      'ತುಮಕೂರು ಎಪಿಎಂಸಿ',      (SELECT id FROM districts WHERE code = 'TMK')),
('HSN-APMC', 'Hassan APMC',        'ಹಾಸನ ಎಪಿಎಂಸಿ',         (SELECT id FROM districts WHERE code = 'HSN')),
('SMG-APMC', 'Shivamogga APMC',    'ಶಿವಮೊಗ್ಗ ಎಪಿಎಂಸಿ',     (SELECT id FROM districts WHERE code = 'SMG')),
('DVG-APMC', 'Davanagere APMC',    'ದಾವಣಗೆರೆ ಎಪಿಎಂಸಿ',     (SELECT id FROM districts WHERE code = 'DVG')),
('CTA-APMC', 'Chitradurga APMC',   'ಚಿತ್ರದುರ್ಗ ಎಪಿಎಂಸಿ',   (SELECT id FROM districts WHERE code = 'CTA')),
('HBL-APMC', 'Hubballi APMC',      'ಹುಬ್ಬಳ್ಳಿ ಎಪಿಎಂಸಿ',     (SELECT id FROM districts WHERE code = 'DWD')),
('GDG-APMC', 'Gadag APMC',         'ಗದಗ ಎಪಿಎಂಸಿ',          (SELECT id FROM districts WHERE code = 'GDG')),
('RNR-APMC', 'Ranebennur APMC',    'ರಾಣೆಬೆನ್ನೂರು ಎಪಿಎಂಸಿ',  (SELECT id FROM districts WHERE code = 'HVR')),
('BGM-APMC', 'Belagavi APMC',      'ಬೆಳಗಾವಿ ಎಪಿಎಂಸಿ',      (SELECT id FROM districts WHERE code = 'BGM')),
('KLB-APMC', 'Kalaburagi APMC',    'ಕಲಬುರಗಿ ಎಪಿಎಂಸಿ',      (SELECT id FROM districts WHERE code = 'KLB')),
('RCR-APMC', 'Raichur APMC',       'ರಾಯಚೂರು ಎಪಿಎಂಸಿ',      (SELECT id FROM districts WHERE code = 'RCR')),
('BLY-APMC', 'Ballari APMC',       'ಬಳ್ಳಾರಿ ಎಪಿಎಂಸಿ',      (SELECT id FROM districts WHERE code = 'BLR')),
('VJP-APMC', 'Vijayapura APMC',    'ವಿಜಯಪುರ ಎಪಿಎಂಸಿ',      (SELECT id FROM districts WHERE code = 'VJP')),
('BDR-APMC', 'Bidar APMC',         'ಬೀದರ್ ಎಪಿಎಂಸಿ',        (SELECT id FROM districts WHERE code = 'BDR')),
('SRS-APMC', 'Sirsi APMC',         'ಶಿರಸಿ ಎಪಿಎಂಸಿ',        (SELECT id FROM districts WHERE code = 'UKA'));
