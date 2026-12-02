# Smart Krishi – Karnataka
## Phase 7: Notifications, price alerts, analytics, CSV reports, security tests

**Before you start:** Phase 6 works on your laptop and is committed.
**Time:** about 40 minutes.

---

## 0. What Phase 7 adds

| Feature | How it works | Where in the code |
|---|---|---|
| **Notifications** | Every deal step tells the other side inside the app: new offer, counter-offer, accepted, rejected, withdrawn, order cancelled or delivered, trip accepted, picked up or delivered, and "your account is verified". A **🔔 Notifications** button in the top menu shows the unread count. Nothing is sent by SMS or e-mail, and the page says so. | `notify/NotificationService.java`, `NotificationsPage.tsx`, `NotificationBell.tsx` |
| **Price alerts** | A farmer, buyer or transporter picks a crop, a market (or any market), "goes above" or "goes below", and a price. Each time the admin uploads prices, the alerts are checked. | `notify/AlertService.java`, `AlertsPage.tsx` |
| **Admin analytics** | Deal value, orders per day (chart), offer acceptance rate, average steps to a deal, deals by crop, users, transport and price data. All are counts and sums from the app's own tables. | `analytics/AnalyticsService.java`, `AdminAnalyticsPage.tsx` |
| **My summary** | Farmers and buyers see their own deals by crop, compared with the **market average** around each deal day. Transporters see their trips and fares. | `MySummaryPage.tsx`, `TransporterEarningsPage.tsx` |
| **CSV reports** | Admin: orders, prices, users. Farmer and buyer: my orders. The files open in Excel with Kannada names shown correctly. | `analytics/ReportService.java`, `analytics/Csv.java` |
| **Security** | New security headers, a check that tokens were issued by this app, a second login limit per network address, and **8 security tests**. | `config/SecurityConfig.java`, `SecurityIntegrationTest.java`, **`docs/security.md`** |

### The price alert rules (good for your viva)
- Only prices dated in the **last 3 days** count. Uploading 60 days of old history does not fire 60 alerts.
- An alert fires **at most once per price day**. A second upload for the same day does not repeat it.
- With "any market", the alert uses the highest price (for "above") or the lowest price (for "below") among the new prices.
- If the price is DEMO data, the notification shows a **DEMO** badge.
- An alert reports what a market published. It is not advice to sell or buy, and the page says so.

### The market comparison in "My summary" (put this in your report)
```
market average = average modal price of the crop over ALL markets,
                 in the 7 days up to the deal day,
                 weighted by the quantity of each deal
difference %   = (your average price − market average) ÷ market average × 100
```
Real prices are used when they exist. Otherwise DEMO prices are used, and the table shows **DEMO** next to the number. Varieties and grades are mixed together, so a Hybrid grade A deal can look far above the average. The page explains this.

### How notifications are kept correct
- A notification is saved **in the same database transaction** as the action. If accepting an offer fails, no "accepted" notification is left behind.
- Only the owner can read a notification or mark it as read. Another user's id gives "not found", and a test checks this.
- The text is **not** stored. Only the type and the numbers are saved, and the page writes the sentence in English or Kannada.

### Security work (details in `docs/security.md`)
`docs/security.md` maps every OWASP Top 10 (2021) risk to what the app does and the test that checks it. It also lists honest limitations. The 8 new tests in `SecurityIntegrationTest`:
1. Forged tokens are rejected: no token, garbage, role changed to ADMIN, `alg: none`, expired, wrong issuer, wrong secret.
2. Every role is kept out of the other roles' areas.
3. A buyer cannot open or cancel another buyer's order by guessing its id.
4. SQL injection attempts (`1 OR 1=1`, `'; DROP TABLE users; --`) do nothing.
5. Security headers are present, and errors hide internal details.
6. Password hashes never appear in any answer.
7. One address trying 30 different phone numbers is blocked; the same user can still log in from another address.
8. CORS allows only the frontend.

---

## 1. Update your project files

1. Download **`smart-krishi-karnataka-phase7.zip`** and extract it to `C:\dev\tmp`.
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

No `.env` change, no `npm install` and no `pip install` are needed. The ML service did not change, so you can leave it running.

---

## 2. Backend: tests, then start

```
cd /d C:\dev\smart-krishi-karnataka\backend
mvnw.cmd test
```
You should see **`Tests run: 55, Failures: 0`** and **BUILD SUCCESS**. The 12 new tests are in:
- `AlertsAnalyticsReportsIntegrationTest` (4): notifications for each deal step; price alert rules; analytics add up (for example 10 q × ₹3,500 + 20 q × ₹3,200 = ₹99,000); CSV reports.
- `SecurityIntegrationTest` (8): listed in section 0.

Then start the backend:
```
mvnw.cmd spring-boot:run
```
Look for `Migrating schema ... to version "6 - notifications alerts"`, then `now at version v6`, then `Started SmartKrishiApplication`.

---

## 3. Frontend

Make sure the frontend is running (`npm run dev` in `frontend`). If it says another Vite process is running but the page does not load, see section 6. Open http://localhost:5173 and press **Ctrl + F5**. The home page should say **v0.7.0**.

---

