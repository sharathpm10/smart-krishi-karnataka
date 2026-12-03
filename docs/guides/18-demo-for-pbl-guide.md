# Smart Krishi – Karnataka
## How to run it and show it to your PBL guide (version 0.16.0)

**Is it enough for a PBL project? Yes.** It's a full-stack app with 4 roles, real government price data, maps, net-return calculation, buying and selling with transport, an ML service, weather, Kannada and English, read aloud, offline mode, and 68 automated tests. Most PBL projects have 2 or 3 of these.

What v0.16 changes: the home page text now describes the finished app (no more "Phase 7…"), and offline pages that were never opened say so clearly.

---

## Part A: Apply v0.16 (once, about 5 minutes)

1. Stop everything that is running (**Ctrl + C** in each terminal).
2. Extract `smart-krishi-karnataka-v0.16.zip` into Downloads, then in cmd:
   ```
   robocopy "%USERPROFILE%\Downloads\smart-krishi-karnataka-v0.16\smart-krishi-karnataka" "C:\dev\smart-krishi-karnataka" /E
   ```
   Check for `Failed : 0`.

---

## Part B: Start the project (every time you show it, about 3 minutes)

Do this **10 minutes before** you meet your guide, not in front of them.

**0. Check MySQL is running.** It starts with Windows. If the backend later says it can't connect to the database: press **Win + R**, type `services.msc`, find **MySQL80**, right-click → **Start**.

Open **VS Code** → **File → Open Folder** → `C:\dev\smart-krishi-karnataka`. Open **3 terminals** with **Terminal → New Terminal** (cmd).

**Terminal 1: Backend**
```
for /f "tokens=5" %a in ('netstat -ano ^| findstr :8080 ^| findstr LISTENING') do taskkill /PID %a /F
cd /d C:\dev\smart-krishi-karnataka\backend
mvnw.cmd spring-boot:run
```
Wait for `Started SmartKrishiApplication`. Check http://localhost:8080/api/health. It should show `"status":"UP"` and `"version":"0.16.0"`.

**Terminal 2: ML service** (forecasts and price checks)
```
cd /d C:\dev\smart-krishi-karnataka\ml-service
.venv\Scripts\activate
uvicorn app.main:app --port 8000
```
Wait for `Uvicorn running on http://127.0.0.1:8000`.

**Terminal 3: Website** (the installable, offline version)
```
cd /d C:\dev\smart-krishi-karnataka\frontend
npm run build
npm run preview -- --host
```
Wait for `Local: http://localhost:4173/`.

**Open the app in Edge** (Edge has the Kannada voice): **http://localhost:4173**. Or open the installed **Smart Krishi** app from the Start menu.

**Have these ready** (write them on paper, don't show `.env`):
- one **farmer** account, one **buyer** account, one **transporter** account (registered on this laptop, buyer and transporter verified by admin)
- the **admin** account (the phone and password you put in `.env` as ADMIN_PHONE / ADMIN_PASSWORD)

Before the meeting, press **Import now** once as admin (Price uploads page), so today's prices are fresh.

**If something goes wrong**
| You see | Do this |
|---|---|
| `Port 8080 already in use` | Run the `for /f ... taskkill` line again, then start the backend again |
| Website shows "Could not reach the server" | The backend isn't running. Look at Terminal 1 |
| `localhost:4173` refuses to connect | Terminal 3 stopped. Run `npm run preview -- --host` again |
| ML forecast says ML service down | Terminal 2 isn't running. Start it. Everything else still works |
| Read aloud says no Kannada voice | You're in Chrome. Use Edge |
| No internet in the classroom | Open prices and weather at home first. They'll still show offline, which is a good demo of offline mode |

---

## Part C: What to show (about 10 minutes)

Start by telling your guide the problem in one line:
> "Farmers usually sell at the nearest APMC market. They don't know which market gives the most money **after** transport and fees. Smart Krishi compares markets by estimated net return, in Kannada and English."

**1. Home and language (30 sec)**
- The home page, then click **ಕನ್ನಡ / English** to show both languages.

**2. Farmer (4 min)**: log in as the farmer.
- **Dashboard**: the weather card for the farmer's district (real forecast from Open-Meteo).
- **Market prices**: real APMC prices from **data.gov.in**, with source, date, and old/DEMO labels. Press **Read aloud** (in Kannada, in Edge).
- **Price map**: every market on the map, coloured by price, with the highest starred.
- **Net return**: enter crop and quantity → **Compare markets**. Show the **best market**, how much more it gives than the nearest market, the **map line**, the **rain line** under the best market, and that every cost assumption is shown.
- **Weather**: the 7-day forecast, with rain days marked.
- **My listings**: put a crop up for sale.

**3. Buyer (1.5 min)**: log in as the buyer in another browser (or log out and in).
- **Marketplace**: find the farmer's listing → make an offer.
- Back as farmer → accept → the order is created (show **Orders** and the 🔔 notification).

**4. Transporter (1 min)**
- **Trips**: accept the transport request → mark picked up → delivered.

**5. Admin (1.5 min)**
- Verify a new user.
- **Price uploads**: **Import now** pulls today's prices from data.gov.in. Show the counts (matched, new, not matched).
- **Analytics**: charts from the app's own records, with CSV download.

**6. Phone and offline (1 min)**
- Show the installed app window (own icon, no browser bar).
- **F12 → Network → Offline → F5**: prices and weather still show under the yellow "offline" strip.

End with:
> "All estimates are labelled. The app never promises a profit. It shows the numbers and the assumptions, so the farmer decides."

---

## Part D: Questions your guide may ask (short answers)

- **Where do prices come from?** The Government of India Open Government Data API (data.gov.in, Agmarknet dataset), imported twice a day, plus admin CSV uploads. Each price keeps its source and date.
- **How is net return calculated?** Quantity × modal price, minus transport (trips × distance × rate), loading, market fee %, commission % and other costs. Distance is road distance from OSRM, or straight line × 1.3 marked as an estimate.
- **What does the ML service do?** A separate Python FastAPI service makes price forecasts and flags unusual prices from the stored data.
- **Why Spring Boot and React?** Spring Boot gives security (JWT login, BCrypt passwords, roles) and Flyway database migrations. React with TypeScript gives a fast, typed web app that also works as a phone app (PWA).
- **How is it tested?** 68 backend tests, each starting the whole app on an in-memory database. Outside services (data.gov.in, weather, Azure) are replaced by fake servers inside the tests.
- **What are the limits?** Market locations are approximate town centres. Weather is for the district HQ town. Forecasts and net return are estimates. The online Kannada voice (Azure) is optional and was not set up.

More questions and answers are in your viva document.
