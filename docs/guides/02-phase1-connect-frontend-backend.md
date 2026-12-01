# Smart Krishi – Karnataka
## Phase 1, Steps 3–5: Run the starter project and connect frontend ↔ backend ↔ database

**Laptop:** Windows 11, 8 GB RAM. No Docker needed.
**Time:** 45–60 minutes the first time (mostly downloads).
**Before you start:** finish Step 2 (guide `01-phase1-step2-database.md`). The `smart_krishi` database and the `smart_krishi_app` user must exist.

### What this starter project is (and is not)
It **is** a working skeleton with every part connected:
- A React page in **Kannada and English** that shows a live **system status** (backend, database, ML service) and the **31 Karnataka districts** loaded from MySQL.
- A Spring Boot backend with two real APIs, CORS security, automatic database migrations (Flyway), and 4 automated tests.
- A Python FastAPI ML service with a health endpoint and a test.

It is **not** the full platform yet. There's no login, no market prices and no net-return engine. We build those in Phases 2–6 on top of this skeleton.

---

## 0. The big picture: how the connection works

```
 Browser: http://localhost:5173
      │  fetch("/api/health")        ← src/lib/api.ts (the ONLY file that calls the backend)
      ▼
 Vite dev server (port 5173)
      │  proxy: /api/*  →  http://localhost:8080/api/*     ← vite.config.ts
      ▼
 Spring Boot (port 8080)
      │  HealthController → HealthService                   ← backend/.../health/
      │  DistrictController → DistrictRepository (JPA)      ← backend/.../district/
      ├──────────── JDBC ───────────►  MySQL (3306), database smart_krishi
      └──────────── HTTP ───────────►  FastAPI ML service (8000)  /health  (optional)
```

Three ideas to understand (good viva questions):

1. **Proxy (development).** React runs on port 5173 and Spring Boot on port 8080. To the browser those are different "origins". The Vite **proxy** forwards every `/api/...` request from 5173 to 8080, so the browser thinks it's talking to one server.
2. **CORS (security).** If a page calls the backend *directly* (e.g. after deployment), the browser first asks the backend "is this website allowed?". `CorsConfig.java` only allows the URLs in `CORS_ALLOWED_ORIGINS`. Any other website is rejected with **403**, and an automated test checks this.
3. **Configuration in `.env`, not in code.** The database password lives only in the `.env` file at the project root. Spring Boot reads it at startup (`spring.config.import` in `application.yml`). Git ignores `.env`.

---

## 1. Put the project on your laptop