## 4. Test it (15 minutes)

You need the ML service, the backend and the frontend running (three terminals).

**A. Farmer sets alerts.** Log in as the **farmer** → **My dashboard** → **Price alerts** card (or **Market prices** → **Set a price alert**). Create: **Tomato**, **Kolar APMC**, **goes above**, **1500** → **Save alert**. Create a second one: **Ragi**, **Any market**, **goes below**, **3000**.
✅ Both appear under **My alerts** with "Has not fired yet". (Screenshot `01`.)

**B. Admin uploads a price that crosses the line.** Open Notepad and paste these two lines. Change the date to **today** (`YYYY-MM-DD`):
```
price_date,market_code,crop_code,variety,min_price,max_price,modal_price,arrival_quintal
2026-12-02,KLR-APMC,TOMATO,Alert demo,1500,1900,1700,12
```
Save it as `alert.csv` (Save as type: **All files**). Log in as **admin** → **Price uploads** → source **DEMO**, the file, reference `DEMO row to test price alerts` → **Upload**.

**C. Buyer makes an offer.** Log in as the **buyer** → **Marketplace** → make an offer on one of your farmer's open listings (any price and quantity).

**D. Farmer sees both.** Log in as the **farmer**. The top menu shows **🔔 Notifications 2**. Open it.
✅ "New offer for your Tomato…" and "Price alert: Tomato at Kolar APMC is ₹1,700/q, above your line of ₹1,500." with a **DEMO** badge. (Screenshot `02`.) Click **Open** on the offer: it takes you to **My listings**, and the count goes down.

**E. Accept, and the buyer is told.** As the farmer, **Accept** the offer. Log in as the buyer → **🔔 Notifications**.
✅ "Deal accepted: … Phone numbers are now shared on the order." (Screenshot `03`.)

**F. Admin analytics and reports.** Log in as **admin** → **Analytics** (top menu). Try **Last 7 / 30 / 90 days**. Hover over a bar in **Orders per day**. Click **Show as table**. Then click **⬇ Orders (last 30 days)** and open the file in Excel.
✅ The numbers match your orders. The CSV has one row per order, Kannada crop names display correctly, and there are **no phone numbers**. (Screenshot `04`.)

**G. My summary.** As the **farmer** → **My dashboard** → **My summary**. As the **transporter** → **My dashboard** → **Trips and fares**.
✅ Sales value, quantity, deals by crop with the market average, and a **⬇ My orders** download. The transporter sees delivered trips and fares. (Screenshots `05`, `06`.)

**H. Kannada.** Click **ಕನ್ನಡ** → **ಸೂಚನೆಗಳು**. (Screenshot `07` is the phone view.)

**I. See the security headers yourself (optional).** In Chrome, press **F12** → **Network** → reload http://localhost:8080/api/health → click the request → **Response Headers**. You see `content-security-policy`, `x-frame-options: DENY`, `x-content-type-options: nosniff` and `referrer-policy: no-referrer`.

Send me screenshots of **D** (farmer notifications), **F** (admin analytics) and **G** (farmer summary).

---

## 5. Save your work

```
cd /d C:\dev\smart-krishi-karnataka
git status
git add .
git commit -m "Phase 7: notifications, price alerts, analytics, CSV reports and security tests"
git log --oneline -3
```
Check that `.env` is not in the `git status` list before `git add`.

---

## 6. Troubleshooting

| Problem | Fix |
|---|---|
| No 🔔 count after an offer | The count refreshes when you change page, or every minute. Click any menu item. |
| The price alert did not fire | Check the date in `alert.csv` is **today**, the market is **KLR-APMC**, and the modal price is above your line. An alert fires only once per price day, so use a new variety name (for example `Alert demo 2`) and tomorrow's date the next time you test. |
| The CSV shows strange letters in Excel | Open it with **Data → From Text/CSV** and choose UTF-8. Most Excel versions read it correctly by double-click. |
| "Too many failed attempts" when logging in | Five wrong passwords block that phone for 15 minutes. Restarting the backend also clears it (the limits are kept in memory). |
| Vite says another dev process is running, but the page does not load | `taskkill /PID <number from the message> /F`, then `npm run dev` again. |
| `Port 8080 was already in use` | The old backend is still running. Use the PowerShell line in section 1. |
| `Validate failed: Migrations have failed validation` | You edited an old migration file. Restore it with `git checkout -- backend/src/main/resources/db/migration`. |

---

## 7. Honest limitations (for your report)

- Notifications appear only inside the app, and only when the user opens it. There is no SMS, e-mail or push notification; those would need a paid gateway and user consent.
- Alerts are checked when prices are uploaded. If the admin uploads once a day, alerts arrive once a day.
- Analytics describe deals made in this app. With demo accounts and DEMO prices they show demo activity, not real market behaviour.
- The market comparison mixes varieties and grades, and uses DEMO prices when no real prices exist. It is clearly labelled, but it is a rough guide.
- Payments are not handled in the app, so "fares" and "sales" are agreed amounts, not money received.
- The security tests are automated checks written for this project, not a professional penetration test. See `docs/security.md` for the remaining limitations.
- Deployment, final documentation and IEEE material come in Phase 8.
