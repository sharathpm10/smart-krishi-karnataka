-- =====================================================================
-- V9: the rest of the names the REAL data.gov.in feed sent on 02-12-2026
--
-- Source: the admin's "names not matched yet" list (99 names: 37 markets, 62 crops).
--   * 37 Karnataka APMC markets are added.
--   * 43 crops are added; 3 feed names are mapped to crops that already exist.
--   * 8 processed products (rice, dals, dry grapes) are marked "not one of our crops":
--     the app compares FARM-GATE produce, and milled rice is not paddy.
--   * 4 names are left for the admin to decide in the app, because the right meaning is unsure:
--     Chilly Capsicum, Gur(Jaggery), Ground Nut Seed, Banana - Green.
-- District = the district the feed itself gave for the market.
-- Coordinates are APPROXIMATE TOWN CENTRES (same rule as V4/V8), not the exact APMC
-- yard gate. An admin can correct them with PUT /api/admin/markets/{id}/location.
-- Kannada names: please have a Kannada speaker check them once.
-- =====================================================================

INSERT INTO markets (code, name_en, name_kn, district_id, latitude, longitude, location_note) VALUES
('BGK-APMC', 'Bagalkot APMC',           'ಬಾಗಲಕೋಟೆ ಎಪಿಎಂಸಿ',        (SELECT id FROM districts WHERE code = 'BGK'), 16.1817, 75.6958, 'APPROX_TOWN_CENTRE'),
('BTW-APMC', 'Bantwal APMC',            'ಬಂಟ್ವಾಳ ಎಪಿಎಂಸಿ',          (SELECT id FROM districts WHERE code = 'DKA'), 12.8906, 75.0349, 'APPROX_TOWN_CENTRE'),
('GVT-APMC', 'Gangavathi APMC',         'ಗಂಗಾವತಿ ಎಪಿಎಂಸಿ',          (SELECT id FROM districts WHERE code = 'KPL'), 15.4319, 76.5315, 'APPROX_TOWN_CENTRE'),
('KTR-APMC', 'Kottur APMC',             'ಕೊಟ್ಟೂರು ಎಪಿಎಂಸಿ',         (SELECT id FROM districts WHERE code = 'VJN'), 14.8235, 76.2296, 'APPROX_TOWN_CENTRE'),
('MBG-APMC', 'Mulbagal APMC',           'ಮುಳಬಾಗಿಲು ಎಪಿಎಂಸಿ',        (SELECT id FROM districts WHERE code = 'KLR'), 13.1650, 78.3930, 'APPROX_TOWN_CENTRE'),
('PTR-APMC', 'Puttur APMC',             'ಪುತ್ತೂರು ಎಪಿಎಂಸಿ',         (SELECT id FROM districts WHERE code = 'DKA'), 12.7594, 75.2017, 'APPROX_TOWN_CENTRE'),
('CNG-APMC', 'Channagiri APMC',         'ಚನ್ನಗಿರಿ ಎಪಿಎಂಸಿ',          (SELECT id FROM districts WHERE code = 'DVG'), 14.0247, 75.9265, 'APPROX_TOWN_CENTRE'),
('GDP-APMC', 'Gundlupet APMC',          'ಗುಂಡ್ಲುಪೇಟೆ ಎಪಿಎಂಸಿ',       (SELECT id FROM districts WHERE code = 'CMN'), 11.8087, 76.6906, 'APPROX_TOWN_CENTRE'),
('HVR-APMC', 'Haveri APMC',             'ಹಾವೇರಿ ಎಪಿಎಂಸಿ',           (SELECT id FROM districts WHERE code = 'HVR'), 14.7951, 75.3991, 'APPROX_TOWN_CENTRE'),
('KRP-APMC', 'K.R. Pet APMC',           'ಕೆ.ಆರ್. ಪೇಟೆ ಎಪಿಎಂಸಿ',      (SELECT id FROM districts WHERE code = 'MDY'), 12.6566, 76.4889, 'APPROX_TOWN_CENTRE'),
('PDV-APMC', 'Pandavapura APMC',        'ಪಾಂಡವಪುರ ಎಪಿಎಂಸಿ',         (SELECT id FROM districts WHERE code = 'MDY'), 12.4967, 76.6738, 'APPROX_TOWN_CENTRE'),
('SGR-APMC', 'Sagar APMC',              'ಸಾಗರ ಎಪಿಎಂಸಿ',             (SELECT id FROM districts WHERE code = 'SMG'), 14.1667, 75.0333, 'APPROX_TOWN_CENTRE'),
('SRP-APMC', 'Srirangapatna APMC',      'ಶ್ರೀರಂಗಪಟ್ಟಣ ಎಪಿಎಂಸಿ',      (SELECT id FROM districts WHERE code = 'MDY'), 12.4144, 76.7044, 'APPROX_TOWN_CENTRE'),
('SLY-APMC', 'Sullia APMC',             'ಸುಳ್ಯ ಎಪಿಎಂಸಿ',             (SELECT id FROM districts WHERE code = 'DKA'), 12.5580, 75.3870, 'APPROX_TOWN_CENTRE'),
('BHL-APMC', 'Bailhongal APMC',         'ಬೈಲಹೊಂಗಲ ಎಪಿಎಂಸಿ',         (SELECT id FROM districts WHERE code = 'BGM'), 15.8137, 74.8589, 'APPROX_TOWN_CENTRE'),
('HLY-APMC', 'Haliyal APMC',            'ಹಳಿಯಾಳ ಎಪಿಎಂಸಿ',           (SELECT id FROM districts WHERE code = 'UKA'), 15.3295, 74.7584, 'APPROX_TOWN_CENTRE'),
('HPH-APMC', 'Harapanahalli APMC',      'ಹರಪನಹಳ್ಳಿ ಎಪಿಎಂಸಿ',        (SELECT id FROM districts WHERE code = 'DVG'), 14.7878, 75.9896, 'APPROX_TOWN_CENTRE'),
('HRY-APMC', 'Hiriyur APMC',            'ಹಿರಿಯೂರು ಎಪಿಎಂಸಿ',         (SELECT id FROM districts WHERE code = 'CTA'), 13.9446, 76.6172, 'APPROX_TOWN_CENTRE'),
('HLK-APMC', 'Holalkere APMC',          'ಹೊಳಲ್ಕೆರೆ ಎಪಿಎಂಸಿ',         (SELECT id FROM districts WHERE code = 'CTA'), 14.0430, 76.1850, 'APPROX_TOWN_CENTRE'),
('HNV-APMC', 'Honnavar APMC',           'ಹೊನ್ನಾವರ ಎಪಿಎಂಸಿ',         (SELECT id FROM districts WHERE code = 'UKA'), 14.2798, 74.4439, 'APPROX_TOWN_CENTRE'),
('KMP-APMC', 'Kampli APMC',             'ಕಂಪ್ಲಿ ಎಪಿಎಂಸಿ',            (SELECT id FROM districts WHERE code = 'BLR'), 15.4063, 76.6000, 'APPROX_TOWN_CENTRE'),
('KDP-APMC', 'Kundapura APMC',          'ಕುಂದಾಪುರ ಎಪಿಎಂಸಿ',          (SELECT id FROM districts WHERE code = 'UDP'), 13.6269, 74.6900, 'APPROX_TOWN_CENTRE'),
('MLR-APMC', 'Malur APMC',              'ಮಾಲೂರು ಎಪಿಎಂಸಿ',           (SELECT id FROM districts WHERE code = 'KLR'), 13.0037, 77.9383, 'APPROX_TOWN_CENTRE'),
('SKP-APMC', 'Shikaripura APMC',        'ಶಿಕಾರಿಪುರ ಎಪಿಎಂಸಿ',         (SELECT id FROM districts WHERE code = 'SMG'), 14.2690, 75.3520, 'APPROX_TOWN_CENTRE'),
('SMP-APMC', 'Somwarpet APMC',          'ಸೋಮವಾರಪೇಟೆ ಎಪಿಎಂಸಿ',       (SELECT id FROM districts WHERE code = 'KDG'), 12.5970, 75.8496, 'APPROX_TOWN_CENTRE'),
('CLK-APMC', 'Challakere APMC',         'ಚಳ್ಳಕೆರೆ ಎಪಿಎಂಸಿ',          (SELECT id FROM districts WHERE code = 'CTA'), 14.3120, 76.6530, 'APPROX_TOWN_CENTRE'),
('GNK-APMC', 'Gonikoppal APMC',         'ಗೋಣಿಕೊಪ್ಪಲು ಎಪಿಎಂಸಿ',       (SELECT id FROM districts WHERE code = 'KDG'), 12.1830, 75.9290, 'APPROX_TOWN_CENTRE'),
('HBH-APMC', 'Hagaribommanahalli APMC', 'ಹಗರಿಬೊಮ್ಮನಹಳ್ಳಿ ಎಪಿಎಂಸಿ',   (SELECT id FROM districts WHERE code = 'VJN'), 15.0400, 76.2000, 'APPROX_TOWN_CENTRE'),
('HGD-APMC', 'Hungund APMC',            'ಹುನಗುಂದ ಎಪಿಎಂಸಿ',          (SELECT id FROM districts WHERE code = 'BGK'), 16.0620, 76.0580, 'APPROX_TOWN_CENTRE'),
('KNK-APMC', 'Kanakapura APMC',         'ಕನಕಪುರ ಎಪಿಎಂಸಿ',           (SELECT id FROM districts WHERE code = 'BSO'), 12.5462, 77.4198, 'APPROX_TOWN_CENTRE'),
('KWR-APMC', 'Karwar APMC',             'ಕಾರವಾರ ಎಪಿಎಂಸಿ',           (SELECT id FROM districts WHERE code = 'UKA'), 14.8136, 74.1295, 'APPROX_TOWN_CENTRE'),
('KDC-APMC', 'Kudachi APMC',            'ಕುಡಚಿ ಎಪಿಎಂಸಿ',             (SELECT id FROM districts WHERE code = 'BGM'), 16.6300, 74.8540, 'APPROX_TOWN_CENTRE'),
('KST-APMC', 'Kushtagi APMC',           'ಕುಷ್ಟಗಿ ಎಪಿಎಂಸಿ',            (SELECT id FROM districts WHERE code = 'KPL'), 15.7570, 76.1920, 'APPROX_TOWN_CENTRE'),
('LXM-APMC', 'Lakshmeshwar APMC',       'ಲಕ್ಷ್ಮೇಶ್ವರ ಎಪಿಎಂಸಿ',        (SELECT id FROM districts WHERE code = 'GDG'), 15.1270, 75.4690, 'APPROX_TOWN_CENTRE'),
('PYP-APMC', 'Periyapatna APMC',        'ಪಿರಿಯಾಪಟ್ಟಣ ಎಪಿಎಂಸಿ',       (SELECT id FROM districts WHERE code = 'MYS'), 12.3360, 76.0990, 'APPROX_TOWN_CENTRE'),
('SNP-APMC', 'Srinivaspur APMC',        'ಶ್ರೀನಿವಾಸಪುರ ಎಪಿಎಂಸಿ',      (SELECT id FROM districts WHERE code = 'KLR'), 13.3380, 78.2140, 'APPROX_TOWN_CENTRE'),
('YLP-APMC', 'Yellapur APMC',           'ಯಲ್ಲಾಪುರ ಎಪಿಎಂಸಿ',          (SELECT id FROM districts WHERE code = 'UKA'), 14.9620, 74.7090, 'APPROX_TOWN_CENTRE');

