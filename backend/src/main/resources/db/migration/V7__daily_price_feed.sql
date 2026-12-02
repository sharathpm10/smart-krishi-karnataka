-- =====================================================================
-- Phase 7b: automatic daily prices from data.gov.in (Open Government Data
-- Platform India). The dataset republishes Agmarknet's daily mandi prices.
-- =====================================================================

-- The new price source. Prices fetched automatically are linked to it, so the
-- app always shows where a price came from.
INSERT INTO price_sources (code, name, website, is_demo, description) VALUES
('OGD_DATAGOVIN', 'Agmarknet via data.gov.in (OGD Platform India)', 'https://www.data.gov.in', FALSE,
 'Fetched automatically every day from the data.gov.in API (dataset: current daily price of various commodities from various markets, sourced from Agmarknet). Open data under the Government Open Data License - India.');

-- Automatic uploads have no admin user behind them.
ALTER TABLE price_import_batches MODIFY COLUMN uploaded_by BIGINT NULL;

-- One row per fetch (automatic or "Import now").
CREATE TABLE price_fetch_runs (
    id                 BIGINT        NOT NULL AUTO_INCREMENT,
    started_at         TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    finished_at        TIMESTAMP     NULL,
    trigger_type       VARCHAR(10)   NOT NULL,          -- AUTO or MANUAL
    triggered_by       BIGINT        NULL,              -- admin for MANUAL
    status             VARCHAR(10)   NOT NULL,          -- RUNNING, OK, NO_DATA, FAILED
    records_received   INT           NOT NULL DEFAULT 0, -- everything the API returned
    records_state      INT           NOT NULL DEFAULT 0, -- of those, Karnataka
    rows_matched       INT           NOT NULL DEFAULT 0, -- market AND crop known to this app
    rows_imported      INT           NOT NULL DEFAULT 0,
    rows_duplicate     INT           NOT NULL DEFAULT 0, -- already stored earlier
    rows_unmatched     INT           NOT NULL DEFAULT 0, -- market or crop unknown
    rows_ignored       INT           NOT NULL DEFAULT 0, -- market or crop the admin marked "not ours"
    rows_invalid       INT           NOT NULL DEFAULT 0, -- bad prices/date, or repeated grades
    batch_id           BIGINT        NULL,
    message            VARCHAR(500)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_fetch_runs_user FOREIGN KEY (triggered_by) REFERENCES users (id),
    CONSTRAINT fk_fetch_runs_batch FOREIGN KEY (batch_id) REFERENCES price_import_batches (id) ON DELETE SET NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- Names used by data.gov.in that mean one of our markets or crops.
-- external_name is stored NORMALISED (lowercase letters and digits only).
-- Both market_id and crop_id NULL = "not one of our markets/crops: ignore this name".
CREATE TABLE price_feed_aliases (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    kind           VARCHAR(10)  NOT NULL,              -- MARKET or CROP
    external_name  VARCHAR(120) NOT NULL,
    market_id      BIGINT       NULL,
    crop_id        BIGINT       NULL,
    created_by     BIGINT       NULL,                  -- NULL = shipped with the app
    created_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_feed_alias UNIQUE (kind, external_name),
    CONSTRAINT fk_feed_alias_market FOREIGN KEY (market_id) REFERENCES markets (id),
    CONSTRAINT fk_feed_alias_crop FOREIGN KEY (crop_id) REFERENCES crops (id),
    CONSTRAINT fk_feed_alias_user FOREIGN KEY (created_by) REFERENCES users (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- Names seen in the feed that the app could not match yet. The admin maps or ignores them.
CREATE TABLE price_feed_unmatched (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    kind           VARCHAR(10)  NOT NULL,
    external_name  VARCHAR(120) NOT NULL,              -- as the feed wrote it (for display)
    normalized     VARCHAR(120) NOT NULL,
    district       VARCHAR(120) NULL,                  -- district given by the feed (for markets)
    seen_count     INT          NOT NULL DEFAULT 0,
    last_seen_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_feed_unmatched UNIQUE (kind, normalized)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- Older English spellings of our market towns (official renaming of 2014 and common
-- transliterations). The app matches the new spellings by itself; these cover the old ones.
-- The admin can add more from the admin page if the feed uses another spelling.
INSERT INTO price_feed_aliases (kind, external_name, market_id) VALUES
('MARKET', 'bangalore',      (SELECT id FROM markets WHERE code = 'BLR-APMC')),
('MARKET', 'mysore',         (SELECT id FROM markets WHERE code = 'MYS-APMC')),
('MARKET', 'tumkur',         (SELECT id FROM markets WHERE code = 'TMK-APMC')),
('MARKET', 'shimoga',        (SELECT id FROM markets WHERE code = 'SMG-APMC')),
('MARKET', 'davangere',      (SELECT id FROM markets WHERE code = 'DVG-APMC')),
('MARKET', 'chickballapur',  (SELECT id FROM markets WHERE code = 'CBP-APMC')),
('MARKET', 'chikkaballapura',(SELECT id FROM markets WHERE code = 'CBP-APMC')),
('MARKET', 'hubli',          (SELECT id FROM markets WHERE code = 'HBL-APMC')),
('MARKET', 'belgaum',        (SELECT id FROM markets WHERE code = 'BGM-APMC')),
('MARKET', 'gulbarga',       (SELECT id FROM markets WHERE code = 'KLB-APMC')),
('MARKET', 'bellary',        (SELECT id FROM markets WHERE code = 'BLY-APMC')),
('MARKET', 'bijapur',        (SELECT id FROM markets WHERE code = 'VJP-APMC')),
('MARKET', 'ranibennur',     (SELECT id FROM markets WHERE code = 'RNR-APMC'));

-- Commodity names in the Agmarknet style that the automatic matching would miss.
INSERT INTO price_feed_aliases (kind, external_name, crop_id) VALUES
('CROP', 'drychillies',  (SELECT id FROM crops WHERE code = 'DRYCHILLI')),
('CROP', 'arhar',        (SELECT id FROM crops WHERE code = 'TUR')),
('CROP', 'gram',         (SELECT id FROM crops WHERE code = 'BENGALGRAM')),
('CROP', 'moong',        (SELECT id FROM crops WHERE code = 'GREENGRAM')),
('CROP', 'betelnut',     (SELECT id FROM crops WHERE code = 'ARECANUT')),
('CROP', 'dhan',         (SELECT id FROM crops WHERE code = 'PADDY'));
