# Testing summary

All numbers below were produced by running the tests, not estimated.

## 1. Automated tests

| Suite | Tests | What it checks |
|---|---|---|
| AuthAndRolesIntegrationTest | 13 | Registration rules, login, BCrypt, JWT, phone lock-out, roles, admin verification |
| PriceIntegrationTest | 7 | CSV all-or-nothing checks, duplicates, undo, latest price with DEMO and freshness labels |
| SecurityIntegrationTest | 8 | Forged/expired/`alg:none`/wrong-issuer tokens, role matrix, IDOR, SQL injection, headers, no hashes, per-address limit, CORS |
| NetReturnIntegrationTest | 6 | Net-return arithmetic, ranking, validation, distance fallback |
| DistanceServiceTest | 3 | Haversine distance, OSRM answer and OSRM failure fallback |
| TradeIntegrationTest | 5 | Offer turns, accept creates an order, no overselling, cancel, transport fare and trip steps |
| InsightsIntegrationTest | 2 | Forecast and price-check endpoints with the ML service |
| MatchAndMlDownIntegrationTest | 3 | Buyer suggestion scores and reasons; clear message when ML service is down |
| AlertsAnalyticsReportsIntegrationTest | 4 | Notifications per deal step, alert rules, analytics sums, CSV reports |
| PriceFeedIntegrationTest | 4 | data.gov.in import against a fake server: filtering, matching, skipped rows, aliases, failures, key never exposed |
| PriceFeedNoKeyIntegrationTest | 1 | Without a key the import is off and explains why |
| ApiIntegrationTest | 4 | Health endpoint and basic API behaviour |
| **Backend total** | **60** | **60 passed, 0 failed** in the sandbox, in alphabetical, reverse and default order (02-12-2026). On the student's Windows laptop every class shown in the pasted output passed; record the final `Tests run:` line there yourself |
| ML service (pytest) | 8 | Forecast model choice and backtest error, modified z-score, health |

Backend tests use an in-memory H2 database in MySQL mode; MySQL is not needed. Run them with `mvnw.cmd test` in `backend`, and `pytest` in `ml-service`.

One defect found by testing on Windows: two test classes shared crops, and the order in which Windows runs tests exposed it (2 failures). Each test class now uses its own crops; the suite was re-run in alphabetical, reverse and default order with 60/60 passing.

## 2. End-to-end checks (browser)

Every phase was also run in a real browser (Chrome, Playwright) against MySQL, with screenshots in `docs/guides/phase*-screens`. Each run checked that the browser console had no errors.

## 3. Results observed with real data

On 02-12-2026 the automatic import called the data.gov.in API with the student's key. It received **453 Karnataka rows** and saved **49 prices** for markets and crops in this app. The other rows were from Karnataka APMCs and crops that are not among the app's 20 markets and 19 crops; they are listed for the admin to match or ignore.

Version 0.9.0 (migration V8) adds the 11 Karnataka APMC markets and 13 vegetables that appeared most often among those unmatched names, so later imports save more rows. Rice is still deliberately not matched to Paddy.

## 4. Not tested

No load or performance testing, no professional penetration test, no usability study with farmers. The Docker deployment was tested on Linux; the public-server HTTPS setup was not tested.
