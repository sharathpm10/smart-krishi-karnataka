# Smart Krishi – Karnataka
## More real prices (version 0.9.0) and a demo checklist

**Before you start:** Phase 8 is committed. Your backend runs from `C:\dev\smart-krishi-karnataka\backend`.
**Time:** about 20 minutes, plus the demo practice.

---

## 0. What is new

Your first real import on 2 December received 453 Karnataka rows but saved only 49. Most other rows were for APMC towns and vegetables that the app did not know yet.

This update adds the ones that appeared in **your own "names not matched" list**:

| Added | Names |
|---|---|
| 11 APMC markets | Ramanagara, Bangarpet, Doddaballapur, Hoskote, Chamarajanagar, Honnali, Bagepalli, Kadur, Kumta, Sindhanur, Thirthahalli |
| 13 crops | Brinjal, Beans, Cabbage, Cauliflower, Carrot, Beetroot, Ladies finger (Bhindi), Radish, Ridge gourd, Bitter gourd, Cucumber, Knol khol, Ginger (green) |
| Feed spellings | `Knool Khol`, `Raddish`, `Ridgeguard(Tori)`, `Cucumbar(Kheera)`, `Bhindi(Ladies Finger)`, `Chamrajnagar` and a few others are now understood |

Things to know:
- **Rice is still NOT matched to Paddy.** They are different products with different prices.
- If you had pressed **Ignore** for any of these names earlier, the update removes that ignore. Otherwise the ignore would block the new market or crop.
- The market locations are **approximate town centres**, the same rule as the other 20 markets. The app says "approximate location" next to them.
- **Ask a Kannada-speaking friend to check the new Kannada names once.** They are in `backend\src\main\resources\db\migration\V8__more_markets_and_vegetables.sql`.

The database change is in the new file `V8__more_markets_and_vegetables.sql`. It runs by itself when the backend starts. Tests: 61 (one new test for these names), all passing in my setup. I also tested the upgrade on a MySQL 8.0.46 database at version 7, the same as yours.

---

## 1. Copy the files

1. Stop the backend. Click in its terminal and press **Ctrl + C**, then type `Y` if it asks.
2. Extract `smart-krishi-karnataka-v0.9.zip` into Downloads. Click **Extract** on the screen that opens.
3. In the VS Code terminal (cmd), paste this whole line:
   ```
   robocopy "%USERPROFILE%\Downloads\smart-krishi-karnataka-v0.9\smart-krishi-karnataka" "C:\dev\smart-krishi-karnataka" /E
   ```
   The table at the end should show `Failed : 0`. Your `.env` is not touched.

---

## 2. Run the tests

```
cd /d C:\dev\smart-krishi-karnataka\backend
mvnw.cmd test
```
Expected: `Tests run: 61, Failures: 0, Errors: 0` and `BUILD SUCCESS`. Scroll up a little to find the `Tests run:` line.

---

## 3. Start the backend and let it update the database

```
mvnw.cmd spring-boot:run
```
In the startup text you should see:
```
Migrating schema `smart_krishi` to version "8 - more markets and vegetables"
Successfully applied 1 migration ...
```
If it says **Port 8080 was already in use**, an old backend is still running. Stop it as before:
```
for /f "tokens=5" %a in ('netstat -ano ^| findstr :8080 ^| findstr LISTENING') do taskkill /PID %a /F
```
Open http://localhost:8080/api/health. It should show `"version":"0.9.0"`.

Then start the ML service and the frontend as usual.

---

## 4. Import today's real prices

1. Open http://localhost:5173 and log in as admin. Click **Hide** on the password before any screenshot.
2. Go to **Price uploads** and press **Import now**.
3. Look at the result. **"New prices saved"** should be clearly higher than the 49 from last time. I can't tell you the exact number in advance, because it depends on what data.gov.in publishes today.
4. Look at **"Names not matched yet"** again. Look for these two:
   - **Binny Mill (F&V) Bengaluru APMC**: if it is still there, choose **Bengaluru APMC** and press **Save**. It is Bengaluru's big vegetable yard.
   - **Rice**: press **Ignore**.
   Other towns you don't need can stay in the list. They do no harm.

**Send me a screenshot of the import result** (the run row with the numbers).

Note: data.gov.in usually publishes most of the day's prices in the afternoon. If "Import now" saves very little in the morning, try again after 1 pm. The automatic run at 6:30 pm will also pick them up.

---

## 5. Save in git

```
cd /d C:\dev\smart-krishi-karnataka
git status
```
Check that **`.env` is NOT in the list**. Then:
```
git add .
git commit -m "v0.9.0: 11 more APMC markets and 13 vegetables from the real feed"
```

---

## 6. Demo checklist (practise this once before the review)

Use **real** prices for the demo wherever you can, and say so. Use the DEMO label honestly where the data is demo.

**Before the demo (10 minutes before)**
- [ ] MySQL is running. Start the backend, the ML service and the frontend. http://localhost:8080/api/health shows UP for the database and the ML service.
- [ ] As admin, press **Import now** so the prices are today's. Close the admin tab.
- [ ] Close extra browser tabs and terminals. Your laptop has 8 GB RAM.
- [ ] Set the browser zoom to 110–125% so the audience can read it.
- [ ] Have one **farmer**, one **verified buyer** and one **verified transporter** account ready, and know their phone numbers. Do not show passwords on screen.

**The story (about 8 minutes)**
1. **Problem (30 s):** "The highest price is not always the most money for the farmer, because transport, loading, the market fee and commission differ."
2. **Kannada (30 s):** open the home page and switch ಕನ್ನಡ ↔ English.
3. **Real prices (1 min):** farmer → **Market prices**. Pick a vegetable from today's import, for example Tomato or Brinjal. Point at the source ("Agmarknet via data.gov.in"), the date, and that it is **not** DEMO.
4. **Net return (2 min):** farmer → **Net return**. Same crop, 20 quintal, your village. Show the ranked markets, open **Show the calculation** for the top one, and show that the nearest market is not always the best. Say clearly: "These are estimates; distances are from OSRM or approximate."
5. **Sell (2 min):** farmer creates a listing → buyer makes an offer → farmer counters → buyer accepts → an order appears.
6. **Transport (1 min):** the buyer requests transport, the transporter accepts, and the fare formula (trips × km × rate) is shown.
7. **Admin (1 min):** **Price uploads** (the automatic import, its runs, the unmatched names), then **Price checks** and **Analytics**.
8. **Honesty (30 s):** "Forecasts are shown only where there are at least 14 days of prices. Today they run on DEMO history; the real history grows every day."

**If something fails during the demo**
- "Something went wrong" at login: the backend is not running. Start it.
- The forecast says the ML service is down: start the ML service. The rest of the app still works.
- No prices for a crop: choose a crop that today's import saved (Price uploads shows the run).

---

## 7. What to send me
1. The `Tests run: 61` line.
2. The health page showing 0.9.0.
3. The import result after **Import now** (step 4).
