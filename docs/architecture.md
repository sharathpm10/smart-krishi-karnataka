# Smart Krishi – Karnataka: architecture

## 1. Components

```
 Browser (React 19 + TypeScript + Tailwind, English / ಕನ್ನಡ)
     │  HTTPS / JSON, JWT in the Authorization header
     ▼
 nginx (Docker) or Vite dev server  ──  serves the web app, forwards /api
     │
     ▼
 Spring Boot 4 backend (Java 21)  ──────────►  Python FastAPI ML service
   • auth, roles, audit                         • forecast: NAIVE / 7-day moving average /
   • prices, CSV import, data.gov.in feed         30-day linear trend, chosen by backtest
   • net-return calculator                      • price checks: modified z-score (MAD)
   • listings → offers → orders → transport
   • notifications, alerts, analytics, CSV
     │  JDBC (Flyway migrations V1–V9)            ▲
     ▼                                            │ optional
 MySQL 8 (utf8mb4)                           OSRM road distances
                                                  ▲
 data.gov.in OGD API (Agmarknet data) ────────────┘ daily, 12:30 and 18:30 IST
```

| Layer | Main folders | Notes |
|---|---|---|
| Web app | `frontend/src/pages/*`, `lib/api.ts`, `i18n/locales/{en,kn}.json` | 930 translation keys in each language; every number comes from the API |
| Install and offline (PWA) | `frontend/public/manifest.webmanifest`, `public/sw.js`, `src/lib/pwa.ts` | Service worker in the built app only: saves the app and public data (prices, weather), network first; never saves logins, orders or other private data |
| Backend | `backend/src/main/java/com/smartkrishi/*` | One package per feature; JdbcTemplate with parameterised SQL |
| ML service | `ml-service/app/forecast.py`, `anomaly.py` | Stateless; the backend sends the data, the service returns results |
| Database | `backend/src/main/resources/db/migration` | Schema only changes through new Flyway files |

## 2. Main data flows

**Prices.** An admin uploads a CSV *or* the scheduler fetches data.gov.in. Both go through the same `PriceImportService`. It checks every line (date, known market and crop, min ≤ modal ≤ max, price limits, duplicates) and saves all or nothing. Every price keeps its source and upload batch, so it can be traced and undone. Price alerts are checked after each import.

**Net return.** For each market: gross = quantity × modal price. Costs are transport (trips × distance × rate), loading, market fee %, commission % and other. Net = gross − costs. Distance comes from OSRM when configured, otherwise straight-line × 1.3 and labelled "estimate".

**Deals.** Listing → offer ⇄ counter-offer (turn-based) → accept → order (quantity reserved in the same transaction, so nothing is oversold) → optional transport request with a fixed fare → picked up → delivered. Each step writes an audit row and a notification in the same transaction.

**Weather.** The backend asks Open-Meteo (free, no key) for a 7-day forecast at the district HQ or market coordinates, marks rain (≥ 5 mm or ≥ 70 %) and heavy rain (≥ 20 mm), and caches each place for 60 minutes.

**Insights.** Forecasts and price checks are computed by the ML service from the stored prices. Buyer suggestions (rule-based 0–100 score with reasons) and the assistant (keyword intents, answers only from stored data) run in the backend.

## 3. Database (main tables)

`users`, `farmer_profiles`, `buyer_profiles`, `transport_profiles`, `audit_logs` ·
`districts`, `crops`, `crop_varieties`, `markets`, `price_sources`, `price_import_batches`, `daily_prices` ·
`crop_listings`, `offers`, `offer_events`, `orders`, `vehicles`, `transport_requests` ·
`notifications`, `price_alerts` · `price_fetch_runs`, `price_feed_aliases`, `price_feed_unmatched`

## 4. Security design (details: `docs/security.md`)

BCrypt password hashes; JWT (HS256, issuer checked, 2-hour expiry); role rules per URL prefix plus ownership checks in services; login limits per phone and per address; parameterised SQL only; security headers (CSP, X-Frame-Options, no-referrer); no stack traces in errors; secrets only in `.env`; audit log of every important action.