INSERT INTO crops (code, name_en, name_kn, category) VALUES
('CAPSICUM',      'Capsicum',                    'ದೊಣ್ಣೆ ಮೆಣಸಿನಕಾಯಿ', 'VEGETABLE'),
('BOTTLEGOURD',   'Bottle gourd',                'ಸೋರೆಕಾಯಿ',         'VEGETABLE'),
('DRUMSTICK',     'Drumstick',                   'ನುಗ್ಗೆಕಾಯಿ',         'VEGETABLE'),
('SNAKEGOURD',    'Snake gourd',                 'ಪಡುವಲಕಾಯಿ',        'VEGETABLE'),
('PUMPKIN',       'Sweet pumpkin',               'ಸಿಹಿ ಕುಂಬಳಕಾಯಿ',    'VEGETABLE'),
('ASHGOURD',      'White pumpkin (Ash gourd)',   'ಬೂದುಕುಂಬಳಕಾಯಿ',    'VEGETABLE'),
('CHAYOTE',       'Chow chow (Seemebadnekai)',   'ಸೀಮೆಬದನೆಕಾಯಿ',     'VEGETABLE'),
('SWEETPOTATO',   'Sweet potato',                'ಸಿಹಿ ಗೆಣಸು',         'VEGETABLE'),
('GREENTUR',      'Tur pods, green (Thogarikai)','ತೊಗರಿಕಾಯಿ',        'VEGETABLE'),
('IVYGOURD',      'Ivy gourd (Thondekai)',       'ತೊಂಡೆಕಾಯಿ',         'VEGETABLE'),
('ELEPHANTYAM',   'Elephant yam (Suran)',        'ಸುವರ್ಣಗಡ್ಡೆ',        'VEGETABLE'),
('AVARE',         'Field beans (Avarekai)',      'ಅವರೆಕಾಯಿ',         'VEGETABLE'),
('COWPEAVEG',     'Cowpea pods (Alasandikai)',   'ಅಲಸಂದೆಕಾಯಿ',       'VEGETABLE'),
('GREENPEAS',     'Green peas',                  'ಹಸಿ ಬಟಾಣಿ',        'VEGETABLE'),
('GARLIC',        'Garlic',                      'ಬೆಳ್ಳುಳ್ಳಿ',          'SPICE'),
('BLACKPEPPER',   'Black pepper',                'ಕಾಳುಮೆಣಸು',        'SPICE'),
('CORIANDER',     'Coriander seed',              'ಕೊತ್ತಂಬರಿ ಬೀಜ',     'SPICE'),
('FENUGREEK',     'Fenugreek seed (Methi)',      'ಮೆಂತ್ಯ',            'SPICE'),
('TAMARIND',      'Tamarind',                    'ಹುಣಸೆಹಣ್ಣು',        'SPICE'),
('FOXTAILMILLET', 'Foxtail millet (Navane)',     'ನವಣೆ',             'CEREAL'),
('BAJRA',         'Bajra (Pearl millet)',        'ಸಜ್ಜೆ',             'CEREAL'),
('WHEAT',         'Wheat',                       'ಗೋಧಿ',             'CEREAL'),
('COWPEA',        'Cowpea (Alasande)',           'ಅಲಸಂದೆ',           'PULSE'),
('BLACKGRAM',     'Black gram (Urd)',            'ಉದ್ದು',             'PULSE'),
('HORSEGRAM',     'Horse gram',                  'ಹುರುಳಿ',            'PULSE'),
('SOYBEAN',       'Soyabean',                    'ಸೋಯಾಬೀನ್',         'OILSEED'),
('SAFFLOWER',     'Safflower',                   'ಕುಸುಬೆ',            'OILSEED'),
('TENDERCOCONUT', 'Tender coconut',              'ಎಳನೀರು',           'PLANTATION'),
('COPRA',         'Copra',                       'ಕೊಬ್ಬರಿ',            'PLANTATION'),
('POMEGRANATE',   'Pomegranate',                 'ದಾಳಿಂಬೆ',           'FRUIT'),
('APPLE',         'Apple',                       'ಸೇಬು',             'FRUIT'),
('SAPOTA',        'Sapota (Chikoo)',             'ಸಪೋಟ',             'FRUIT'),
('LIME',          'Lime',                        'ನಿಂಬೆಹಣ್ಣು',         'FRUIT'),
('ORANGE',        'Orange',                      'ಕಿತ್ತಳೆ',            'FRUIT'),
('MOSAMBI',       'Mosambi (Sweet lime)',        'ಮೂಸಂಬಿ',           'FRUIT'),
('PAPAYA',        'Papaya',                      'ಪರಂಗಿಹಣ್ಣು',        'FRUIT'),
('PINEAPPLE',     'Pineapple',                   'ಅನಾನಸ್',           'FRUIT'),
('WATERMELON',    'Watermelon',                  'ಕಲ್ಲಂಗಡಿ',          'FRUIT'),
('MUSKMELON',     'Muskmelon',                   'ಕರಬೂಜ',           'FRUIT'),
('GRAPES',        'Grapes',                      'ದ್ರಾಕ್ಷಿ',            'FRUIT'),
('GUAVA',         'Guava',                       'ಸೀಬೆಹಣ್ಣು',         'FRUIT'),
('CUSTARDAPPLE',  'Custard apple (Seethaphal)',  'ಸೀತಾಫಲ',           'FRUIT'),
('BER',           'Ber (Borehannu)',             'ಬೋರೆಹಣ್ಣು',         'FRUIT');

