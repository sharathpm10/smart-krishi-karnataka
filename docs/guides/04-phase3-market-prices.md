# Smart Krishi – Karnataka
## Phase 3: Crops, APMC markets and daily prices (with source, date and DEMO labels)

**Before you start:** Phase 2 works on your laptop and is committed (`62af228`).
**Time:** about 30 minutes.

---

## 0. What Phase 3 adds

| Feature | How it works | Where in the code |
|---|---|---|
| **Crops and markets** | 19 common Karnataka crops (English + Kannada) and 20 APMC markets, each linked to its district. | `V3__crops_markets_prices.sql`, `CatalogController.java` |
| **Price sources** | Every price says where it came from: `DEMO`, `AGMARKNET`, `KSAMB` or `APMC_BOARD`. Only `DEMO` is marked `is_demo = TRUE`. | table `price_sources` |
| **Daily prices** | Min, max and modal price in ₹ per quintal, arrival quantity, price date, source, and the time it was added. The database itself refuses min > modal > max or prices ≤ 0. | table `daily_prices` |
| **Admin CSV upload** | The admin uploads a CSV file, chooses the source, and writes where the numbers came from. **All-or-nothing:** one bad line means nothing is saved, and every problem is listed with its line number. | `AdminPricesPage.tsx` → `POST /api/admin/prices/import` → `PriceImportService` |
| **Duplicates and undo** | Uploading the same lines again skips them as duplicates. Each upload is a "batch" that the admin can undo. | `price_import_batches`, `DELETE /api/admin/prices/imports/{id}` |
| **Market price board** | Any logged-in user chooses a crop (and optionally a district) and sees each market's latest price, highest first. | `PricesPage.tsx` → `GET /api/prices/latest` |
| **Freshness** | Each price shows "Today", "Yesterday" or "N days old". Prices older than 3 days get an amber warning. Days are counted in India time. | `PriceQueryService.STALE_AFTER_DAYS` |
| **DEMO labels** | DEMO prices carry a **DEMO** badge on every row, in the chart tooltip and in the upload list, plus a warning banner above the table. | `DemoBadge` in `PricesPage.tsx` |
| **Price history** | Click **History** to see a chart of the modal price with a min–max band for 7, 30 or 90 days, plus the same numbers as a table. | `PriceHistoryPanel.tsx`, `PriceChart.tsx` |
| **Audit** | Every upload and undo is written to the audit log. | `PRICES_IMPORTED`, `PRICE_IMPORT_UNDONE` |

**Honesty rules built in (good for your viva):**
- **No scraping.** Prices only enter through an admin upload with a named source and a written reference.
- **No fake "live" data.** The app has no real prices until an admin uploads them. The DEMO sample is made-up and labelled DEMO everywhere.
- **No promises.** The price page says these are reported prices, not what the farmer will get.
- **The lists need checking.** The crop names in Kannada and the APMC market list are a starting set. Check them against the Karnataka State Agricultural Marketing Board / Agmarknet lists before you quote them in your report.

### Why plain SQL here instead of JPA?
Phase 2 used JPA entities (`User`, `FarmerProfile`). Phase 3 uses `JdbcTemplate` (plain SQL) because "each market's latest price" is a report query, and a CSV upload is a bulk insert. Both are shorter and clearer as SQL. Spring Boot lets you mix both in one project.

### How an upload works
```
 Admin browser                 Spring Boot (PriceImportService)                  MySQL
   │ POST file + source +        │                                                 │
   │ reference ────────────────► │ 1. header must match the template               │
   │                             │ 2. check EVERY line: date, codes, numbers,      │
   │                             │    min ≤ modal ≤ max, not in future             │
   │ ◄── {ok:false, errors[]} ── │ 3. any error? → save NOTHING, list all problems │
   │                             │ 4. all good → one transaction:                  │
   │                             │    create batch, skip duplicates, insert ─────► │
   │ ◄── {ok:true, saved, dup} ─ │    write audit log                              │
```

---

## 1. Update your project files

