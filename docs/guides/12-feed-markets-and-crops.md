# Smart Krishi – Karnataka
## The rest of the price-feed names (version 0.10.0)

**Before you start:** version 0.9.0 is on your laptop and pushed to GitHub. Your backend runs from `C:\dev\smart-krishi-karnataka\backend`.
**Time:** about 15 minutes.

---

## 0. What is new

Your "Names not matched yet" list had **99 names: 37 markets and 62 crops**. This update handles them:

| What | How many | Names |
|---|---|---|
| New APMC markets | 37 | Bagalkot, Bantwal, Gangavathi, Kottur, Mulbagal, Puttur, Channagiri, Gundlupet, Haveri, K.R. Pet, Pandavapura, Sagar, Srirangapatna, Sullia, Bailhongal, Haliyal, Harapanahalli, Hiriyur, Holalkere, Honnavar, Kampli, Kundapura, Malur, Shikaripura, Somwarpet, Challakere, Gonikoppal, Hagaribommanahalli (H.B. Halli), Hungund, Kanakapura, Karwar, Kudachi, Kushtagi, Lakshmeshwar, Periyapatna, Srinivaspur, Yellapur |
| New crops | 43 | Vegetables: capsicum, bottle gourd, drumstick, snake gourd, sweet pumpkin, white pumpkin, chow chow (seemebadnekai), sweet potato, green tur pods (thogarikai), ivy gourd (thondekai), elephant yam, field beans (avarekai), cowpea pods (alasandikai), green peas. Spices: garlic, black pepper, coriander seed, fenugreek seed, tamarind. Cereals and pulses: foxtail millet (navane), bajra, wheat, cowpea (alasande), black gram, horse gram. Oilseeds: soyabean, safflower. Plantation: tender coconut, copra. Fruits: pomegranate, apple, sapota, lime, orange, mosambi, papaya, pineapple, watermelon, muskmelon, grapes, guava, custard apple, ber (borehannu) |
| Feed names mapped to crops you already had | 3 | `Red gram/Arhar/Tur(whole)` → Tur, `Sunflower/Sunflower Seed` → Sunflower, `Bunch Beans` → Beans |
| Marked "not one of our crops" | 8 | Rice, Dry Grapes and 6 dals (Avare, Bengal gram, Black gram, Chennangi, Green gram, Red gram split). These are **processed** products. The app compares what a farmer sells, and milled rice is not paddy. |
| Left for you to decide | 4 | **Chilly Capsicum, Gur(Jaggery), Ground Nut Seed, Banana - Green.** I was not sure what they should mean (for example, groundnut seed is shelled kernels, while the app's Groundnut is pods), so I did not guess. |

Things to know:
- Market districts are the districts **the feed itself gave**. Market locations are **approximate town centres**, the same rule as before.
- **Ask a Kannada-speaking friend to check the new Kannada names once.** They are in `backend\src\main\resources\db\migration\V9__feed_markets_and_crops.sql`.
- If you pressed **Ignore** (or "not one of our markets") for one of these names earlier, the update removes that ignore so the new market or crop can work. Any name you **mapped** yourself in the app stays as you set it.
- Tests: **62** (one new test with real feed spellings), all passing in my setup. I sent all 99 names through the importer: only the 4 names above stayed unmatched. I also upgraded a copy of a MySQL 8.0.46 database from version 7 through V8 and V9 without errors.

---

## 1. Copy the files

1. Stop the backend: click in its terminal, press **Ctrl + C**, then type `Y` if it asks.
2. Extract `smart-krishi-karnataka-v0.10.zip` into Downloads (click **Extract**).
3. In the VS Code terminal (cmd), paste this whole line:
   ```
   robocopy "%USERPROFILE%\Downloads\smart-krishi-karnataka-v0.10\smart-krishi-karnataka" "C:\dev\smart-krishi-karnataka" /E
   ```
   The table at the end should show `Failed : 0`. Your `.env` is not touched.

---

## 2. Run the tests

```
cd /d C:\dev\smart-krishi-karnataka\backend
mvnw.cmd test
```
Expected: `Tests run: 62, Failures: 0, Errors: 0` and `BUILD SUCCESS`.

---

## 3. Start the backend

```
mvnw.cmd spring-boot:run
```
In the startup text you should see:
```
Migrating schema `smart_krishi` to version "9 - feed markets and crops"
Successfully applied 1 migration ...
```
If it says **Port 8080 was already in use**, stop the old backend:
```
for /f "tokens=5" %a in ('netstat -ano ^| findstr :8080 ^| findstr LISTENING') do taskkill /PID %a /F
```
Open http://localhost:8080/api/health. It should show `"version":"0.10.0"`.

Then start the ML service and the frontend as usual.

---

## 4. Import again and decide the last 4 names

1. Log in as admin at http://localhost:5173. Click **Hide** on the password before any screenshot.
2. Go to **Price uploads** and press **Import now**.
3. Prices you already saved today count as **duplicates**, not new prices. That is correct. The **not matched** number should now be much lower than 245.
4. In **Names not matched yet**, decide the 4 names. For each one, pick an entry in its **Means** list and press **Save**:
   - **Banana - Green**: raw (cooking) banana. If you want it counted as Banana, choose **Banana**. Otherwise choose **Not one of our crops (ignore)**.
   - **Chilly Capsicum**, **Gur(Jaggery)**, **Ground Nut Seed**: choose **Not one of our crops (ignore)**, unless your team decides otherwise.
   Then press **Import now** once more.

**Send me a screenshot of the import result** (the run row with the numbers). I'll put the real before-and-after numbers in the testing notes and viva sheet.

---

## 5. Save in git and push

```
cd /d C:\dev\smart-krishi-karnataka
git status
```
Check that **`.env` is NOT in the list**. Then:
```
git add .
git commit -m "v0.10.0: 37 APMC markets and 43 crops from the real feed (V9)"
git push
```
Your teammates get the update with `git pull`. Their backend applies V9 by itself the next time it starts.
