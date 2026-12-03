# Smart Krishi – Karnataka: REST API reference

All endpoints are under `/api`. Answers are JSON (CSV reports are `text/csv`).
Send the login token as `Authorization: Bearer <token>`. Errors look like
`{"code":"PRICE_INVALID","message":"...","fieldErrors":[...]}`; the code is stable and the app translates it.

This list was generated from the controller source code (74 endpoints).
"Who" comes from the URL rules in `SecurityConfig`: `/api/admin/**` ADMIN, `/api/farmer/**` FARMER, `/api/buyer/**` BUYER, `/api/transport/**` TRANSPORTER. Services also check ownership (for example only an order's own farmer, buyer or transporter can open it) and account status (only verified accounts can trade).

## Health

| Method | URL | Who | What it does |
|---|---|---|---|
| GET | `/api/health` | public | Backend, database and ML service status (public) |

## Login and accounts

| Method | URL | Who | What it does |
|---|---|---|---|
| POST | `/api/auth/register` | public | Create a farmer, buyer or transporter account (public) |
| POST | `/api/auth/login` | public | Phone + password → JWT (public; 5 failures per phone and 30 per address block for 15 min) |
| GET | `/api/auth/me` | any logged-in user | The logged-in user |

## Districts

| Method | URL | Who | What it does |
|---|---|---|---|
| GET | `/api/districts` | public | The 31 districts of Karnataka (public) |

## Crops and markets

| Method | URL | Who | What it does |
|---|---|---|---|
| GET | `/api/crops` | any logged-in user | Crop list (logged in) |
| GET | `/api/markets` | any logged-in user | APMC market list, optional districtId (logged in) |

## Prices

| Method | URL | Who | What it does |
|---|---|---|---|
| POST | `/api/admin/prices/import` | ADMIN | Upload a price CSV (all-or-nothing checks) |
| GET | `/api/admin/prices/imports` | ADMIN | Last 50 uploads |
| DELETE | `/api/admin/prices/imports/{id}` | ADMIN | Undo an upload and its prices |
| GET | `/api/prices/latest` | any logged-in user | Latest price per market for a crop, with source, date, DEMO and freshness labels |
| GET | `/api/speech/status` | any logged-in user | Is the optional online Kannada voice (Azure Speech) set up? |
| POST | `/api/speech/kannada` | any logged-in user | Kannada text (max 1000 characters) to MP3 audio, used only when the device has no Kannada voice; 60 per user per hour |
| GET | `/api/weather/district/{id}` | any logged-in user | 7-day forecast for a district's headquarters town from Open-Meteo (free, no key), with rain and heavy-rain days marked; cached 60 minutes |
| GET | `/api/weather/point?lat=&lng=` | any logged-in user | The same forecast for a point inside Karnataka (used for the best market in net return) |
| GET | `/api/prices/map` | any logged-in user | Every market with a location and its latest price for one crop (price map) |
| GET | `/api/prices/history` | any logged-in user | Daily price history of a crop in a market |
| GET | `/api/prices/sources` | any logged-in user | Price sources with DEMO flag |

## Automatic daily prices (data.gov.in)

| Method | URL | Who | What it does |
|---|---|---|---|
| GET | `/api/admin/price-feed` | ADMIN | Automatic import status (never the key), runs, unmatched names |
| POST | `/api/admin/price-feed/run` | ADMIN | Import from data.gov.in now |
| POST | `/api/admin/price-feed/aliases` | ADMIN | Match a feed name to a market/crop, or ignore it |
| DELETE | `/api/admin/price-feed/aliases/{id}` | ADMIN | Remove a name match |

## Net-return calculator

| Method | URL | Who | What it does |
|---|---|---|---|
| GET | `/api/net-return/defaults` | any logged-in user | Default costs for the calculator |
| POST | `/api/net-return/estimate` | any logged-in user | Net return per market after all costs |
| PUT | `/api/farmer/location` | FARMER | Save the farmer’s location |
| PUT | `/api/admin/markets/{id}/location` | ADMIN | Set a market’s coordinates |

## Listings, offers and orders

| Method | URL | Who | What it does |
|---|---|---|---|
| POST | `/api/farmer/listings` | FARMER | Create / list my crop listings |
| GET | `/api/farmer/listings` | FARMER | Create / list my crop listings |
| POST | `/api/farmer/listings/{id}/withdraw` | FARMER | Withdraw a listing |
| GET | `/api/buyer/listings` | BUYER | Open listings for verified buyers |
| POST | `/api/buyer/listings/{id}/offers` | BUYER | Make an offer |
| GET | `/api/offers` | any logged-in user | My offers (both sides) |
| POST | `/api/offers/{id}/counter` | any logged-in user | Counter-offer (turn-based) |
| POST | `/api/offers/{id}/accept` | any logged-in user | Accept → creates an order |
| POST | `/api/offers/{id}/reject` | any logged-in user | Reject |
| POST | `/api/offers/{id}/withdraw` | any logged-in user | Buyer withdraws |
| GET | `/api/orders` | any logged-in user | My orders |
| GET | `/api/orders/{id}` | any logged-in user | One order (only its farmer, buyer or transporter) |
| POST | `/api/orders/{id}/cancel` | any logged-in user | Cancel an order |
| POST | `/api/orders/{id}/delivered` | any logged-in user | Buyer confirms delivery |

## Transport

| Method | URL | Who | What it does |
|---|---|---|---|
| POST | `/api/orders/{id}/transport` | any logged-in user | Request a vehicle; fare fixed now |
| POST | `/api/transport-requests/{id}/cancel` | any logged-in user | Cancel a transport request |
| GET | `/api/transport/vehicles` | TRANSPORTER | My vehicles / add a vehicle |
| POST | `/api/transport/vehicles` | TRANSPORTER | My vehicles / add a vehicle |
| GET | `/api/transport/requests/open` | TRANSPORTER | Open trips for verified transporters |
| POST | `/api/transport/requests/{id}/accept` | TRANSPORTER | Accept a trip |
| GET | `/api/transport/jobs` | TRANSPORTER | My trips |
| POST | `/api/transport/jobs/{id}/picked-up` | TRANSPORTER | Mark picked up |
| POST | `/api/transport/jobs/{id}/delivered` | TRANSPORTER | Mark delivered |

## Forecasts, price checks, suggestions, assistant

| Method | URL | Who | What it does |
|---|---|---|---|
| POST | `/api/assistant/chat` | any logged-in user | Rule-based Kannada/English assistant |
| GET | `/api/forecast` | any logged-in user | Price forecast chosen by backtest (via ML service) |
| GET | `/api/admin/anomalies` | ADMIN | Price checks (modified z-score, via ML service) |
| GET | `/api/buyer/matches` | BUYER | Suggested listings with a rule-based 0–100 score and reasons |

## Notifications and price alerts

| Method | URL | Who | What it does |
|---|---|---|---|
| GET | `/api/notifications` | any logged-in user | My notifications |
| GET | `/api/notifications/unread-count` | any logged-in user | Unread count |
| POST | `/api/notifications/{id}/read` | any logged-in user | Mark one read |
| POST | `/api/notifications/read-all` | any logged-in user | Mark all read |
| GET | `/api/alerts` | any logged-in user | My price alerts / create one |
| POST | `/api/alerts` | any logged-in user | My price alerts / create one |
| DELETE | `/api/alerts/{id}` | any logged-in user | Delete an alert |

## Analytics and CSV reports

| Method | URL | Who | What it does |
|---|---|---|---|
| GET | `/api/admin/analytics` | ADMIN | Platform analytics |
| GET | `/api/farmer/analytics` | FARMER | My summary (also /api/buyer/analytics) |
| GET | `/api/transport/analytics` | TRANSPORTER | My trips and fares |
| GET | `/api/admin/reports/orders.csv` | ADMIN | Orders CSV |
| GET | `/api/admin/reports/prices.csv` | ADMIN | Prices CSV |
| GET | `/api/admin/reports/users.csv` | ADMIN | Users CSV (no phone numbers) |
| GET | `/api/farmer/reports/orders.csv`, `/api/buyer/reports/orders.csv` | FARMER | My orders CSV (also /api/buyer/reports/orders.csv) |

## Administration

| Method | URL | Who | What it does |
|---|---|---|---|
| GET | `/api/admin/summary` | ADMIN | User counts for the admin dashboard |
| GET | `/api/admin/users` | ADMIN | Users, filter by role/status |
| PATCH | `/api/admin/users/{id}/status` | ADMIN | Verify, suspend or reject a user |
| GET | `/api/admin/audit-logs` | ADMIN | Audit log |

## Profiles

| Method | URL | Who | What it does |
|---|---|---|---|
| GET | `/api/farmer/profile` | FARMER | My farmer profile |
| GET | `/api/buyer/profile` | BUYER | My buyer profile |
| GET | `/api/transport/profile` | TRANSPORTER | My transporter profile |