Phase 3 only **adds and changes** files. It deletes nothing, so no `rmdir` this time.

1. Download **`smart-krishi-karnataka-phase3.zip`** and extract it to `C:\dev\tmp` (right-click → Extract All → type `C:\dev\tmp`).
2. **Stop the backend** (click its terminal and press `Ctrl + C`, then `Y` if asked). The frontend can keep running.
3. In a terminal, run these one at a time:
   ```
   cd /d C:\dev\smart-krishi-karnataka
   xcopy /e /y /i C:\dev\tmp\smart-krishi-karnataka C:\dev\smart-krishi-karnataka
   rmdir /s /q C:\dev\tmp
   git status
   ```
   `git status` should list new folders such as `backend/src/main/java/com/smartkrishi/price/` and `frontend/src/pages/prices/`. **`.env` must not be in the list.**

No `.env` changes are needed for Phase 3.

---

## 2. Backend: run the tests, then start it (Terminal 1)

```
cd /d C:\dev\smart-krishi-karnataka\backend
mvnw.cmd test
```
You should see **`Tests run: 24, Failures: 0`** and **BUILD SUCCESS**. The 7 new tests are in `PriceIntegrationTest.java`. They check the upload rules, duplicates, undo, DEMO labels, freshness, history and that only the admin can upload.

Then start it:
```
mvnw.cmd spring-boot:run
```
Look for these lines in the log:
```
Migrating schema `smart_krishi` to version "3 - crops markets prices"
Successfully applied 1 migration ... now at version v3
Started SmartKrishiApplication
```

If it says port 8080 is in use, the old backend is still running. Use the same fix as in Phase 2 (find the PID on port 8080 and stop it).

---

## 3. Frontend (Terminal 2)

If the frontend is still running, Vite picks up the new files by itself. Otherwise:
```
cd /d C:\dev\smart-krishi-karnataka\frontend
npm run dev
```
No `npm install` is needed: Phase 3 adds no new packages. Open http://localhost:5173 and press **Ctrl + F5**. The yellow note on the home page should now start with **"Phase 3"**.

---

## 4. Test it (15 minutes): do these in order

### 4.1 Admin: a file with mistakes saves nothing
1. Log in as admin (`9900000001` and your admin password from `.env`).
2. Click **Price uploads** in the top bar (or the green **Market price data** card).
3. Click **Download empty template**. Open it in Notepad and add these lines under the header, then save it as `bad.csv`:
   ```
   2026-12-01,KLR-APMC,TOMATO,Local,900,1500,1200,600
   31-02-2026,KLR-APMC,TOMATO,Local,900,1500,1200,600
   2026-12-01,XYZ-APMC,TOMATO,Local,900,1500,1200,600
   2026-12-01,MDY-APMC,RAGI,Local,4000,3800,3900,40
   ```
4. Choose source **Agmarknet**, choose `bad.csv`, write `Test of a file with mistakes`, and click **Upload prices**.
5. You should see **"Nothing was saved"** and 3 problems: line 3 (date), line 4 (market code), line 5 (min > modal). Line 2 was fine, but it was **not** saved either. That is the all-or-nothing rule.

### 4.2 Admin: upload the DEMO sample
1. Click **Download DEMO sample file**. It contains 182 made-up prices for the last 14 days.
2. Choose source **DEMO – DEMO sample data**, choose `prices-DEMO-sample.csv`, write `DEMO sample generated by the app`, and click **Upload prices**.
3. You should see **"Saved 182 prices. 0 lines were already stored"**.
4. Upload the same file again. Now it says **"Saved 0 prices. 182 lines were already stored"**. Duplicates are safe.
5. In **Recent uploads**, click **Undo** on the second upload (the one with 0 saved). Then the first upload stays with 182 stored.

