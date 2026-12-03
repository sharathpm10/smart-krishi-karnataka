# Smart Krishi – Karnataka
## Weather for your district (version 0.14.0)

**What's new:** a 7-day weather forecast for each district, from **Open-Meteo** (free, **no key, no sign-up**).
- **Farmer dashboard:** a "Weather in your district" card with the next 3 days.
- **New "Weather" page** (in the top menu): 7 days for any district, rain and heavy-rain days marked, plain advice, and **Read aloud**.
- **Net return:** under the best market, one line says whether rain is expected there in the next 3 days.

**Time:** about 15 minutes.

---

## 0. How it works (for your viva)

1. Every district already has its headquarters town's latitude and longitude (migration V4).
2. The backend calls `https://api.open-meteo.com/v1/forecast` with those coordinates and asks for 7 days of: weather code, max/min temperature, rain (mm), chance of rain (%), and wind.
3. A day is marked **rain** at **5 mm or more**, or a **70% or higher chance**. **Heavy rain** is **20 mm or more**. These limits are in `application.yml` (`app.weather`), so they are easy to explain and change.
4. Answers are **cached for 60 minutes** per place, so 100 farmers in one district cause one call.
5. Only a location is sent to Open-Meteo, never a user's name or phone.
6. If Open-Meteo can't be reached, the app says "Weather is not available right now". It **never makes up weather**.
7. It's a **forecast, not a guarantee**, and it's for the district HQ town, so a village can differ. The page says so.

Attribution: Open-Meteo's free API is for non-commercial use and asks for credit. Every weather card shows "Weather data by Open-Meteo.com (CC BY 4.0)".

What I tested:
- **68 backend tests pass** (3 new) against a fake Open-Meteo server. They cover the rain and heavy-rain marking, the cache, the Karnataka limits, login, and a clear error when the service fails.
- The pages were checked in Chrome, in English and Kannada, against the same fake server. Screens are in `docs/guides/weather-screens/`. **The weather in those screenshots is made up by the fake server.** It is not a real forecast, so don't use those screenshots in your report as real weather.
- **The real Open-Meteo was not called from the sandbox** (its network blocks it), so step 3 below is the first real test.

---

## 1. Copy the files

1. Stop the backend and the frontend (**Ctrl + C** in their terminals).
2. Extract `smart-krishi-karnataka-v0.14.zip` into Downloads, then:
   ```
   robocopy "%USERPROFILE%\Downloads\smart-krishi-karnataka-v0.14\smart-krishi-karnataka" "C:\dev\smart-krishi-karnataka" /E
   ```
   Check for `Failed : 0`. Your `.env` is not touched, and **there is nothing new to put in `.env`**.
3. Tests (optional but good):
   ```
   cd /d C:\dev\smart-krishi-karnataka\backend
   mvnw.cmd test
   ```
   Expected: `Tests run: 68, Failures: 0, Errors: 0`.

## 2. Start

1. If **port 8080 is in use**, stop the old backend first:
   ```
   for /f "tokens=5" %a in ('netstat -ano ^| findstr :8080 ^| findstr LISTENING') do taskkill /PID %a /F
   ```
2. Backend:
   ```
   cd /d C:\dev\smart-krishi-karnataka\backend
   mvnw.cmd spring-boot:run
   ```
   Health: http://localhost:8080/api/health shows `"version":"0.14.0"`.
3. ML service and `npm run dev` in `frontend` as usual.
4. Open http://localhost:5173 **in Edge** (it has the Kannada voice) and press **Ctrl + Shift + R**.

## 3. Test

1. Log in as a **farmer**. The dashboard shows **"Weather in your district"** (Kannada: **ನಿಮ್ಮ ಜಿಲ್ಲೆಯ ಹವಾಮಾನ**) with 3 days. Compare with `weather-screens/01-dashboard-card.png`.
2. Click **See 7 days**, or **Weather** in the menu. You see 7 tiles. Rainy days are blue and heavy-rain days are red. Change the district.
3. Press **Read aloud** in English, then switch to **ಕನ್ನಡ** and press **ಜೋರಾಗಿ ಓದಿ**.
4. **Net return** → **Compare markets**. Under the best market you see one line: "Weather at … : No rain expected in the next 3 days." or "Rain expected …". Compare with `weather-screens/04-net-return-rain-note.png`.
5. Sanity check: open https://open-meteo.com in the browser, or any weather app, and look at the same town. The rain days should roughly match.

If you see **"Weather is not available right now"**:
- Check that the laptop has internet. The backend calls Open-Meteo, not the browser.
- Look at the backend terminal for `Open-Meteo forecast failed: ...` and send me that line.
- A college Wi-Fi that blocks some sites can cause this. Try a phone hotspot.

Send me a screenshot of the dashboard card and the 7-day page.

## 4. Save in git and push

```
cd /d C:\dev\smart-krishi-karnataka
git status
```
**`.env` must NOT be in the list.** Then:
```
git add .
git commit -m "v0.14.0: 7-day district weather (Open-Meteo) and rain note in net return"
git push
```
