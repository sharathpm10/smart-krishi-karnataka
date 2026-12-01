-- =====================================================================
-- V4: Locations for the net-return calculator (Phase 4)
--
-- IMPORTANT: these coordinates are APPROXIMATE TOWN CENTRES, not the exact
-- gate of each APMC yard. They are good enough to estimate distance for a
-- student project. An admin can correct a market with
-- PUT /api/admin/markets/{id}/location (location_note becomes 'VERIFIED').
-- District centres are the approximate district headquarters town, used
-- only when a farmer has not saved their own location.
-- =====================================================================

ALTER TABLE districts ADD COLUMN centre_town VARCHAR(60) NULL;
ALTER TABLE districts ADD COLUMN latitude DECIMAL(9, 6) NULL;
ALTER TABLE districts ADD COLUMN longitude DECIMAL(9, 6) NULL;

ALTER TABLE markets ADD COLUMN location_note VARCHAR(30) NULL;   -- APPROX_TOWN_CENTRE or VERIFIED

UPDATE districts SET centre_town = 'Bagalkot', latitude = 16.1800, longitude = 75.6960 WHERE code = 'BGK';
UPDATE districts SET centre_town = 'Ballari', latitude = 15.1394, longitude = 76.9214 WHERE code = 'BLR';
UPDATE districts SET centre_town = 'Belagavi', latitude = 15.8497, longitude = 74.4977 WHERE code = 'BGM';
UPDATE districts SET centre_town = 'Devanahalli', latitude = 13.2470, longitude = 77.7120 WHERE code = 'BRR';
UPDATE districts SET centre_town = 'Ramanagara', latitude = 12.7209, longitude = 77.2799 WHERE code = 'BSO';
UPDATE districts SET centre_town = 'Bengaluru', latitude = 12.9716, longitude = 77.5946 WHERE code = 'BRU';
UPDATE districts SET centre_town = 'Bidar', latitude = 17.9104, longitude = 77.5199 WHERE code = 'BDR';
UPDATE districts SET centre_town = 'Chamarajanagar', latitude = 11.9261, longitude = 76.9437 WHERE code = 'CMN';
UPDATE districts SET centre_town = 'Chikkaballapur', latitude = 13.4355, longitude = 77.7315 WHERE code = 'CBP';
UPDATE districts SET centre_town = 'Chikkamagaluru', latitude = 13.3161, longitude = 75.7720 WHERE code = 'CKM';
UPDATE districts SET centre_town = 'Chitradurga', latitude = 14.2251, longitude = 76.3980 WHERE code = 'CTA';
UPDATE districts SET centre_town = 'Mangaluru', latitude = 12.9141, longitude = 74.8560 WHERE code = 'DKA';
UPDATE districts SET centre_town = 'Davanagere', latitude = 14.4644, longitude = 75.9218 WHERE code = 'DVG';
UPDATE districts SET centre_town = 'Dharwad', latitude = 15.4589, longitude = 75.0078 WHERE code = 'DWD';
UPDATE districts SET centre_town = 'Gadag', latitude = 15.4298, longitude = 75.6290 WHERE code = 'GDG';
UPDATE districts SET centre_town = 'Hassan', latitude = 13.0033, longitude = 76.1004 WHERE code = 'HSN';
UPDATE districts SET centre_town = 'Haveri', latitude = 14.7951, longitude = 75.3991 WHERE code = 'HVR';
UPDATE districts SET centre_town = 'Kalaburagi', latitude = 17.3297, longitude = 76.8343 WHERE code = 'KLB';
UPDATE districts SET centre_town = 'Madikeri', latitude = 12.4244, longitude = 75.7382 WHERE code = 'KDG';
UPDATE districts SET centre_town = 'Kolar', latitude = 13.1367, longitude = 78.1292 WHERE code = 'KLR';
UPDATE districts SET centre_town = 'Koppal', latitude = 15.3500, longitude = 76.1548 WHERE code = 'KPL';
UPDATE districts SET centre_town = 'Mandya', latitude = 12.5218, longitude = 76.8951 WHERE code = 'MDY';
UPDATE districts SET centre_town = 'Mysuru', latitude = 12.2958, longitude = 76.6394 WHERE code = 'MYS';
UPDATE districts SET centre_town = 'Raichur', latitude = 16.2120, longitude = 77.3439 WHERE code = 'RCR';
UPDATE districts SET centre_town = 'Shivamogga', latitude = 13.9299, longitude = 75.5681 WHERE code = 'SMG';
UPDATE districts SET centre_town = 'Tumakuru', latitude = 13.3379, longitude = 77.1173 WHERE code = 'TMK';
UPDATE districts SET centre_town = 'Udupi', latitude = 13.3409, longitude = 74.7421 WHERE code = 'UDP';
UPDATE districts SET centre_town = 'Karwar', latitude = 14.8136, longitude = 74.1294 WHERE code = 'UKA';
UPDATE districts SET centre_town = 'Vijayapura', latitude = 16.8302, longitude = 75.7100 WHERE code = 'VJP';
UPDATE districts SET centre_town = 'Hosapete', latitude = 15.2689, longitude = 76.3909 WHERE code = 'VJN';
UPDATE districts SET centre_town = 'Yadgir', latitude = 16.7700, longitude = 77.1376 WHERE code = 'YDG';