### 4.3 Farmer: read prices (in Kannada)
1. Log out and log in as your test farmer (`9876500001`).
2. On the dashboard, the **Today's market prices** card is now green and says **Available now**. Click it.
3. You see Tomato prices for 4 markets, each with a **DEMO** badge and the yellow DEMO warning on top.
4. Change the crop to **ರಾಗಿ (Ragi)**, then choose district **ಮಂಡ್ಯ**. Only Mandya APMC remains. Choose **ಉಡುಪಿ**: you get the "no prices in this district" message.
5. Click **ಇತಿಹಾಸ (History)** on a market. Move the mouse over the chart to see each day's numbers. Try **7 / 30 / 90 days**.
6. Optional: press `F12` → toggle the phone view (`Ctrl + Shift + M`). On a phone each market becomes a card with the modal price in big text.

### 4.4 Security checks
- Log out and open http://localhost:5173/prices: you are sent to the login page.
- As the farmer, open http://localhost:5173/admin/prices: you are sent back to the farmer dashboard. (The backend also refuses: `403`.)
- In the admin's audit log on the Admin dashboard you'll see **PRICES_IMPORTED** and **PRICE_IMPORT_UNDONE**.

Screenshots of every step from my test run are in `docs/guides/phase3-screens/`.

---

## 5. The CSV format (for your report)

The first line must be exactly:
```
price_date,market_code,crop_code,variety,min_price,max_price,modal_price,arrival_quintal
```

| Column | Rules |
|---|---|
| `price_date` | `2026-12-01` (recommended), `01-12-2026` or `01/12/2026`. Not in the future. Impossible dates like 31-02 are rejected. |
| `market_code` | A code from the **Market and crop codes** list on the upload page, e.g. `KLR-APMC`. |
| `crop_code` | e.g. `TOMATO`, `RAGI`. Upper or lower case both work. |
| `variety` | As written in the report, e.g. `Local`, `Hybrid`. Empty means `Other`. New varieties are created automatically. |
| `min_price`, `max_price`, `modal_price` | ₹ per quintal, greater than 0, at most 2 decimals, and min ≤ modal ≤ max. `"1,000"` is accepted. |
| `arrival_quintal` | Optional quantity that arrived. |

Limits: 2 MB, 5000 lines, UTF-8 (in Excel: **Save As → CSV UTF-8**).

**Using real data:** download the daily report from Agmarknet (https://agmarknet.gov.in) for a Karnataka market, copy the columns into the template in Excel, and upload it with source **Agmarknet** and a reference like `Agmarknet daily report, Kolar APMC, downloaded 02-12-2026`. Agmarknet's own column layout is different from ours, so this copy step is manual for now. An automatic, API-based import would need an official API key and is not part of this phase.

---

## 6. Save your work

```
cd /d C:\dev\smart-krishi-karnataka
git status
git add .
git commit -m "Phase 3: crops, APMC markets, daily prices with source/date/DEMO labels, CSV upload, history"
git log --oneline -3
```
Check that `.env` is **not** in the `git status` list before you commit.

---

## 7. Troubleshooting

| Problem | Fix |
|---|---|
| `Validate failed: Migration checksum mismatch` | Someone edited V1 or V2. Never edit an old migration. Restore it with `git checkout -- backend/src/main/resources/db/migration`. |
| Upload says "Save the file as CSV UTF-8" | Excel saved it in another encoding. Use **Save As → CSV UTF-8 (Comma delimited)**. |
| Upload says "first line must be exactly the template header" | Download the empty template and paste your rows under its header. Don't rename the columns. |
| Prices page says "no prices" | No upload for that crop yet. Upload the DEMO sample (step 4.2) or real data. |
| All prices show "N days old" | The DEMO sample uses the last 14 days from the day you downloaded it. Download and upload a fresh one. |
| Chart is empty for a market | That market has no prices in the chosen period. Try 90 days. |

---

## 8. Honest limitations (for your report)

- The app has **no real prices** until an admin uploads them. The DEMO sample must never be presented as real market data.
- Prices are **reported** market prices (min/max/modal). They are not a forecast and not a promise.
- The crop list, Kannada crop names and APMC list are a starting set and should be verified against official lists.
- Market locations (latitude/longitude) are empty. They are added in **Phase 4**, together with distance, transport cost and the net-return comparison.