-- Every crop gets the general variety, as in V3.
INSERT INTO crop_varieties (crop_id, name)
SELECT c.id, 'Other' FROM crops c
WHERE NOT EXISTS (SELECT 1 FROM crop_varieties v WHERE v.crop_id = c.id AND v.name = 'Other');

-- If the admin had marked one of these exact feed names as "ignore" in the app, remove that,
-- otherwise the "ignore" would win over the new market/crop.
-- (external_name is stored normalised: lowercase letters and digits only.)
DELETE FROM price_feed_aliases
WHERE market_id IS NULL AND crop_id IS NULL AND kind = 'MARKET' AND external_name IN (
  'bagalkotapmc','bagalkot','bantwalaapmc','bantwala','gangavathiapmc','gangavathi','kotturapmc','kottur',
  'mulbagalapmc','mulbagal','putturapmc','puttur','channagiriapmc','channagiri','gundlupetapmc','gundlupet',
  'haveriapmc','haveri','krpetapmc','krpet','pandavapuraapmc','pandavapura','sagarapmc','sagar',
  'srirangapattanaapmc','srirangapattana','sulyaapmc','sulya','bailahongalapmc','bailahongal',
  'haliyalaapmc','haliyala','harappanahalliapmc','harappanahalli','hiriyurapmc','hiriyur',
  'holalkereapmc','holalkere','honnavarapmc','honnavar','kampliapmc','kampli','kundapuraapmc','kundapura',
  'malurapmc','malur','shikaripuraapmc','shikaripura','somvarpetapmc','somvarpet',
  'challakereapmc','challakere','gonikappalapmc','gonikappal','hbhalliapmc','hbhalli',
  'hungundapmc','hungund','kanakapuraapmc','kanakapura','karwarapmc','karwar','kudchiapmc','kudchi',
  'kustagiapmc','kustagi','laxmeshwarapmc','laxmeshwar','periyapatnaapmc','periyapatna',
  'srinivasapurapmc','srinivasapur','yellapurapmc','yellapur');