1. Download **`smart-krishi-karnataka-phase1-starter.zip`** from the thread.
2. Right-click the zip → **Extract All…** → extract to `C:\dev\`.
   You should end up with `C:\dev\smart-krishi-karnataka\backend`, `...\frontend` and so on.
   - Windows sometimes creates a doubled folder like `C:\dev\smart-krishi-karnataka\smart-krishi-karnataka\`. If so, move the inner contents up one level.
   - **If you already created `C:\dev\smart-krishi-karnataka` in Step 1:** extract to a temporary folder (e.g. `C:\dev\tmp`), then copy everything **from inside** `tmp\smart-krishi-karnataka` into your existing folder and choose **Replace**. Your existing `.git` folder (your commit history) is kept.
3. Open the folder in VS Code:
   ```powershell
   cd C:\dev\smart-krishi-karnataka
   code .
   ```
   VS Code may suggest installing the recommended extensions (Java, Spring Boot, Python, Tailwind). Click **Install**.

### What's in the zip
```
smart-krishi-karnataka/
├── .env.example            ← copy to .env (next section)
├── .gitignore / .gitattributes
├── README.md
├── backend/                ← Spring Boot (Java 21)
│   ├── mvnw, mvnw.cmd      ← Maven wrapper: downloads Maven for you
│   ├── pom.xml             ← list of Java libraries
│   └── src/
│       ├── main/java/com/smartkrishi/
│       │   ├── SmartKrishiApplication.java   ← starts the server
│       │   ├── config/AppProperties.java     ← reads app.* settings
│       │   ├── config/CorsConfig.java        ← which websites may call the API
│       │   ├── health/                       ← GET /api/health
│       │   └── district/                     ← GET /api/districts (JPA entity, repository, controller)
│       ├── main/resources/
│       │   ├── application.yml               ← configuration (no secrets)
│       │   └── db/migration/V1__create_districts.sql   ← Flyway migration
│       └── test/                             ← automated tests (H2 in-memory DB)
├── frontend/               ← React + TypeScript + Tailwind (Vite)
│   ├── package.json, vite.config.ts (proxy is here)
│   └── src/
│       ├── main.tsx, App.tsx, index.css
│       ├── lib/api.ts          ← every backend call goes through here
│       ├── lib/useApi.ts       ← loading / error / success handling
│       ├── i18n/strings.ts     ← Kannada + English text
│       └── components/StatusCard.tsx, DistrictList.tsx
├── ml-service/             ← Python FastAPI
│   ├── app/main.py         ← GET /health
│   ├── tests/test_health.py
│   └── requirements.txt
├── database/setup/01_create_database.sql   ← from Step 2
└── docs/guides/            ← all guides so far
```

---

## 2. Create your `.env` file (database password)

```powershell
cd C:\dev\smart-krishi-karnataka
Copy-Item .env.example .env
notepad .env
```
Set `DB_PASSWORD=` to the **app user password from Step 2** (not the root password). Save and close.

> If you already made a `.env` in Step 2, open it and make sure it has every line from the new `.env.example` (`SERVER_PORT` and `CORS_ALLOWED_ORIGINS` are new).

---

## 3. Run the backend (Terminal 1)

Open a PowerShell terminal in VS Code (**Terminal → New Terminal**).

### 3.1 Run the automated tests first
```powershell
cd C:\dev\smart-krishi-karnataka\backend
.\mvnw.cmd test
```
The **first run takes 3–10 minutes** because it downloads Maven and the libraries (~150 MB). Later runs take seconds.

✅ **Expected** near the end:
```
Tests run: 4, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```
These tests use a temporary in-memory database, so they pass even if MySQL is off. They check:
health is UP, all 31 districts load with Kannada names, the React dev server is allowed by CORS, and unknown websites are blocked.

### 3.2 Start the backend
```powershell
.\mvnw.cmd spring-boot:run
```
✅ **Expected** log lines (among many others):
```
Successfully applied 1 migration to schema `smart_krishi`, now at version v1
Tomcat started on port 8080 (http)
Started SmartKrishiApplication in X seconds
```
**Leave this terminal running.** Stop it later with **Ctrl + C**.

### 3.3 Test the backend in your browser
- http://localhost:8080/api/health → JSON with `"status":"UP"` and `"database":{"status":"UP","detail":"MySQL 8.x..."}`. `mlService` will say **DOWN**. That's expected until Section 5.
- http://localhost:8080/api/districts → a list of 31 districts with `nameEn` and `nameKn`.

(Tip: Chrome/Edge show raw JSON. Tick "Pretty-print" to make it readable.)

### 3.4 See what Flyway did (optional)
In MySQL Workbench (app-user connection) or `mysql -u smart_krishi_app -p smart_krishi`:
```sql
SHOW TABLES;                         -- districts, flyway_schema_history
SELECT * FROM flyway_schema_history; -- one row: version 1, success = 1
SELECT COUNT(*) FROM districts;      -- 31
```
`flyway_schema_history` is how Flyway remembers which migrations already ran.
**Rule:** never edit `V1__create_districts.sql` after it has run. To change the database, add a new file `V2__something.sql`.

---

## 4. Run the frontend (Terminal 2)

Open a **second** terminal (click **+** in the VS Code terminal panel).

```powershell
cd C:\dev\smart-krishi-karnataka\frontend
npm install
npm run dev
```
- `npm install` runs only the first time, or when `package.json` changes. It creates `node_modules` (~100 MB).
- ✅ **Expected:** `VITE vX.X ready` and `Local: http://localhost:5173/`

Open **http://localhost:5173** in Chrome or Edge. Compare with `docs/guides/expected-home-screen.png` (a screenshot of this exact project running).

✅ **You should see:**
- A green header **ಸ್ಮಾರ್ಟ್ ಕೃಷಿ – ಕರ್ನಾಟಕ** with a language button. Click it to switch to English and back. Your choice is remembered.
- **System status**: Backend ● Running, Database ● Running, AI/ML service ○ Not available (optional).
- **Karnataka districts**: 31 cards. Type `Mys` or `ಮೈ` in the search box to filter.

**🎉 That's your frontend connected to the backend, connected to MySQL.**

### See the connection with your own eyes
Press **F12** → **Network** tab → refresh the page. Click the `health` and `districts` requests:
- The **Request URL** is `http://localhost:5173/api/health` (the proxy forwards it to 8080).
- The **Response** tab shows the same JSON you saw in Section 3.3.

---

## 5. Run the ML service (Terminal 3, optional but recommended)

```powershell
cd C:\dev\smart-krishi-karnataka\ml-service
py -3.12 -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
python -m pytest
uvicorn app.main:app --reload --port 8000
```
- If `py -3.12` fails, use `python -m venv .venv` (your Python must be 3.11–3.13).
- If `Activate.ps1` says "running scripts is disabled": `Set-ExecutionPolicy -Scope CurrentUser RemoteSigned`, then try again.
- After activation, your prompt starts with **`(.venv)`**. Every time you open a new terminal for the ML service, run the `Activate.ps1` line again.
- ✅ pytest: `1 passed`. uvicorn: `Uvicorn running on http://127.0.0.1:8000`.

Check http://localhost:8000/health in the browser, and the auto-generated API docs at http://localhost:8000/docs.

