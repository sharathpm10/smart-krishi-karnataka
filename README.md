# Smart Krishi – Karnataka

AI-assisted agricultural market intelligence, net-return-based market
recommendation and farmer–buyer–transport connectivity platform for Karnataka.

> **Status: Phase 8 complete, plus real-data markets and crops from the price feed (version 0.16.0: 68 APMC markets, 75 crops, a price map, read-aloud in Kannada and English with an optional online Kannada voice, a 7-day district weather forecast, and install-on-phone with offline prices and weather).** Registration and login (JWT, BCrypt), four roles, admin verification,
> audit log and a full Kannada/English interface (Phase 2); crops, APMC markets and daily
> prices with source, date and DEMO labels, admin CSV upload and price history (Phase 3);
> and an explainable net-return calculator that compares markets after transport, loading,
> fees and commission, with OSRM road distances or a clearly labelled estimate (Phase 4);
> crop listings, turn-based offers between farmers and verified buyers, orders that never
> oversell, and transport requests with a fixed, transparent fare for verified transporters (Phase 5);
> short-term price forecasts chosen by backtesting, robust price checks for unusual values,
> rule-based buyer suggestions, a rule-based Kannada/English assistant and an on-device photo
> quality check (Phase 6); in-app notifications, price alerts, analytics, CSV reports and
> OWASP-mapped security tests (Phase 7, see `docs/security.md`); and an automatic daily import
> of Karnataka mandi prices from the data.gov.in open data API (Agmarknet data), with name matching
> the admin controls; and Docker deployment, full documentation, the project report and the IEEE
> paper (Phase 8).

## Run everything with Docker (Phase 8)
1. Install Docker Desktop. 2. In `.env` set `MYSQL_ROOT_PASSWORD`, `DB_PASSWORD`, `JWT_SECRET` (and optionally
`DATA_GOV_IN_API_KEY`). 3. Run `docker compose up -d --build` in this folder. 4. Open http://localhost:8088.
Details: `docs/deployment.md` and `docs/guides/10-phase8-deployment-docs-report.md`.

## Documentation
| File | Contents |
|---|---|
| `docs/architecture.md` | Components, data flow, database tables |
| `docs/api.md` | All REST endpoints with who may call them |
| `docs/deployment.md` | Docker deployment, backups, what was and was not tested |
| `docs/testing.md` | Test suites, real-data results, what is not tested |
| `docs/user-manual.md` | How each role uses the app |
| `docs/security.md` | Security controls mapped to OWASP Top 10 |
| `docs/report/` | Project report (college format) and IEEE paper (.docx) |

## Components
| Folder | Technology | Port | Start command (Windows) |
|---|---|---|---|
| `backend/` | Java 21, Spring Boot 4, Flyway | 8080 | `.\mvnw.cmd spring-boot:run` |
| `frontend/` | React 19, TypeScript, Tailwind CSS 4, Vite | 5173 | `npm install` then `npm run dev` |
| `ml-service/` | Python, FastAPI | 8000 | `.\.venv\Scripts\activate` then `uvicorn app.main:app --reload --port 8000` |
| MySQL 8 | database `smart_krishi` | 3306 | runs as a Windows service |

Step-by-step instructions: `docs/guides/02-phase1-connect-frontend-backend.md` (Phase 1)
, `docs/guides/03-phase2-auth-roles.md` (Phase 2)
`docs/guides/04-phase3-market-prices.md` (Phase 3)
`docs/guides/05-phase4-net-return.md` (Phase 4)
`docs/guides/06-phase5-listings-orders-transport.md` (Phase 5)
`docs/guides/07-phase6-forecast-insights.md` (Phase 6)
`docs/guides/08-phase7-alerts-analytics-security.md` (Phase 7)
`docs/guides/09-automatic-daily-prices.md` (automatic daily prices)
`docs/guides/10-phase8-deployment-docs-report.md` (Phase 8)
**`docs/guides/11-demo-ready-real-data.md`** (more markets and vegetables, demo checklist)
**`docs/guides/12-feed-markets-and-crops.md`** (the rest of the feed names, V9)
**`docs/guides/13-price-map.md`** (price map)
**`docs/guides/14-read-aloud.md`** (read aloud)
**`docs/guides/15-azure-kannada-voice.md`** (online Kannada voice)
**`docs/guides/16-district-weather.md`** (district weather)
**`docs/guides/17-install-on-phone-offline.md`** (install on phone, offline)
and **`docs/guides/18-demo-for-pbl-guide.md`** (how to run and present the project).

