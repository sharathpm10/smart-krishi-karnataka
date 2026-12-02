-- =====================================================================
-- V8: more Karnataka APMC markets and vegetables (demo-ready with real data)
--
-- Chosen from the names the REAL data.gov.in feed sent on 02-12-2026 that the
-- app could not match (Price uploads page, "names not matched yet").
-- Coordinates are APPROXIMATE TOWN CENTRES (same rule as V4), not the exact
-- APMC yard gate. An admin can correct them with PUT /api/admin/markets/{id}/location.
-- Kannada names: please have a Kannada speaker check them once.
-- =====================================================================

INSERT INTO markets (code, name_en, name_kn, district_id, latitude, longitude, location_note) VALUES
('RMN-APMC', 'Ramanagara APMC',     'ರಾಮನಗರ ಎಪಿಎಂಸಿ',       (SELECT id FROM districts WHERE code = 'BSO'), 12.7209, 77.2799, 'APPROX_TOWN_CENTRE'),
('BNP-APMC', 'Bangarpet APMC',      'ಬಂಗಾರಪೇಟೆ ಎಪಿಎಂಸಿ',     (SELECT id FROM districts WHERE code = 'KLR'), 12.9930, 78.1770, 'APPROX_TOWN_CENTRE'),
('DBP-APMC', 'Doddaballapur APMC',  'ದೊಡ್ಡಬಳ್ಳಾಪುರ ಎಪಿಎಂಸಿ',  (SELECT id FROM districts WHERE code = 'BRR'), 13.2920, 77.5430, 'APPROX_TOWN_CENTRE'),
('HSK-APMC', 'Hoskote APMC',        'ಹೊಸಕೋಟೆ ಎಪಿಎಂಸಿ',       (SELECT id FROM districts WHERE code = 'BRR'), 13.0700, 77.7980, 'APPROX_TOWN_CENTRE'),
('CMN-APMC', 'Chamarajanagar APMC', 'ಚಾಮರಾಜನಗರ ಎಪಿಎಂಸಿ',     (SELECT id FROM districts WHERE code = 'CMN'), 11.9261, 76.9437, 'APPROX_TOWN_CENTRE'),
('HNL-APMC', 'Honnali APMC',        'ಹೊನ್ನಾಳಿ ಎಪಿಎಂಸಿ',       (SELECT id FROM districts WHERE code = 'DVG'), 14.2390, 75.6450, 'APPROX_TOWN_CENTRE'),
('BGP-APMC', 'Bagepalli APMC',      'ಬಾಗೇಪಲ್ಲಿ ಎಪಿಎಂಸಿ',       (SELECT id FROM districts WHERE code = 'CBP'), 13.7840, 77.7930, 'APPROX_TOWN_CENTRE'),
('KDR-APMC', 'Kadur APMC',          'ಕಡೂರು ಎಪಿಎಂಸಿ',         (SELECT id FROM districts WHERE code = 'CKM'), 13.5530, 76.0120, 'APPROX_TOWN_CENTRE'),
('KMT-APMC', 'Kumta APMC',          'ಕುಮಟಾ ಎಪಿಎಂಸಿ',         (SELECT id FROM districts WHERE code = 'UKA'), 14.4250, 74.4180, 'APPROX_TOWN_CENTRE'),
('SDN-APMC', 'Sindhanur APMC',      'ಸಿಂಧನೂರು ಎಪಿಎಂಸಿ',      (SELECT id FROM districts WHERE code = 'RCR'), 15.7700, 76.7560, 'APPROX_TOWN_CENTRE'),
('TTH-APMC', 'Thirthahalli APMC',   'ತೀರ್ಥಹಳ್ಳಿ ಎಪಿಎಂಸಿ',     (SELECT id FROM districts WHERE code = 'SMG'), 13.6880, 75.2430, 'APPROX_TOWN_CENTRE');

INSERT INTO crops (code, name_en, name_kn, category) VALUES
('BRINJAL',     'Brinjal',        'ಬದನೆಕಾಯಿ',   'VEGETABLE'),
('BEANS',       'Beans',          'ಹುರುಳಿಕಾಯಿ',  'VEGETABLE'),
('CABBAGE',     'Cabbage',        'ಎಲೆಕೋಸು',    'VEGETABLE'),
('CAULIFLOWER', 'Cauliflower',    'ಹೂಕೋಸು',     'VEGETABLE'),
('CARROT',      'Carrot',         'ಕ್ಯಾರೆಟ್',     'VEGETABLE'),
('BEETROOT',    'Beetroot',       'ಬೀಟ್ರೂಟ್',     'VEGETABLE'),
('LADIESFINGER','Ladies finger',  'ಬೆಂಡೆಕಾಯಿ',   'VEGETABLE'),
('RADISH',      'Radish',         'ಮೂಲಂಗಿ',     'VEGETABLE'),
('RIDGEGOURD',  'Ridge gourd',    'ಹೀರೇಕಾಯಿ',   'VEGETABLE'),
('BITTERGOURD', 'Bitter gourd',   'ಹಾಗಲಕಾಯಿ',   'VEGETABLE'),
('CUCUMBER',    'Cucumber',       'ಸೌತೆಕಾಯಿ',    'VEGETABLE'),
('KNOLKHOL',    'Knol khol',      'ನವಿಲುಕೋಸು',  'VEGETABLE'),
('GINGER',      'Ginger (green)', 'ಹಸಿ ಶುಂಠಿ',   'SPICE');

