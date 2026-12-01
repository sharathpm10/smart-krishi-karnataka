# Smart Krishi – Karnataka
## Phase 4: The net-return calculator (compare markets after costs)

**Before you start:** Phase 3 works on your laptop and is committed (`80875d9`), and you uploaded the DEMO sample prices.
**Time:** about 30 minutes.

---

## 0. What Phase 4 adds

| Feature | How it works | Where in the code |
|---|---|---|
| **Net-return calculator** | The farmer chooses a crop, quantity, start point and costs. The app compares every market that has a recent price for that crop, and ranks them by **estimated net return** instead of by price. | `NetReturnPage.tsx` → `POST /api/net-return/estimate` → `NetReturnService` |
| **Explainable formula** | Every result has a **Show the calculation** button that shows each line: value, transport, loading, market fee, commission, other costs. | `NetReturnResults.tsx` |
| **Price range** | Next to the modal-price estimate, it shows the net return at the day's **lowest** and **highest** price, because the modal price is not guaranteed. | `netIfMinPrice`, `netIfMaxPrice` |
| **"Worth the extra distance?"** | Each market shows how much more or less it gives than the **nearest** market, after costs. | `differenceVsNearest` |
| **Start point** | Saved farm location, phone/laptop GPS ("Use my current location"), district centre, or typed coordinates. Farmers can save their location. | `PUT /api/farmer/location` |
| **Distances** | With `OSRM_BASE_URL` set: real **road** distances from OSRM. Without it (the default): an **estimate**, straight-line distance × 1.3. The page always says which one was used. If OSRM fails, it falls back to the estimate and says so. | `DistanceService.java` |
| **Locations** | 20 APMC markets and 31 district centres get **approximate town-centre** coordinates. An admin can correct a market (`PUT /api/admin/markets/{id}/location`, audited). | `V4__locations_for_net_return.sql` |
| **Editable assumptions** | Vehicle presets (pickup 15 q, mini truck 40 q, truck 90 q), rate per km, loading per quintal, market fee %, commission %, other costs per trip, maximum distance and maximum price age. All are shown and editable. | `NetReturnController.VEHICLES` and defaults |

### The formula (put this in your report)
```
gross value     = quantity (quintal) × modal price (₹/quintal)
trips           = quantity ÷ vehicle capacity, rounded UP
transport       = trips × distance (km) × rate (₹/km)
loading         = quantity × loading charge (₹/quintal)
market fee      = gross value × market fee %
commission      = gross value × commission %
other costs     = trips × other costs per trip
NET RETURN      = gross value − (transport + loading + market fee + commission + other costs)
```
**Worked example (from the automated test):** 20 quintal at ₹5,000 = ₹1,00,000. The farm is at the market (0 km), loading ₹15 × 20 = ₹300, fee 1% = ₹1,000, commission 2% = ₹2,000, 2 trips × ₹100 = ₹200. Total costs ₹3,500, so the **net return is ₹96,500** (₹4,825 per quintal).

### Honesty rules built in (good for your viva)
- **Estimate, never a promise.** Every result says "estimated", shows the lowest and highest price case, and ends with "call the market to confirm today's rate".
- **Assumptions are not hidden.** The default rates are labelled as illustrative and must be replaced with local rates. Market fee and commission start at **0%**, because in many APMCs the buyer pays them. The farmer enters them only if they pay them.
- **Data quality is visible.** Each result shows the price date, source and DEMO badge, and whether the location is approximate. Prices older than 7 days are left out, and the page says how many were left out.
- **Real data is preferred.** If a market has both a real price and a DEMO price on the same day, the real one is used.

### How a calculation flows
```
 Browser                      Spring Boot                                 MySQL / OSRM
   │ POST /api/net-return/      │ 1. latest price per market (Phase 3 query) ──► MySQL
   │ estimate {crop, qty,       │    (skip prices older than N days; real > DEMO)
   │  start point, costs} ────► │ 2. market coordinates ──────────────────────► MySQL
   │                            │ 3. distances: one OSRM "table" request ─────► OSRM
   │                            │    (or straight line × 1.3 if no OSRM)
   │                            │ 4. formula for each market within N km
   │ ◄── ranked results with ── │ 5. sort by net return, compare with nearest
   │     full breakdown         │
```

---

## 1. Update your project files

Phase 4 only adds and changes files.

1. Download **`smart-krishi-karnataka-phase4.zip`** and extract it to `C:\dev\tmp`.
2. **Stop the backend** (`Ctrl + C` in its terminal). If you're not sure it stopped, run:
   ```
   powershell -Command "Stop-Process -Id (Get-NetTCPConnection -LocalPort 8080 -State Listen).OwningProcess -Force"
   ```