UPDATE markets SET latitude = 12.9716, longitude = 77.5946, location_note = 'APPROX_TOWN_CENTRE' WHERE code = 'BLR-APMC';
UPDATE markets SET latitude = 12.2958, longitude = 76.6394, location_note = 'APPROX_TOWN_CENTRE' WHERE code = 'MYS-APMC';
UPDATE markets SET latitude = 12.5218, longitude = 76.8951, location_note = 'APPROX_TOWN_CENTRE' WHERE code = 'MDY-APMC';
UPDATE markets SET latitude = 13.1367, longitude = 78.1292, location_note = 'APPROX_TOWN_CENTRE' WHERE code = 'KLR-APMC';
UPDATE markets SET latitude = 13.4355, longitude = 77.7315, location_note = 'APPROX_TOWN_CENTRE' WHERE code = 'CBP-APMC';
UPDATE markets SET latitude = 13.3379, longitude = 77.1173, location_note = 'APPROX_TOWN_CENTRE' WHERE code = 'TMK-APMC';
UPDATE markets SET latitude = 13.0033, longitude = 76.1004, location_note = 'APPROX_TOWN_CENTRE' WHERE code = 'HSN-APMC';
UPDATE markets SET latitude = 13.9299, longitude = 75.5681, location_note = 'APPROX_TOWN_CENTRE' WHERE code = 'SMG-APMC';
UPDATE markets SET latitude = 14.4644, longitude = 75.9218, location_note = 'APPROX_TOWN_CENTRE' WHERE code = 'DVG-APMC';
UPDATE markets SET latitude = 14.2251, longitude = 76.3980, location_note = 'APPROX_TOWN_CENTRE' WHERE code = 'CTA-APMC';
UPDATE markets SET latitude = 15.3647, longitude = 75.1240, location_note = 'APPROX_TOWN_CENTRE' WHERE code = 'HBL-APMC';
UPDATE markets SET latitude = 15.4298, longitude = 75.6290, location_note = 'APPROX_TOWN_CENTRE' WHERE code = 'GDG-APMC';
UPDATE markets SET latitude = 14.6230, longitude = 75.6210, location_note = 'APPROX_TOWN_CENTRE' WHERE code = 'RNR-APMC';
UPDATE markets SET latitude = 15.8497, longitude = 74.4977, location_note = 'APPROX_TOWN_CENTRE' WHERE code = 'BGM-APMC';
UPDATE markets SET latitude = 17.3297, longitude = 76.8343, location_note = 'APPROX_TOWN_CENTRE' WHERE code = 'KLB-APMC';
UPDATE markets SET latitude = 16.2120, longitude = 77.3439, location_note = 'APPROX_TOWN_CENTRE' WHERE code = 'RCR-APMC';
UPDATE markets SET latitude = 15.1394, longitude = 76.9214, location_note = 'APPROX_TOWN_CENTRE' WHERE code = 'BLY-APMC';
UPDATE markets SET latitude = 16.8302, longitude = 75.7100, location_note = 'APPROX_TOWN_CENTRE' WHERE code = 'VJP-APMC';
UPDATE markets SET latitude = 17.9104, longitude = 77.5199, location_note = 'APPROX_TOWN_CENTRE' WHERE code = 'BDR-APMC';
UPDATE markets SET latitude = 14.6195, longitude = 74.8354, location_note = 'APPROX_TOWN_CENTRE' WHERE code = 'SRS-APMC';