DELETE FROM price_feed_aliases
WHERE market_id IS NULL AND crop_id IS NULL AND kind = 'CROP' AND external_name IN (
  'capsicum','bottlegourd','drumstick','garlic','blackpepper','foxtailmilletnavane','redgramarharturwhole',
  'snakeguard','sweetpumpkin','alasandegram','bajrapearlmilletcumbu','pomegranate','seemebadnekai',
  'sunflowersunflowerseed','sweetpotato','tendercoconut','thogrikai','thondekai','apple','chikoossapota',
  'elephantyamsuranamorphophallus','lime','orange','papaya','pineapple','soyabean','watermelon',
  'blackgramurdbeanswhole','bunchbeans','chapparadavare','copra','grapes','greenavarew','karbujamuskmelon',
  'kulthihorsegram','mousambisweetlime','safflower','wheat','alsandikai','borehannu','corrianderseed',
  'cowpealobiakaramani','cowpeaveg','greenpeas','guava','methiseeds','peaswet','seetapal','tamarindfruit',
  'whitepumpkin');

-- Feed spellings that the automatic matching would miss.
-- INSERT IGNORE: if the admin already added the same name, keep the admin's choice.
INSERT IGNORE INTO price_feed_aliases (kind, external_name, market_id) VALUES
('MARKET', 'bantwala',        (SELECT id FROM markets WHERE code = 'BTW-APMC')),
('MARKET', 'srirangapattana', (SELECT id FROM markets WHERE code = 'SRP-APMC')),
('MARKET', 'sulya',           (SELECT id FROM markets WHERE code = 'SLY-APMC')),
('MARKET', 'bailahongal',     (SELECT id FROM markets WHERE code = 'BHL-APMC')),
('MARKET', 'haliyala',        (SELECT id FROM markets WHERE code = 'HLY-APMC')),
('MARKET', 'harappanahalli',  (SELECT id FROM markets WHERE code = 'HPH-APMC')),
('MARKET', 'somvarpet',       (SELECT id FROM markets WHERE code = 'SMP-APMC')),
('MARKET', 'gonikappal',      (SELECT id FROM markets WHERE code = 'GNK-APMC')),
('MARKET', 'hbhalli',         (SELECT id FROM markets WHERE code = 'HBH-APMC')),
('MARKET', 'kudchi',          (SELECT id FROM markets WHERE code = 'KDC-APMC')),
('MARKET', 'kustagi',         (SELECT id FROM markets WHERE code = 'KST-APMC')),
('MARKET', 'laxmeshwar',      (SELECT id FROM markets WHERE code = 'LXM-APMC')),
('MARKET', 'srinivasapur',    (SELECT id FROM markets WHERE code = 'SNP-APMC'));

