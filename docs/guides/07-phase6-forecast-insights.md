# Smart Krishi – Karnataka
## Phase 6: Price forecasts, price checks, buyer suggestions, assistant, photo check

**Before you start:** Phase 5 works on your laptop and is committed (`a979c51`).
**Time:** about 45 minutes.

---

## 0. What Phase 6 adds

| Feature | How it works | Where in the code |
|---|---|---|
| **Price forecast** | Under a market's price history, a farmer or buyer sees the expected modal price for the next 3, 7 or 14 days, with a **likely range**. The app tries three simple methods and keeps the one that was most accurate on that market's own past prices. The error it measured is shown next to the forecast. | `ForecastPanel.tsx` → `GET /api/forecast` → `InsightsService` → ML service `POST /forecast` (`ml-service/app/forecast.py`) |
| **Price checks (admin)** | Recent prices that look unusual compared with the same market's last 30 days, or with other markets on the same day, or that jumped more than 50% from the previous day. Each flag says why and shows the score. | `PriceChecksPage.tsx` → `GET /api/admin/anomalies` → ML `POST /anomalies` (`anomaly.py`) |
| **Suggested for you (buyers)** | On the Marketplace, open listings are ranked out of 100 for the buyer, and every point is explained. | `MatchesSection.tsx` → `GET /api/buyer/matches` → `MatchService.java` |
| **Assistant** | A chat page that answers short questions in English or Kannada: crop prices, forecasts, where to sell, my offers, my orders. It follows **rules** (keywords and crop names), not an AI model, and it says so on the page. | `AssistantPage.tsx` → `POST /api/assistant/chat` → `AssistantService.java` |
| **Photo check** | Checks that a crop photo is big enough, not too dark or bright, has contrast and is sharp. It runs **inside the browser**; the photo is never uploaded. It does **not** detect diseases, and the page says so. | `PhotoCheckPage.tsx` |

The ML service is needed only for forecasts and price checks. If it is not running, those two show "The ML service is not running" and everything else keeps working.

### How the forecast picks its method (put this in your report)
```
Candidates   NAIVE           tomorrow = the last price
             MOVING_AVERAGE  tomorrow = average of the last 7 prices
             LINEAR_TREND    straight line fitted to the last 30 days

Backtest     For every past day d (with at least 14 earlier days), hide everything
             after d, predict d+1 … d+h, and compare with the real price.
             MAE  = average |predicted − real| in ₹
             MAPE = average |predicted − real| ÷ real, in %
             The method with the lowest MAE is used.

Range        forecast + the 10th and 90th percentile of the chosen method's backtest
             errors, so about 80% of past errors fell inside it.
```
- At least **14 days** of prices are needed; otherwise the app says "Not enough price history".
- If real prices and DEMO prices exist for the same day, the real price is used. The panel says how many DEMO days were used.
- **Worked example (screenshot `03`, DEMO data):** Ragi at Mandya APMC, 60 days. Average backtest error: *Same as the last price* ₹210 (5.6%), *Average of the last 7* ₹321 (8.6%), *Trend of the last 30 days* ₹471 (12.3%). So the forecast is ₹3,580 for every day, with a likely range of ₹3,145 to ₹3,600.

### How the price check works
For each price, the **modified z-score** (Iglewicz and Hoaglin, 1993):
```
z = 0.6745 × (price − median) ÷ MAD        MAD = median of |x − median|
```
It is computed against the same market's previous 30 prices (needs at least 5) and against other markets on the same day (needs at least 3). `|z| > 3.5` is flagged, and so is a change of more than 50% from the previous day. The median and MAD are used because one wrong value cannot pull them around, unlike the mean and standard deviation.

### How buyer suggestions are scored (out of 100)
| Part | Points | Rule |
|---|---|---|
| Crop interest | up to 40 | Share of your past offers (×1) and orders (×2) that were this crop |
| Distance | up to 30 | 30 × (1 − km ÷ 300), km from your district centre (straight line × 1.3) |
| Price | up to 20 | Asking price below the 7-day market average scores more. No asking price = 10 |
| Quantity | up to 10 | Enough compared with your usual order size |
Listings where you already have an open offer are left out.

---

## 1. Update your project files

1. Download **`smart-krishi-karnataka-phase6.zip`** and extract it to `C:\dev\tmp`.
2. **Stop the backend** (`Ctrl + C` in its terminal). If you're not sure it stopped, run:
   ```
   powershell -Command "Stop-Process -Id (Get-NetTCPConnection -LocalPort 8080 -State Listen).OwningProcess -Force"
   ```
   Also stop the ML service if it is running (`Ctrl + C`).
