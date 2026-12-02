# Smart Krishi – Karnataka
## Automatic daily market prices from data.gov.in

**Before you start:** Phase 7 runs on your laptop. If Phase 7 is not committed yet, finish its tests and commit it first (guide 08, section 5). Then the changes in this update stay separate in git.
**Time:** about 30 minutes, plus the time data.gov.in takes to give you an API key.

---

## 0. Why, and how it works

Until now the admin had to upload a price CSV every day. Now the backend fetches the prices by itself.

**The source.** The Government of India's Open Government Data Platform (**data.gov.in**) publishes the dataset *"Current daily price of various commodities from various markets (Mandi)"*. The data comes from **Agmarknet**. It is free open data under the Government Open Data License – India. You get it through an official **API** with your own free API key, so there is **no scraping**.

**What happens every day (12:30 and 18:30, Indian time):**
```
data.gov.in API ──► keep only Karnataka rows
                ──► match the market name and crop name to this app's 20 markets and 19 crops
                ──► drop rows that would fail our checks (min > modal, price 0, future date, repeated grade)
                ──► save them through the SAME importer as the CSV upload
                      (same checks, duplicates skipped, linked to source "Agmarknet via data.gov.in",
                       price alerts fire, and the admin can Undo it on the Price uploads page)
                ──► record the run (how many rows came, were saved, were not matched)
```

**Name matching (explainable, no guessing).** data.gov.in writes names like `Mysore (Bandipalya)` or `Arhar (Tur/Red Gram)(Whole)`. The app:
1. looks up the whole name (lowercase letters only), then
2. looks up the parts: the text before the bracket and the text inside the brackets (`mysore`, `bandipalya`; `arhar`, `tur`, `red gram`).
3. It uses a part only if all matching parts point to the **same** market or crop.

Old spellings of our market towns (Bangalore, Mysore, Tumkur, Shimoga, Hubli, Belgaum, Gulbarga, Bellary, Bijapur…) are already included. Any name the app cannot match is listed on the admin page. You choose what it means, or mark it "not one of our markets". The app never guesses.

| New file | What it does |
|---|---|
| `backend/.../db/migration/V7__daily_price_feed.sql` | New price source, run history, name matches, unmatched names |
| `backend/.../pricefeed/DataGovInClient.java` | Calls the API. The key is never logged and is removed from error messages |
| `backend/.../pricefeed/NameMatcher.java` | The matching rules above |
| `backend/.../pricefeed/PriceFeedService.java` | Filter, match, check, save through `PriceImportService`, record the run |
| `backend/.../pricefeed/PriceFeedScheduler.java` | Runs it on the schedule |
| `backend/.../pricefeed/PriceFeedController.java` | Admin endpoints `/api/admin/price-feed/...` |
| `frontend/src/pages/prices/PriceFeedSection.tsx` | The "Automatic daily prices" box on **Price uploads** |
| `backend/src/test/.../PriceFeedIntegrationTest.java` | 4 tests against a **fake** data.gov.in server inside the test |
| `backend/src/test/.../PriceFeedNoKeyIntegrationTest.java` | 1 test: without a key, the import is off and explains why |

---

## 1. Get your free data.gov.in API key

1. Open **https://www.data.gov.in** in Chrome.
2. Click **Login / Sign up** (top right) and register with your e-mail. Confirm the e-mail they send you, then log in.
3. Open your account page (click your name or **My Account**). Find the **API key** section and generate a key. Website menus change sometimes. If you can't find it, search the site's help for "API key".
4. Copy the key. It is a long string of letters and numbers.

> 🔒 **The API key is a password.** Never paste it in this chat, never screenshot it, never put it in code, and never commit it. It goes only in your `.env` file (step 3), and `.env` is never committed.

5. **Optional check of the dataset:** on data.gov.in, search for **"Current daily price of various commodities from various markets"**. Open the dataset and look at its API section. The resource id should be `9ef84268-d588-465a-a308-a864a43d0070`. If the site shows a different id, put it in `.env` in step 3 as `DATA_GOV_IN_RESOURCE_ID=...`.

You can do steps 2 and 4 below while you wait for the key.

---

## 2. Update your project files

1. Download **`smart-krishi-karnataka-phase7b.zip`** and extract it to `C:\dev\tmp`.
2. **Stop the backend** (`Ctrl + C` in its terminal). If you're not sure it stopped:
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
   `.env` must **not** be in the list. (`.env.example` will be, which is fine: it only has empty placeholders.)

No `npm install` and no `pip install` are needed. The ML service did not change.

---

## 3. Put the key in `.env` (only there)

```
notepad C:\dev\smart-krishi-karnataka\.env
```
Add this line at the end, with your key after the `=`. Use no quotes and no spaces:
```
DATA_GOV_IN_API_KEY=paste-your-key-here
```
Save and close Notepad. **Don't screenshot this file.**

If you don't have the key yet, skip this step. Everything else still works, and the admin page says "Not set (automatic import is off)".

---

## 4. Backend: tests, then start

```
cd /d C:\dev\smart-krishi-karnataka\backend
mvnw.cmd test
```
You should see **`Tests run: 60, Failures: 0`** and **BUILD SUCCESS** (55 from before, plus 5 new). The tests never call the real data.gov.in. They start a small fake server with made-up rows and check:
- Only Karnataka rows are used. Lowercase and Capitalised field names both work. `Mysore (Bandipalya)` matches Mysuru APMC.
- A row with min > max, a future date, or a second grade of the same crop on the same day is skipped. The importer is never handed a bad row.
- Unknown names (`Bangarpet`, `Banana - Green`) are listed. After the admin matches them, the next run imports them. Rows already stored are counted as duplicates, and an import with nothing new leaves no empty upload behind.
- A refused key, an HTML error page or an empty answer is recorded as **Failed** or **No data**, and the key never appears in any answer, message or audit log.
- Only the admin can use it. Without a key, **Import now** answers `NO_API_KEY`.