INSERT IGNORE INTO price_feed_aliases (kind, external_name, crop_id) VALUES
('CROP', 'redgramarharturwhole',   (SELECT id FROM crops WHERE code = 'TUR')),
('CROP', 'sunflowersunflowerseed', (SELECT id FROM crops WHERE code = 'SUNFLOWER')),
('CROP', 'bunchbeans',             (SELECT id FROM crops WHERE code = 'BEANS')),
('CROP', 'snakeguard',             (SELECT id FROM crops WHERE code = 'SNAKEGOURD')),
('CROP', 'alasandegram',           (SELECT id FROM crops WHERE code = 'COWPEA')),
('CROP', 'thogrikai',              (SELECT id FROM crops WHERE code = 'GREENTUR')),
('CROP', 'greenavarew',            (SELECT id FROM crops WHERE code = 'AVARE')),
('CROP', 'chapparadavare',         (SELECT id FROM crops WHERE code = 'AVARE')),
('CROP', 'alsandikai',             (SELECT id FROM crops WHERE code = 'COWPEAVEG')),
('CROP', 'cowpeaveg',              (SELECT id FROM crops WHERE code = 'COWPEAVEG')),
('CROP', 'corrianderseed',         (SELECT id FROM crops WHERE code = 'CORIANDER')),
('CROP', 'methiseeds',             (SELECT id FROM crops WHERE code = 'FENUGREEK')),
('CROP', 'peaswet',                (SELECT id FROM crops WHERE code = 'GREENPEAS')),
('CROP', 'seetapal',               (SELECT id FROM crops WHERE code = 'CUSTARDAPPLE')),
('CROP', 'tamarindfruit',          (SELECT id FROM crops WHERE code = 'TAMARIND'));

-- Processed products: "not one of our crops" (both ids NULL = ignore). The admin can undo this in the app.
INSERT IGNORE INTO price_feed_aliases (kind, external_name) VALUES
('CROP', 'rice'),
('CROP', 'drygrapes'),
('CROP', 'avaredal'),
('CROP', 'chennangidal'),
('CROP', 'bengalgramdalchanadal'),
('CROP', 'blackgramdalurddal'),
('CROP', 'greengramdalmoongdal'),
('CROP', 'redgramsplitarhardalturdal');