3. Copy the files:
   ```
   cd /d C:\dev\smart-krishi-karnataka
   xcopy /e /y /i C:\dev\tmp\smart-krishi-karnataka C:\dev\smart-krishi-karnataka
   rmdir /s /q C:\dev\tmp
   git status
   ```
   `.env` must **not** be in the `git status` list.

No `.env` change, no new database migration and no `npm install` are needed. The ML service needs one new package (numpy).

---

## 2. ML service: install, test, start

Open a **new terminal** (cmd):
```
cd /d C:\dev\smart-krishi-karnataka\ml-service
.venv\Scripts\activate
pip install -r requirements.txt
python -m pytest
```
✅ The prompt starts with `(.venv)`, and pytest shows **`8 passed`**: health, 5 forecast tests (not enough data, flat prices, a rising trend picks LINEAR_TREND, the range contains the forecast, horizon 30 is refused) and 3 price check tests (including one whose score of 6.745 was worked out by hand).

Then start it, and **leave this terminal open**:
```
uvicorn app.main:app --reload --port 8000
```
✅ `Uvicorn running on http://127.0.0.1:8000`. Open http://localhost:8000/health: it shows `"version":"0.6.0"`.

If `.venv\Scripts\activate` says the path is not found, the virtual environment was never created. Run `py -3.12 -m venv .venv` first (Phase 1 guide, step on the ML service).

---

## 3. Backend: tests, then start

```
cd /d C:\dev\smart-krishi-karnataka\backend
mvnw.cmd test
```
You should see **`Tests run: 43, Failures: 0`** and **BUILD SUCCESS**. The 5 new tests:
- `InsightsIntegrationTest` (uses a small fake ML service inside the test):
  1. The forecast sends one price per day, prefers real prices over DEMO on the same day, and limits the horizon to 14.
  2. Price checks send each price's market history and other markets' prices; a farmer gets "forbidden".
- `MatchAndMlDownIntegrationTest`:
  3. Suggestions rank a nearby cotton listing above a far one and above another crop.
  4. The assistant answers in English and Kannada (ಹತ್ತಿ ಬೆಲೆ ಎಷ್ಟು), asks for a crop when needed, and refuses an empty message.
  5. When the ML service is down, the forecast gives a clear "ML_UNAVAILABLE" message instead of crashing.

Then start the backend:
```
mvnw.cmd spring-boot:run
```
Look for `Started SmartKrishiApplication`. Open http://localhost:8080/api/health: `mlService` must say **UP**. If it says DOWN, the ML terminal from step 2 is not running.

---

## 4. Frontend

If it is still running, it picks up the changes by itself. Otherwise run `npm run dev` in `frontend`. Open http://localhost:5173 and press **Ctrl + F5**. The home page should say **v0.6.0**.

You now have **three terminals**: ML service (8000), backend (8080), frontend (5173).

---

## 5. Test it (20 minutes)

**A. Load 60 days of DEMO prices.** A forecast needs at least 14 days, so the DEMO sample file now has 60 days. Log in as **admin** → **Price uploads** → **Download DEMO sample file**. Source **DEMO**, choose the file you downloaded, reference `DEMO sample, 60 days (made-up numbers)` → **Upload**.
✅ "Saved … prices". Lines you uploaded before are skipped as duplicates; that is safe.

**B. Add one deliberately wrong price.** Open Notepad, paste these two lines, and change the date to **today** (format `YYYY-MM-DD`):
```
price_date,market_code,crop_code,variety,min_price,max_price,modal_price,arrival_quintal
2026-12-02,KLR-APMC,TOMATO,Spike test,3500,4500,4000,10
```
Save it as `spike.csv` (in "Save as type" choose **All files**). Upload it with source **DEMO** and reference `Deliberately wrong DEMO row to test price checks`.
✅ "Saved 1 prices".

**C. Price checks.** Still as admin → **Price checks** (top menu) → **Last 7 days**.
✅ The ₹4,000 tomato at Kolar APMC is at the top with **all three reasons**: far from this market's recent prices, a big jump from the previous day, and far from other markets today. (Screenshot `01`.)
Some other DEMO rows may also be flagged with scores around 4. That is honest: the made-up DEMO prices rise and fall in waves, and the end of a wave can be far from the median of the last 30 days. A flag means "please check", not "wrong".
Now go back to **Price uploads** and **Undo** the `spike.csv` upload, so the wrong price does not appear in the next steps.