3. Copy the files:
   ```
   cd /d C:\dev\smart-krishi-karnataka
   xcopy /e /y /i C:\dev\tmp\smart-krishi-karnataka C:\dev\smart-krishi-karnataka
   rmdir /s /q C:\dev\tmp
   git status
   ```
   `.env` must **not** be in the `git status` list.

No `.env` change is needed. Distances are estimated by default (see section 5 for real road distances).

---

## 2. Backend: tests, then start

```
cd /d C:\dev\smart-krishi-karnataka\backend
mvnw.cmd test
```
You should see **`Tests run: 33, Failures: 0`** and **BUILD SUCCESS**. The new tests:
- `NetReturnIntegrationTest` (6 tests): the worked example above, ranking, distance and price-age filters, real-beats-DEMO, input limits, who may save locations.
- `DistanceServiceTest` (3 tests): talks to a small **fake OSRM server** inside the test, so it needs no internet. It checks road distances, the longitude-first order OSRM needs, and the fallback when OSRM fails.

Then start the backend:
```
mvnw.cmd spring-boot:run
```
Look for `Migrating schema ... to version "4 - locations for net return"`, then `now at version v4`, then `Started SmartKrishiApplication`.

---

## 3. Frontend

If it is still running, it picks up the changes by itself. Otherwise run `npm run dev` in `frontend`. No `npm install` is needed. Open http://localhost:5173 and press **Ctrl + F5**.

---

## 4. Test it (10 minutes)

The DEMO prices from Phase 3 must be recent: the calculator only uses prices from the last 7 days by default. If they are older, upload a fresh DEMO sample as admin first (Phase 3 guide, step 4.2).

1. Log in as the farmer (`9876500001`). On the dashboard, the **Net-return calculator** card is now green. Click **Open the calculator**.
2. Leave **Tomato** and **20** quintal. In step 2, click **Use my current location** and allow it when the browser asks. (On a laptop without GPS the position comes from Wi-Fi and can be rough. **District centre** also works.)
3. Leave the costs as they are and click **Compare markets**.
4. Check the results:
   - The yellow **DEMO** warning and the blue "Distances are estimates" note appear.
   - The green card names the market with the highest estimated net return, and how much more it gives than the nearest market.
   - Click **Show the calculation** on the first market and check the lines add up.
5. Change **Transport rate** to `60` and click **Compare markets** again. Far markets drop in the ranking, because transport now costs more. This is the main point of the project: **the highest price is not always the best market.**
6. Click **Save this as my farm location**. Reload the page: **My saved farm location** is now selected.
7. Click **Type coordinates**, change Latitude to `25` and compare: you get "This location is outside Karnataka".
8. Switch to **ಕನ್ನಡ**. Everything, including the calculation lines, is in Kannada.

Screenshots from my test run are in `docs/guides/phase4-screens/`.

---

## 5. Optional: real road distances with OSRM

By default the app **estimates** distances (straight line × 1.3) and says so on the page. For real road distances, add one line to your `.env`:
```
OSRM_BASE_URL=https://router.project-osrm.org
```
and restart the backend. The blue note then says **"Distances are road distances from OSRM route planning."**

**Be honest about this in your report:** `router.project-osrm.org` is a free **demo** server with a usage policy (light use, no heavy traffic). It is fine for testing and your demo, but not for a real deployment. A real deployment would run its own OSRM server with the Karnataka map from OpenStreetMap (Phase 8: deployment). If the server doesn't answer within 5 seconds, the app falls back to the estimate and says so.

---

## 6. Save your work

```
cd /d C:\dev\smart-krishi-karnataka
git status
git add .
git commit -m "Phase 4: explainable net-return calculator, locations, OSRM road distance with estimate fallback"
git log --oneline -3
```

---

## 7. Troubleshooting

| Problem | Fix |
|---|---|
| "No market has a recent price for this crop…" | Upload a fresh DEMO sample (admin → Price uploads), or increase **Only prices from the last** to 30 days. |
| "Use my current location" does nothing | The browser blocked it. Click the location icon in the address bar → Allow. Or use **District centre**. |
| The location is far off | Laptops find their position from Wi-Fi and can be several km off. Type your farm's coordinates instead: in Google Maps, right-click your farm and click the numbers to copy them. |
| All distances look a bit short or long | They are estimates (× 1.3). Use OSRM (section 5) for road distances. |
| `Port 8080 was already in use` | The old backend is still running. Use the PowerShell line in section 1. |

---

## 8. Honest limitations (for your report)

- Market and district coordinates are **approximate town centres**, not APMC gate locations. Verify them before using real distances in your report.
- The default transport rates and loading charges are **illustrative assumptions**, not surveyed rates.
- The estimate does not include crop loss in transit, waiting time at the market, or payment delays.
- Prices in the app so far are DEMO data. Real decisions need real, recent prices from an official source.
- Price **forecasting** with the ML service comes in Phase 6. This calculator uses only reported prices.