Then start the backend:
```
mvnw.cmd spring-boot:run
```
Look for `Migrating schema ... to version "7 - daily price feed"` and then `Started SmartKrishiApplication`.

---

## 5. Test it (10 minutes)

Frontend running (`npm run dev` in `frontend`), then open http://localhost:5173 and press **Ctrl + F5**. The home page shows **v0.7.1**.

**A. See the new box.** Log in as **admin** → **Price uploads**. At the top is **Automatic daily prices (data.gov.in)**.
✅ **API key: Set in .env** and **Next automatic run:** today at 12:30 pm or 6:30 pm (or tomorrow). If it says **Not set**, check step 3 and restart the backend. (Screenshot `01` shows how it looks.)

**B. Import now.** Click **Import now** and wait (up to a minute).
✅ One of these:
- **OK**: "N new prices saved…". The **Last runs** table shows how many Karnataka rows came, how many were saved, and how many names are not matched yet. (Screenshot `02`.)
- **No data**: data.gov.in had no Karnataka rows at that moment. It is updated during the day, so try again later.
- **Failed** with a reason. See section 7.

**C. Match the unknown names.** Under **names from the feed are not matched yet**, look at each name and its district:
- If it is one of our markets with a different spelling, choose that market → **Save**.
- If it is another APMC that is not in this app (for example a taluk market), choose **Not one of our markets (ignore)** → **Save**.
- For crops, choose our crop only if it is really the same product. `Banana - Green` is a different product from `Banana`, so the honest choice may be **ignore**.

Then click **Import now** again.
✅ The new rows from the names you matched are saved, and the rows saved before are counted as duplicates. (Screenshot `03`.)

**D. See where the prices came from.** Scroll down to **Recent uploads**.
✅ A row with source **OGD_DATAGOVIN** and a reference like `data.gov.in API, resource 9ef84268-…, fetched 2026-12-02 09:18 IST`. You can **Undo** it like any upload. (Screenshot `04`.) Then log in as the **farmer** → **Market prices**. The matched crops show today's date and the source **OGD_DATAGOVIN** (hover over it to see "Agmarknet via data.gov.in"), with no DEMO badge.

**E. Automatic run.** Leave the backend running past 12:30 or 18:30. Refresh **Price uploads**.
✅ A new line in **Last runs** with **Started by: Automatic**.

> The screenshots in `docs/guides/phase7b-screens/` were taken in my test setup against a **fake data.gov.in server with made-up prices**. Your numbers and names will differ. They are only there to show the layout.

Send me screenshots of **B** (after Import now) and **C** (after matching). Crop them to the box, and make sure no key is visible anywhere. The page never shows it.

---

## 6. Save your work

```
cd /d C:\dev\smart-krishi-karnataka
git status
git add .
git commit -m "Automatic daily prices from the data.gov.in API, with admin name matching"
git log --oneline -3
```
Check that `.env` is **not** in the `git status` list before `git add`.

---

## 7. Troubleshooting

| What you see | Fix |
|---|---|
| **API key: Not set** | The line in `.env` must be exactly `DATA_GOV_IN_API_KEY=...` (no spaces or quotes), in `C:\dev\smart-krishi-karnataka\.env`. Restart the backend after editing. |
| **Failed: data.gov.in refused the API key (HTTP 401/403)** | The key is wrong, has a space at the end, or is not activated yet. Copy it again from your data.gov.in account. |
| **Failed: Could not reach data.gov.in** | No internet, or a college network or firewall blocks it. Try a phone hotspot. |
| **Failed: HTTP 429** | Too many requests. Wait an hour. The schedule only calls twice a day. |
| **No data** many times in a row | Check the resource id (step 1.5). Try again in the afternoon, after markets report. |
| Many names "not matched" | Normal. Karnataka has many more APMCs than the 20 in this app. Match the ones that are ours and ignore the rest, once. They stay remembered. |
| The automatic run didn't happen | The backend must be running at 12:30 or 18:30. If the laptop was off, click **Import now**. To change the times, add `DATA_GOV_IN_CRON=0 0 9,17 * * *` (9:00 and 17:00) to `.env`. |
| Wrong match by mistake | Open **name matches you added** → **Remove**. To remove prices already saved, **Undo** that upload in **Recent uploads**. |

---

## 8. Honest limitations (for your report)

- The data.gov.in dataset gives only the **latest day's** prices, not history. Forecasts need about 2 months of daily prices, so history builds up day by day while the backend runs. The DEMO sample stays useful until then.
- Not every market reports every crop every day, and the feed can be late or empty. The app shows exactly what came: Karnataka rows, saved, duplicates, not matched, skipped.
- Prices are copied as published. The app checks that they make sense (min ≤ modal ≤ max, not zero, not in the future) and skips the rest. It does not correct them.
- When the feed has two grades for the same market, crop, variety and day, only the first is kept, because the app stores one price per variety per day.
- Matching uses names only, and the admin decides on every name the rules can't settle. There is no fuzzy or AI matching, so nothing is matched silently by guesswork.
- The import runs only while the backend is running. On a real server it would run every day (Phase 8 covers deployment).
- This was tested against a fake server, because my test environment cannot reach data.gov.in. **The first real call happens on your laptop with your key.** Please send me the result of step B either way.