**D. Forecast.** Log in as the **farmer** → **Market prices** → crop **Ragi** → in the table, click **History** in the **Mandya APMC** row. Under the history you see **Price forecast**.
✅ A yellow box says the forecast uses DEMO data and is only a demonstration. The chart shows the past (solid line), the forecast (dashed) and the likely range (shaded). Click **How was this calculated?** to see the three methods and their errors. Try **3 days** and **14 days**. (Screenshot `03`.)
Your numbers will be different from the screenshot because the DEMO prices depend on the date.

**E. Assistant.** **Assistant** (top menu). Click the example questions: *What is the tomato price today?*, *Will the ragi price go up next week?* Then type `any offers for me?` and press **Ask**.
✅ Each answer comes from the app's data, shows DEMO labels and dates, and the forecast answer carries the same warnings as the forecast panel. (Screenshot `04`.)

**F. Photo check.** **My dashboard** → **Check a photo**. Choose a clear photo of any vegetable from your phone or laptop, then a dark or blurry one.
✅ The clear one says "Good photo"; the bad one lists what to improve. The blue box says it does not detect diseases. (Screenshots `05`, `06`.)

**G. Buyer suggestions.** As the farmer → **My listings** → list Tomato, quantity **25**, asking price **1150**. Log in as the **buyer** → **Marketplace**.
✅ **Suggested for you** at the top, with a score out of 100 and one line per point. Click a card: it opens the offer form for that listing. (Screenshot `07`.)

**H. Kannada.** Click **ಕನ್ನಡ** → **ಸಹಾಯಕ** (Assistant). Click **ಇಂದು ಟೊಮೆಟೊ ಬೆಲೆ ಎಷ್ಟು?**
✅ The answer is in Kannada. (Screenshot `08` is the phone view.)

**I. ML service off.** Stop the ML terminal (`Ctrl + C`) and open a forecast again.
✅ "The forecasting service is not running"; prices, listings and the assistant's price answers still work. Start it again afterwards.

Send me screenshots of **C** (price checks), **D** (forecast with "How was this calculated?" open) and **G** (buyer suggestions).

---

## 6. Save your work

```
cd /d C:\dev\smart-krishi-karnataka
git status
git add .
git commit -m "Phase 6: price forecasts, price checks, buyer suggestions, assistant and photo check"
git log --oneline -3
```
Check that `.env` and `ml-service\.venv` are not in the `git status` list before `git add`.

---

## 7. Troubleshooting

| Problem | Fix |
|---|---|
| "The forecasting service is not running" | Start it (section 2). Check http://localhost:8000/health. |
| Forecast says "Not enough price history" | That market has fewer than 14 days of prices. Upload the 60-day DEMO sample (step A), or choose another market. |
| `pip install` fails on numpy | Your Python is too new or too old. Use Python 3.11–3.13 and recreate `.venv` with `py -3.12 -m venv .venv`. |
| `'uvicorn' is not recognized` | The virtual environment is not active. Run `.venv\Scripts\activate` in the `ml-service` folder. |
| No **Suggested for you** section | Only buyers see it, and only when there are open listings from other farmers that you have not already made an offer on. |
| Assistant says "Which crop?" | Write the crop name, in English or Kannada, for example `onion price` or `ಈರುಳ್ಳಿ ಬೆಲೆ`. |
| `Port 8000 was already in use` | An old ML service is still running: `powershell -Command "Stop-Process -Id (Get-NetTCPConnection -LocalPort 8000 -State Listen).OwningProcess -Force"` |

---

## 8. Honest limitations (for your report)

- The forecasts use only past prices of one market. They do not know about weather, arrivals, festivals or government decisions. The measured error is shown so users can judge them, and the page says a forecast is not a promise.
- With DEMO data, the forecast and its error describe made-up numbers only. Real accuracy can only be measured after real prices have been collected for several weeks.
- The price check finds values that are unusual, not values that are wrong. A real price shock can be flagged, and a wrong value that looks normal will not be.
- Buyer suggestions and the assistant follow fixed rules written for this project. They are explainable, but they are not machine learning, and the assistant only understands the question types listed on its page.
- The photo check measures photo quality only. Crop disease detection would need a model trained on a large set of labelled crop photos, which this project does not have, so it is not claimed.
- Alerts (for example, "the price crossed ₹X") come in Phase 7.
