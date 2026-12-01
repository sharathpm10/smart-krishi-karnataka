-- =====================================================================
-- V1: Karnataka districts (reference data)
-- Flyway runs this ONCE, automatically, when the backend starts.
-- Never edit this file after it has run; create V2__..., V3__... instead.
--
-- Source note: 31 districts as listed by the Government of Karnataka.
-- Ramanagara district was renamed "Bengaluru South" in 2025.
-- Verify names against the official Karnataka government list before
-- using them in your report.
-- =====================================================================
CREATE TABLE districts (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    code        VARCHAR(10)  NOT NULL,
    name_en     VARCHAR(100) NOT NULL,
    name_kn     VARCHAR(100) NOT NULL,
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_districts_code UNIQUE (code),
    CONSTRAINT uk_districts_name_en UNIQUE (name_en)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

INSERT INTO districts (code, name_en, name_kn) VALUES
('BGK', 'Bagalkot',          'ಬಾಗಲಕೋಟೆ'),
('BLR', 'Ballari',           'ಬಳ್ಳಾರಿ'),
('BGM', 'Belagavi',          'ಬೆಳಗಾವಿ'),
('BRR', 'Bengaluru Rural',   'ಬೆಂಗಳೂರು ಗ್ರಾಮಾಂತರ'),
('BSO', 'Bengaluru South',   'ಬೆಂಗಳೂರು ದಕ್ಷಿಣ'),
('BRU', 'Bengaluru Urban',   'ಬೆಂಗಳೂರು ನಗರ'),
('BDR', 'Bidar',             'ಬೀದರ್'),
('CMN', 'Chamarajanagar',    'ಚಾಮರಾಜನಗರ'),
('CBP', 'Chikkaballapur',    'ಚಿಕ್ಕಬಳ್ಳಾಪುರ'),
('CKM', 'Chikkamagaluru',    'ಚಿಕ್ಕಮಗಳೂರು'),
('CTA', 'Chitradurga',       'ಚಿತ್ರದುರ್ಗ'),
('DKA', 'Dakshina Kannada',  'ದಕ್ಷಿಣ ಕನ್ನಡ'),
('DVG', 'Davanagere',        'ದಾವಣಗೆರೆ'),
('DWD', 'Dharwad',           'ಧಾರವಾಡ'),
('GDG', 'Gadag',             'ಗದಗ'),
('HSN', 'Hassan',            'ಹಾಸನ'),
('HVR', 'Haveri',            'ಹಾವೇರಿ'),
('KLB', 'Kalaburagi',        'ಕಲಬುರಗಿ'),
('KDG', 'Kodagu',            'ಕೊಡಗು'),
('KLR', 'Kolar',             'ಕೋಲಾರ'),
('KPL', 'Koppal',            'ಕೊಪ್ಪಳ'),
('MDY', 'Mandya',            'ಮಂಡ್ಯ'),
('MYS', 'Mysuru',            'ಮೈಸೂರು'),
('RCR', 'Raichur',           'ರಾಯಚೂರು'),
('SMG', 'Shivamogga',        'ಶಿವಮೊಗ್ಗ'),
('TMK', 'Tumakuru',          'ತುಮಕೂರು'),
('UDP', 'Udupi',             'ಉಡುಪಿ'),
('UKA', 'Uttara Kannada',    'ಉತ್ತರ ಕನ್ನಡ'),
('VJP', 'Vijayapura',        'ವಿಜಯಪುರ'),
('VJN', 'Vijayanagara',      'ವಿಜಯನಗರ'),
('YDG', 'Yadgir',            'ಯಾದಗಿರಿ');
