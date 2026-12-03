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
| PriceFeedIntegrationTest | 6 | data.gov.in import against a fake server: filtering, matching, skipped rows, aliases, failures, key never exposed, real feed spellings added in V8 and V9 |
| PriceFeedNoKeyIntegrationTest | 1 | Without keys the import and the online Kannada voice are off and say why |
| SpeechIntegrationTest | 3 | Online Kannada voice against a fake Azure server: SSML escaping, key never returned, cache, login, length and hourly limits, refused key |
| ApiIntegrationTest | 4 | Health endpoint and basic API behaviour |
| WeatherIntegrationTest | 3 | District and point forecast against a fake Open-Meteo server: rain and heavy-rain days, cache, Karnataka limits, login, and a clear error (no made-up weather) when the service fails or is busy |
| **Backend total** | **68** | **68 passed, 0 failed** in the sandbox (03-12-2026, version 0.14.0; the price map checks are inside PriceIntegrationTest and NetReturnIntegrationTest). Version 0.8 had 60 and was also run in alphabetical, reverse and default order. On the student's Windows laptop every class shown in the pasted output passed; record the final `Tests run:` line there yourself |
| ML service (pytest) | 8 | Forecast model choice and backtest error, modified z-score, health |

Backend tests use an in-memory H2 database in MySQL mode; MySQL is not needed. Run them with `mvnw.cmd test` in `backend`, and `pytest` in `ml-service`.

One defect found by testing on Windows: two test classes shared crops, and the order in which Windows runs tests exposed it (2 failures). Each test class now uses its own crops; the suite was re-run in alphabetical, reverse and default order with 60/60 passing.

## 2. End-to-end checks (browser)

Every phase was also run in a real browser (Chrome, Playwright) against MySQL, with screenshots in `docs/guides/phase*-screens`. Each run checked that the browser console had no errors.

Version 0.11.0 (price map) was also checked in Chrome with Playwright, in English on a laptop screen and in Kannada on a phone screen: 68 markets drawn, popups, "Show on map", the net-return map with the starred best market, and no console errors. The sandbox network blocks OpenStreetMap, so the background map tiles were not visible in that check; they load on a normal internet connection.

Version 0.12.0 (read aloud) was checked in Chrome with a stand-in speech engine that records what would be spoken, because the sandbox has no real voices: English prices and net return, Kannada net return with a Kannada voice, and Kannada without a Kannada voice (the app says so and offers English). No console errors. The real voices were not heard in this check; that has to be tried on a laptop or phone.

Version 0.13.0 (online Kannada voice): on the student's Windows laptop neither Chrome nor Edge had a Kannada voice, so the app showed its "no Kannada voice" message (observed 02-12-2026). The Azure fallback was checked in Chrome against a local fake Azure server: the Kannada summary was sent as SSML with the kn-IN voice, the MP3 came back and was played, and the page said "Kannada voice: Microsoft Azure (online)". A real Azure key was not used in the sandbox.

## 3. Results observed with real data

On 02-12-2026 the automatic import called the data.gov.in API with the student's key. It received **453 Karnataka rows** and saved **49 prices** for markets and crops in this app. The other rows were from Karnataka APMCs and crops that are not among the app's 20 markets and 19 crops; they are listed for the admin to match or ignore.

Version 0.9.0 (migration V8) adds the 11 Karnataka APMC markets and 13 vegetables that appeared most often among those unmatched names. The evening import on 02-12-2026 then received **509 rows: 263 matched (191 new, 72 already stored), 245 not matched, 1 skipped**.

Version 0.10.0 (migration V9) works through the remaining list of 99 unmatched names: 37 markets and 43 crops are added, 3 feed names are mapped to existing crops, and 8 processed products (rice, dals, dry grapes) are marked "not one of our crops", because the app compares farm-gate produce and milled rice is not paddy. Four names are left for the admin to decide: Chilly Capsicum, Gur(Jaggery), Ground Nut Seed and Banana - Green. A sandbox check sent all 99 names through the importer: only those four were left unmatched (Banana - Green matched there only because the test had mapped it earlier). On the student's laptop the same day's feed (509 Karnataka rows) was imported again after V9: **475 matched (212 new, 263 already stored), 15 not matched, 19 skipped**, up from 263 matched before V9.

## 4. Not tested

No load or performance testing, no professional penetration test, no usability study with farmers. The Docker deployment was tested on Linux; the public-server HTTPS setup was not tested.

Later on 02-12-2026, Kannada read aloud **did play on the student's laptop in Microsoft Edge**, using Edge's built-in online Kannada voice, with no Azure key. Edge loads these voices a moment after the page opens, which is probably why the first try showed "no Kannada voice". The app now looks for voices again at the moment the button is pressed. Chrome on the same laptop still has no Kannada voice. Azure for Students sign-up was tried and was not approved automatically, because the college email domain is not on Microsoft's list, so the Azure path is still untested with a real key.

Version 0.14.0 (district weather) was checked in Chrome with Playwright against a local fake Open-Meteo server, because the sandbox network blocks api.open-meteo.com: the weather card on the farmer dashboard, the 7-day page (dry district and rainy district, heavy-rain day in red), the rain line under the best market in net return, read aloud in English and Kannada, and a phone-size Kannada view. No console errors. **The real Open-Meteo service was not called in the sandbox**; the first real call is on the student's laptop.

On 03-12-2026 at 7:55 AM IST the **real Open-Meteo forecast worked on the student's laptop** (Edge, Kannada): the Mandya district 7-day page showed cloudy days, 29–31° highs, 15–19° lows and 0 mm rain, with "no rain expected in the next 3 days".

Version 0.15.0 (install on phone, offline) has no backend change; the 68 backend tests still pass. The built app (`npm run build` + `npm run preview`) was checked in Chrome with Playwright on a phone-size screen: Chrome's installability check reported no problem (apart from running in a private test window), the service worker saved the app and the public data, and with the network switched off the app opened, the user stayed logged in, prices and weather showed their saved copies with the yellow "offline" strip, and net return said it could not reach the server. Back online the strip disappeared; logging out removed the saved data and the saved user. The iPhone install steps were shown on an iPhone-size Safari screen. **Not tested: a real Android phone, a real iPhone, and the Cloudflare https link.**

On 03-12-2026 (8:20–8:41 AM IST) v0.15 was **checked on the student's Windows laptop in Chrome**. The app installed and opened in its own window ("Open in app"). With DevTools set to Offline, the weather page showed the saved Davanagere forecast under the yellow "offline" strip, and you stayed logged in. Market prices first showed an error, because Tomato had never been opened online on that laptop. After opening it once online, the offline reload showed the saved Tomato prices (Belagavi APMC ₹4,000). Phones were not tried yet.
