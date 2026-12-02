# Smart Krishi – Karnataka
## Price map (version 0.11.0)

**Before you start:** version 0.10.0 runs on your laptop.
**Time:** about 15 minutes.

---

## 0. What is new

1. **Price map** (new menu item **Price map**, also linked from **Market prices**):
   - All 68 APMC markets on a map of Karnataka (OpenStreetMap).
   - Choose a crop: each market is coloured by its latest modal price, from light green (low) to dark green (high). Markets with no price are small white circles. You can hide them with the tick box.
   - DEMO prices have a **dashed outline**, and prices older than 3 days have an **amber outline**. The highest price has a ★.
   - Click a circle to see the price, the date, the source and whether the location is approximate.
   - Below the map is a list from highest to lowest price. **Show on map** jumps to that market.
2. **Net-return calculator**: the results now include an **"On the map"** card. It shows your starting place (blue dot), every market coloured by estimated net return, the best one starred, and a dashed straight line to it.

The page tells the user that the highest price is not always the best market, and links to the net-return calculator.

Behind it:
- One new API call, `GET /api/prices/map?cropId=…`.
- Net-return results now also send each market's latitude and longitude.
- No database change, so no new migration.
- 62 backend tests pass (the new checks are inside existing tests).
- I checked it in Chrome in English and in Kannada on a phone-size screen, with no console errors. The sandbox network blocks OpenStreetMap, so I could not see the background map there. **On your laptop with internet, the map background should appear.** Tell me if it stays grey.

Screens (from my sandbox, so without the background map): `docs/guides/map-screens/`.

---

## 1. Stop the backend and the frontend

In each terminal press **Ctrl + C**, then type `Y` if it asks.

## 2. Copy the files

1. Extract `smart-krishi-karnataka-v0.11.zip` into Downloads (**Extract All… → Extract**).
2. In the VS Code terminal (cmd), paste this whole line:
   ```
   robocopy "%USERPROFILE%\Downloads\smart-krishi-karnataka-v0.11\smart-krishi-karnataka" "C:\dev\smart-krishi-karnataka" /E
   ```
   You should see `Failed : 0`.

## 3. Install the new map library (frontend only, once)

```
cd /d C:\dev\smart-krishi-karnataka\frontend
npm install
```
It adds **leaflet** (the map library). Expected: `found 0 vulnerabilities` or similar, with no red `ERR!`.

## 4. Run the backend tests

```
cd /d C:\dev\smart-krishi-karnataka\backend
mvnw.cmd test
```
Expected: `Tests run: 62, Failures: 0, Errors: 0` and `BUILD SUCCESS`.

## 5. Start everything

1. Backend:
   ```
   mvnw.cmd spring-boot:run
   ```
   If **Port 8080 was already in use**:
   ```
   for /f "tokens=5" %a in ('netstat -ano ^| findstr :8080 ^| findstr LISTENING') do taskkill /PID %a /F
   ```
   http://localhost:8080/api/health should show `"version":"0.11.0"`.
2. Start the ML service as usual.
3. Frontend, in a new terminal:
   ```
   cd /d C:\dev\smart-krishi-karnataka\frontend
   npm run dev
   ```

## 6. Try it

1. Open http://localhost:5173 and log in as a farmer.
2. Click **Price map** in the top menu. Choose **Tomato**, then a crop that today's import saved (for example **Onion** or **Potato**).
3. Click a few circles. Untick **Also show markets with no price**.
4. In the list below the map, press **Show on map** for one market.
5. Go to **Net return**, press **Compare markets**, and scroll to **On the map**.
6. Switch to **ಕನ್ನಡ** and look at the Price map once.

**Send me two screenshots:** the Price map, and the "On the map" card in Net return.

## 7. Save in git and push

```
cd /d C:\dev\smart-krishi-karnataka
git status
```
Check that **`.env` is NOT in the list**. Then:
```
git add .
git commit -m "v0.11.0: price map and net-return map"
git push
```
Teammates run `git pull` and then **`npm install` in `frontend`** once, because of the new map library.