Now go back to http://localhost:5173 and click **Refresh** on the status card → **AI/ML service ● Running**.
This proves the full chain: **React → Spring Boot → FastAPI**.

---

## 6. Experiments: break it on purpose (5 minutes, very useful for understanding)

| Do this | What the page should show | Why |
|---|---|---|
| Stop the ML service (Ctrl+C in Terminal 3) → Refresh | ML: Not available. Everything else still works | The ML service is optional. The core app never depends on it. |
| Stop MySQL (`services.msc` → MySQL84 → Stop) → Refresh status | Database: Not available, with a clear message | The backend reports the problem instead of crashing. **Start MySQL again afterwards.** |
| Stop the backend (Ctrl+C in Terminal 1) → reload page | Red box "Could not reach the backend server…" with Try again | The frontend's error state. Start the backend again and press **Try again**. |

---

## 7. Daily routine (after the first setup)

1. Make sure MySQL is running (it starts with Windows by default).
2. Terminal 1: `cd backend` → `.\mvnw.cmd spring-boot:run`
3. Terminal 2: `cd frontend` → `npm run dev`
4. Terminal 3 (only when needed): `cd ml-service` → `.\.venv\Scripts\Activate.ps1` → `uvicorn app.main:app --reload --port 8000`
5. Open http://localhost:5173

**8 GB RAM tip:** the backend uses about 300–500 MB, Vite about 150 MB and the ML service about 100 MB. Close extra Chrome tabs and other heavy apps while coding.

---

## 8. Troubleshooting

| Problem | Fix |
|---|---|
| `mvnw.cmd` says `JAVA_HOME not found` / `not set` | Set `JAVA_HOME` to your JDK 21 folder (guide 00, B2.3) and open a **new** terminal. |
| `Access denied for user 'smart_krishi_app'@'localhost'` | Wrong `DB_PASSWORD` in `.env`, or `.env` isn't in the project root. Check that `C:\dev\smart-krishi-karnataka\.env` exists (not `.env.txt`; enable *View → Show → File name extensions* in File Explorer). |
| `Unknown database 'smart_krishi'` | Step 2 not done. Run the Step 2 SQL as root. |
| `Web server failed to start. Port 8080 was already in use.` | Another program uses 8080. Find it: `netstat -ano \| findstr :8080`, then `taskkill /PID <number> /F`. Or set `SERVER_PORT=8081` in `.env` **and** `VITE_BACKEND_URL=http://localhost:8081` in `frontend/.env.local`. |
| `Validate failed: Migrations have failed validation` / checksum mismatch | You edited `V1__...sql` after it ran. Undo your edit. (In early development only, you can reset with `DROP DATABASE smart_krishi; CREATE DATABASE smart_krishi CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;` as root, then restart the backend.) |
| Page shows "Could not reach the backend server" but the backend is running | Make sure you opened **http://localhost:5173**, not the `index.html` file directly. Check Terminal 1 for errors. |
| Browser console shows a **CORS error** | You're calling 8080 directly from an origin not in `CORS_ALLOWED_ORIGINS`. In development use port 5173 (proxy). If you changed the frontend port, add it to `CORS_ALLOWED_ORIGINS` in `.env` and restart the backend. |
| `npm install` errors like `EACCES` / `EPERM` | Close VS Code and other terminals that use the folder, delete `frontend\node_modules`, and run `npm install` again. Antivirus scanning can cause this too. |
| Kannada shows as boxes | Should not happen (the Noto Sans Kannada font is bundled). Hard refresh with Ctrl + F5. |
| `pip install` fails building a package | Your Python is too new. Install Python 3.12 and recreate `.venv` with `py -3.12 -m venv .venv`. |

---

## 9. Save your work in Git

```powershell
cd C:\dev\smart-krishi-karnataka
git status          # .env, node_modules, target and .venv must NOT be listed
git add .
git commit -m "Phase 1: connected starter (React + Spring Boot + MySQL + FastAPI)"
git log --oneline
```
If you never ran `git init` (Step 1), run it first.

---

## ✅ Phase 1 checklist

- [ ] `.\mvnw.cmd test` → `Tests run: 4, Failures: 0` and `BUILD SUCCESS`
- [ ] Backend log shows `Successfully applied 1 migration` and `Tomcat started on port 8080`
- [ ] http://localhost:8080/api/health shows backend and database **UP**
- [ ] http://localhost:8080/api/districts shows 31 districts with Kannada names
- [ ] http://localhost:5173 shows the status card and districts, and the language switch works
- [ ] ML service: `pytest` passes and the status card shows ML **Running**
- [ ] The three "break it" experiments behave as described
- [ ] Git commit done, and `.env` was **not** committed

**Reply in the thread** with "Phase 1 done" plus a screenshot of http://localhost:5173, or the exact error text and the section number.

**Next, Phase 2:** user registration and login with Spring Security + JWT, password hashing, the four roles (Farmer, Buyer, Transport provider, Admin) with separate dashboards, and full Kannada/English support with react-i18next.