## API (full list with roles: `docs/api.md`)
| Method | URL | What it returns |
|---|---|---|
| GET | `/api/health` | Backend, database and ML service status |
| GET | `/api/districts` | Karnataka districts (English + Kannada) from MySQL |
| POST | `/api/auth/register` | Create a Farmer, Buyer or Transport account (public) |
| POST | `/api/auth/login` | Phone + password → login token (public) |
| GET | `/api/auth/me` | The logged-in user (any role) |
| GET | `/api/farmer/profile` | Farmer's own profile (FARMER) |
| GET | `/api/buyer/profile` | Buyer's own profile (BUYER) |
| GET | `/api/transport/profile` | Transporter's own profile (TRANSPORTER) |
| GET | `/api/admin/summary`, `/api/admin/users`, `/api/admin/audit-logs` | Admin data (ADMIN) |
| PATCH | `/api/admin/users/{id}/status` | Verify, reject, suspend or re-activate a user (ADMIN) |
| GET | `/api/crops`, `/api/markets?districtId=` | Crops and APMC markets (any logged-in user) |
| GET | `/api/prices/latest?cropId=&districtId=` | Each market's latest price for a crop, with source, DEMO flag and age |
| GET | `/api/prices/history?cropId=&marketId=&days=30` | Price history of one crop in one market |
| GET | `/api/prices/sources` | Where prices come from, and which source is DEMO |
| POST | `/api/admin/prices/import` | Upload a price CSV (ADMIN, all-or-nothing) |
| GET / DELETE | `/api/admin/prices/imports`, `/api/admin/prices/imports/{id}` | List uploads / undo an upload (ADMIN) |
| GET | `/api/admin/price-feed` | Automatic import: key set or not (never the key), next run, last runs, names not matched (ADMIN) |
| POST | `/api/admin/price-feed/run` | Import from data.gov.in now (ADMIN; 409 `NO_API_KEY` without a key) |
| POST / DELETE | `/api/admin/price-feed/aliases`, `/api/admin/price-feed/aliases/{id}` | Match a feed name to a market/crop, or ignore it (ADMIN) |
| GET | `/api/net-return/defaults` | Default cost assumptions, vehicle presets, saved location (any logged-in user) |
| POST | `/api/net-return/estimate` | Markets ranked by estimated net return, with a full cost breakdown |
| PUT | `/api/farmer/location` | Farmer saves their farm location (FARMER) |
| PUT | `/api/admin/markets/{id}/location` | Correct a market's location (ADMIN) |
| GET / POST | `/api/farmer/listings` | My crop listings / create one (FARMER) |
| POST | `/api/farmer/listings/{id}/withdraw` | Withdraw a listing; closes its open offers (FARMER) |
| GET | `/api/buyer/listings?cropId=&districtId=` | Open listings with quantity left (BUYER) |
| POST | `/api/buyer/listings/{id}/offers` | Make an offer (verified BUYER) |
| GET | `/api/offers` | My negotiations, with history and whose turn it is (FARMER, BUYER) |
| POST | `/api/offers/{id}/counter`, `/accept`, `/reject`, `/withdraw` | Negotiation moves (turn-based; withdraw is buyer only) |
| GET | `/api/orders`, `/api/orders/{id}` | My orders, with the other side's phone and the transport (FARMER, BUYER) |
| POST | `/api/orders/{id}/cancel`, `/api/orders/{id}/delivered` | Cancel before pickup / buyer confirms delivery |
| POST | `/api/orders/{id}/transport` | Request transport; fare = trips × km × rate, fixed now |
| POST | `/api/transport-requests/{id}/cancel` | Cancel a transport request before pickup |
| GET / POST | `/api/transport/vehicles` | My vehicles / add one (TRANSPORTER) |
| GET | `/api/transport/requests/open` | Open trips, without phones or exact points (verified TRANSPORTER) |
| POST | `/api/transport/requests/{id}/accept` | Take a trip with one of my vehicles (only one transporter wins) |
| GET | `/api/transport/jobs` | My trips with contacts and a map link (TRANSPORTER) |
| POST | `/api/transport/jobs/{id}/picked-up`, `/delivered` | Trip status (TRANSPORTER) |
| GET | `/api/forecast?cropId=&marketId=&horizon=7` | 1–14 day price forecast with likely range and backtest errors (needs the ML service) |
| GET | `/api/admin/anomalies?days=7` | Recent prices that look unusual, with reasons and scores (ADMIN, needs the ML service) |
| GET | `/api/buyer/matches` | Open listings ranked for this buyer, every point explained (BUYER) |
| POST | `/api/assistant/chat` | Rule-based answers about prices, forecasts, offers and orders (any logged-in user) |
| POST | `ml-service: /forecast`, `/anomalies` | Called only by the backend |
| GET | `/api/notifications`, `/api/notifications/unread-count` | My in-app notifications (any logged-in user) |
| POST | `/api/notifications/{id}/read`, `/api/notifications/read-all` | Mark my notifications as read |
| GET / POST / DELETE | `/api/alerts`, `/api/alerts/{id}` | My price alerts (up to 10) |
| GET | `/api/admin/analytics?days=30` | Platform counts and sums (ADMIN) |
| GET | `/api/farmer/analytics`, `/api/buyer/analytics`, `/api/transport/analytics` | My own deals or trips |
| GET | `/api/admin/reports/orders.csv`, `prices.csv`, `users.csv` | CSV reports without phones or passwords (ADMIN) |
| GET | `/api/farmer/reports/orders.csv`, `/api/buyer/reports/orders.csv` | My orders as CSV |

## Tests
- Backend: `cd backend` → `.\mvnw.cmd test` (60 tests, including 8 security tests and 5 for the data.gov.in import; uses an in-memory database, MySQL not needed)
- Frontend: `cd frontend` → `npm run build`
- ML service: `cd ml-service` → `python -m pytest`

## Data disclaimer
Any record labelled DEMO is illustrative only and is not real market data.
Recommendations will be estimates, never guarantees.
