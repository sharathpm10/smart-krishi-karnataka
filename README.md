# Smart Krishi – Karnataka

AI-assisted agricultural market intelligence, net-return-based market
recommendation and farmer–buyer–transport connectivity platform for Karnataka.

> **Status: Phase 6.** Registration and login (JWT, BCrypt), four roles, admin verification,
> audit log and a full Kannada/English interface (Phase 2); crops, APMC markets and daily
> prices with source, date and DEMO labels, admin CSV upload and price history (Phase 3);
> and an explainable net-return calculator that compares markets after transport, loading,
> fees and commission, with OSRM road distances or a clearly labelled estimate (Phase 4);
> crop listings, turn-based offers between farmers and verified buyers, orders that never
> oversell, and transport requests with a fixed, transparent fare for verified transporters (Phase 5);
> short-term price forecasts chosen by backtesting, robust price checks for unusual values,
> rule-based buyer suggestions, a rule-based Kannada/English assistant and an on-device photo
> quality check (Phase 6).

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
and **`docs/guides/07-phase6-forecast-insights.md`** (Phase 6).

## API so far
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

## Tests
- Backend: `cd backend` → `.\mvnw.cmd test` (uses an in-memory database, MySQL not needed)
- Frontend: `cd frontend` → `npm run build`
- ML service: `cd ml-service` → `python -m pytest`

## Data disclaimer
Any record labelled DEMO is illustrative only and is not real market data.
Recommendations will be estimates, never guarantees.