-- Every crop gets the general variety, as in V3.
INSERT INTO crop_varieties (crop_id, name)
SELECT c.id, 'Other' FROM crops c
WHERE c.code IN ('BRINJAL','BEANS','CABBAGE','CAULIFLOWER','CARROT','BEETROOT','LADIESFINGER',
                 'RADISH','RIDGEGOURD','BITTERGOURD','CUCUMBER','KNOLKHOL','GINGER')
  AND NOT EXISTS (SELECT 1 FROM crop_varieties v WHERE v.crop_id = c.id AND v.name = 'Other');

-- If the admin had marked one of these names as "ignore" before, remove that,
-- otherwise the "ignore" would win over the new market/crop.
-- (external_name is stored normalised: lowercase letters and digits only.)
DELETE FROM price_feed_aliases
WHERE market_id IS NULL AND crop_id IS NULL AND kind = 'MARKET'
  AND (external_name LIKE 'ramanagara%' OR external_name LIKE 'bangarpet%' OR external_name LIKE 'bangarapet%'
    OR external_name LIKE 'doddaballapur%' OR external_name LIKE 'hoskote%' OR external_name LIKE 'hosakote%'
    OR external_name LIKE 'chamarajanagar%' OR external_name LIKE 'chamrajnagar%' OR external_name LIKE 'honnali%'
    OR external_name LIKE 'bagepalli%' OR external_name LIKE 'kadur%' OR external_name LIKE 'kumta%'
    OR external_name LIKE 'sindhanur%' OR external_name LIKE 'sindhanoor%' OR external_name LIKE 'thirthahalli%'
    OR external_name LIKE 'tirthahalli%');
DELETE FROM price_feed_aliases
WHERE market_id IS NULL AND crop_id IS NULL AND kind = 'CROP'
  AND (external_name LIKE 'brinjal%' OR external_name = 'beans' OR external_name LIKE 'cabbage%'
    OR external_name LIKE 'cauliflower%' OR external_name LIKE 'carrot%' OR external_name LIKE 'beetroot%'
    OR external_name LIKE 'bhindi%' OR external_name LIKE 'ladiesfinger%' OR external_name LIKE 'raddish%'
    OR external_name LIKE 'radish%' OR external_name LIKE 'ridgeguard%' OR external_name LIKE 'ridgegourd%'
    OR external_name LIKE 'bittergourd%' OR external_name LIKE 'cucumbar%' OR external_name LIKE 'cucumber%'
    OR external_name LIKE 'knoolkhol%' OR external_name LIKE 'knolkhol%' OR external_name LIKE 'ginger%');

-- Spellings used by Agmarknet / data.gov.in that the automatic matching would miss.
-- INSERT IGNORE: if the admin already added the same name, keep the admin's choice.
INSERT IGNORE INTO price_feed_aliases (kind, external_name, market_id) VALUES
('MARKET', 'chamrajnagar',   (SELECT id FROM markets WHERE code = 'CMN-APMC')),
('MARKET', 'doddaballapura', (SELECT id FROM markets WHERE code = 'DBP-APMC')),
('MARKET', 'hosakote',       (SELECT id FROM markets WHERE code = 'HSK-APMC')),
('MARKET', 'bangarapet',     (SELECT id FROM markets WHERE code = 'BNP-APMC')),
('MARKET', 'sindhanoor',     (SELECT id FROM markets WHERE code = 'SDN-APMC')),
('MARKET', 'tirthahalli',    (SELECT id FROM markets WHERE code = 'TTH-APMC')),
('MARKET', 'kumata',         (SELECT id FROM markets WHERE code = 'KMT-APMC'));

INSERT IGNORE INTO price_feed_aliases (kind, external_name, crop_id) VALUES
('CROP', 'knoolkhol',  (SELECT id FROM crops WHERE code = 'KNOLKHOL')),
('CROP', 'raddish',    (SELECT id FROM crops WHERE code = 'RADISH')),
('CROP', 'ridgeguard', (SELECT id FROM crops WHERE code = 'RIDGEGOURD')),
('CROP', 'cucumbar',   (SELECT id FROM crops WHERE code = 'CUCUMBER')),
('CROP', 'bhindi',     (SELECT id FROM crops WHERE code = 'LADIESFINGER'));
