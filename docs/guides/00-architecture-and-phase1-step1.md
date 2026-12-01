# Smart Krishi – Karnataka
## Part A: How the whole system fits together
## Part B: Phase 1, Step 1 — Set up your laptop

> Written for a beginner. Read Part A once to understand the big picture, then follow Part B line by line. Do not skip the "Verify" boxes. When everything in the final checklist passes, reply in the thread and we will move to Step 2.

---

# PART A — THE ARCHITECTURE IN SIMPLE ENGLISH

## A1. The one-sentence idea

A farmer tells the app **what crop, how much, and where they are**. The app looks up **verified market prices**, works out **road distance and transport cost** to each market, subtracts **all expenses**, and shows the **estimated net return** for every market, with an honest explanation and a data-freshness label.

## A2. The six building blocks

Think of the system as a restaurant:

| Block | Restaurant analogy | Technology | What it does |
|---|---|---|---|
| **1. Frontend** | The dining room and menu | React + TypeScript + Tailwind, runs in the browser | Screens, forms, charts, Kannada/English switch. It never talks to the database directly. |
| **2. Backend** | The head chef and manager | Java Spring Boot (REST API) | Login, roles, business rules, the Fair-Return Engine, fare calculation, orders. The only component allowed to read/write the database. |
| **3. Database** | The store room | MySQL 8 | Permanent storage: users, crops, markets, every price record (with source and time), listings, offers, transport requests, audit logs. |
| **4. ML service** | A specialist consultant | Python + FastAPI + scikit-learn + pandas | Price forecasting, anomaly detection, buyer matching scores, image quality assessment. Called **only by the backend**, never by the browser. |
| **5. Routing service** | The delivery map | OSRM (OpenStreetMap-based) | Gives road distance (km) and travel time between farmer and market. |
| **6. Data-provider layer** | The suppliers | Java interfaces inside the backend | Brings market prices in from approved sources: CSV/Excel import, admin entry, and later a verified government API. |

## A3. How they connect (the diagram)

```
                     ┌─────────────────────────────────────┐
   Farmer / Buyer /  │  FRONTEND  (React + TS, port 5173)  │
   Transport / Admin │  Kannada + English, charts, forms   │
   on phone/laptop   └──────────────────┬──────────────────┘
                                        │  HTTPS + JSON (REST)
                                        │  JWT token in every request
                                        ▼
┌──────────────────────────────────────────────────────────────────────┐
│                 BACKEND  (Spring Boot, port 8080)                    │
│                                                                      │
│  Security (JWT + roles) → Controllers → Services → Repositories      │
│                                                                      │
│  Services: Auth · Users · Crops · Markets · Prices · Listings ·       │
│            Offers · Orders · Transport · FairReturnEngine ·          │
│            FareCalculator · Alerts · Reports · Audit                 │
│                                                                      │
│  ┌──────────────── Provider interfaces (pluggable) ───────────────┐  │
│  │ MarketPriceProvider:  CsvImport | AdminEntry | Demo | GovtAPI* │  │
│  │ RoutingProvider:      OSRM      | StraightLine fallback        │  │
│  │ MlClient:             FastAPI   | "unavailable" fallback       │  │
│  └────────────────────────────────────────────────────────────────┘  │
└─────────┬───────────────────────┬──────────────────────┬─────────────┘
          │ JDBC (SQL)            │ HTTP JSON            │ HTTP
          ▼                       ▼                      ▼
 ┌──────────────────┐   ┌─────────────────────┐  ┌───────────────────┐
 │ MySQL 8          │   │ ML SERVICE          │  │ OSRM routing      │
 │ port 3306        │   │ FastAPI, port 8000  │  │ (public demo or   │
 │ Flyway migrations│   │ forecast, anomaly,  │  │  self-hosted in   │
 │ history kept     │   │ matching, image QA  │  │  Docker later)    │
 └──────────────────┘   └─────────────────────┘  └───────────────────┘

 * GovtAPI is added only after we confirm an authorised source and its terms.
```

## A4. Follow one request end-to-end

**"I have 1,000 kg tomatoes in Kolar. Where should I sell?"**

1. **Frontend** sends `POST /api/recommendations` with crop, quantity and the farmer's location, plus the login token.
2. **Backend security** checks the token and that the user has the `FARMER` role.
3. **Price service** fetches the latest *verified* tomato prices for nearby Karnataka APMC markets from MySQL, including each record's **source**, **date** and **status** (VERIFIED / DEMO / FLAGGED).
4. **Routing provider** asks OSRM for road distance and travel time to each market. If OSRM is down, the fallback estimates distance from coordinates and **labels it as an approximation**.
5. **Fare calculator** applies admin-configured rates: `base charge + km × rate per km + loading charges`, respecting minimum fare and vehicle capacity.
6. **Fair-Return Engine** computes for each market:
   - Gross value = price/kg × quantity
   - Expenses = transport + loading/unloading + market fees + packaging + other
   - Net return = gross − expenses, and net return per kg
7. It **ranks** markets by net return, adjusted for data age and reliability, and writes a plain-language **reason** ("Market C: highest estimated net return; price data is 1 day old").
8. Optionally the backend asks the **ML service** for a forecast range, which is shown separately and labelled as uncertain.
9. **Frontend** shows cards per market with the full breakdown, assumptions, and a freshness badge. Nothing is ever called "guaranteed".

## A5. Why it is split this way (good for your viva)

- **Separation of concerns**: UI, business rules, data and AI can each be tested and changed independently.
- **Browser never touches MySQL or the ML service**: everything passes through backend security, so private farmer data stays protected.
- **Provider interfaces** mean we can start with CSV and DEMO data today and plug in a verified live API later **without rewriting** the engine. This is exactly what your prompt asks for regarding honest data sources.
- **The ML service is optional at runtime**: if Python is not running, the core app (prices, comparison, net return) still works. That keeps the research contribution (the explainable net-return engine) independent of AI.

## A6. Honest notes about external services

- **Market prices**: The Government of India Open Data portal (data.gov.in) publishes Agmarknet-based daily mandi price data and offers an API with a free key. We will **check its current terms, coverage for Karnataka, and update frequency in Phase 3** before using it. Until then, all sample data will be clearly marked **DEMO**.
- **Routing**: OSRM's public demo server is for light testing only and has a usage policy. For a college project we use it lightly with a fallback; for heavier use, OSRM can be self-hosted with Docker using a Karnataka/India OpenStreetMap extract (Phase 4/8).
- **No scraping** of websites, ever.

## A7. Development roadmap (what comes after this step)

| Phase | What you will have at the end |
|---|---|
| 1 | Tools installed, folders created, database created, empty backend + frontend + ML service running |
| 2 | Login/registration, JWT, 4 role dashboards, Kannada/English |
| 3 | Crops, districts, APMC markets, price records with history, CSV import |
| 4 | Distance, transport fare, Fair-Return Engine with unit tests, recommendations |
| 5 | Listings, buyer offers, negotiation, transport requests, orders |
| 6 | Forecasting, anomaly detection, buyer matching, image assistant, chat assistant |
| 7 | Alerts, analytics, CSV/PDF reports, security and performance tests |
| 8 | Deployment, GitHub, documentation, IEEE paper material |

**Phase 1 is split into small steps:**
- **Step 1 (this document)**: install tools, verify, create folder structure, first Git commit.
- Step 2: create MySQL database and a dedicated database user.
- Step 3: generate and run the Spring Boot backend.
- Step 4: generate and run the React frontend.
- Step 5: create and run the FastAPI ML service, then connect all three with a health check.

---

# PART B — PHASE 1, STEP 1: INSTALL PREREQUISITES

## B0. Objective

By the end of this step your laptop can compile Java, run Node, run Python, run MySQL, and use Git, and you have an empty project folder under version control.

**Time needed:** about 1–2 hours, mostly downloads.
**Disk space:** about 8 GB free (15 GB+ if you also install Docker).
**RAM:** 8 GB works; 16 GB is comfortable. If you have 8 GB, **skip Docker for now**.

## B1. What you will install

| Tool | Version | Why |
|---|---|---|
| JDK (Eclipse Temurin) | **21 (LTS)** | Runs and compiles Spring Boot |
| Node.js | **Current LTS** (even-numbered, e.g. 22.x or 24.x) | Runs the React dev server and npm |
| MySQL Server | **8.4 LTS** (8.0 also fine) | Database |
| MySQL Workbench | latest | Visual tool to see tables (optional but helpful) |
| Python | **3.11 or 3.12** | ML service. Avoid the very newest version; some ML libraries lag behind it |
| Git | latest | Version control |
| VS Code | latest | Main editor for everything |
| IntelliJ IDEA | latest (free edition) | Optional; nicer for Java |
| Postman or Bruno | latest | Optional; to test APIs |
| Docker Desktop | latest | Optional; for later phases |

**You do NOT need to install Maven.** Spring Boot projects include a "Maven wrapper" (`mvnw`) that downloads it automatically.

---

## B2. WINDOWS (main instructions)

### B2.1 Open the right terminal

Press **Start**, type **PowerShell**, click **Windows PowerShell**. (Use normal mode; only open "Run as administrator" if a command below says so or fails with an access error.)

Check that `winget` (the Windows package manager) exists:

```powershell
winget --version
```

- If you see a version like `v1.x.x`, continue.
- If you get "not recognized": open **Microsoft Store**, search **App Installer**, install/update it, then reopen PowerShell. If winget still doesn't work, use the "Manual download" links in each section.

> **Important rule:** after installing anything, **close and reopen PowerShell** before verifying. New programs are only visible to new terminal windows.

### B2.2 Git

```powershell
winget install --id Git.Git -e
```
Manual download: https://git-scm.com/download/win (accept the defaults in the installer).

Configure your identity (use your own name and email):
```powershell
git config --global user.name "Your Name"
git config --global user.email "you@example.com"
git config --global init.defaultBranch main
git config --global core.autocrlf true
```

✅ **Verify**
```powershell
git --version
```
Expected: `git version 2.x.x`

### B2.3 JDK 21 (Eclipse Temurin)

```powershell
winget install --id EclipseAdoptium.Temurin.21.JDK -e
```
Manual download: https://adoptium.net → choose **Temurin 21 (LTS)**, Windows x64, `.msi`.
In the manual installer, make sure **"Set JAVA_HOME variable"** and **"Add to PATH"** are both enabled (click the red X next to them and choose "Will be installed on local hard drive").

✅ **Verify** (in a NEW PowerShell window)
```powershell
java -version
javac -version
echo $env:JAVA_HOME
```
Expected: `openjdk version "21.x.x"` and `javac 21.x.x`. `JAVA_HOME` should print a folder like `C:\Program Files\Eclipse Adoptium\jdk-21...`.

**If `JAVA_HOME` is empty:**
1. Start → type **"environment variables"** → **Edit the system environment variables** → **Environment Variables…**
2. Under *System variables* → **New** → Name `JAVA_HOME`, Value = the JDK folder (find it in `C:\Program Files\Eclipse Adoptium\`).
3. OK, close, reopen PowerShell, check again.

**If `java -version` shows an older version (like 8 or 17):** another Java is earlier in your PATH. In the same Environment Variables window, edit **Path**, move the Temurin 21 `bin` entry to the top.

### B2.4 Node.js LTS

```powershell
winget install --id OpenJS.NodeJS.LTS -e
```
Manual download: https://nodejs.org → choose the **LTS** button.

✅ **Verify**
```powershell
node -v
npm -v
```
Expected: `node` shows an even-numbered major version (e.g. `v22.x.x` or `v24.x.x`), `npm` shows `10.x` or newer.

**If PowerShell says "running scripts is disabled on this system" when running `npm`:**
```powershell
Set-ExecutionPolicy -Scope CurrentUser -ExecutionPolicy RemoteSigned
```
Type `Y` and press Enter. This only affects your user account and allows locally installed scripts like npm to run.

### B2.5 Python 3.12

```powershell
winget install --id Python.Python.3.12 -e
```
Manual download: https://www.python.org/downloads/windows/ → Python 3.12.x, Windows installer (64-bit).
In the manual installer, **tick "Add python.exe to PATH"** on the first screen before clicking Install.

✅ **Verify**
```powershell
python --version
pip --version
```
Expected: `Python 3.12.x` and a pip version.

**If `python` opens the Microsoft Store instead:** Start → **"Manage app execution aliases"** → turn **off** both *python.exe* and *python3.exe* aliases. Reopen PowerShell. You can also use the launcher: `py -3.12 --version`.

### B2.6 MySQL 8.4 Server + Workbench

Use the official installer; it's the easiest for beginners because it sets the root password and the Windows service for you.

1. Go to https://dev.mysql.com/downloads/installer/ → download **MySQL Installer for Windows** (the larger "full" file is simplest). You can click **"No thanks, just start my download"**.
   - If only the MySQL 8.4 *MSI for MySQL Server* is offered for your version, download **MySQL Community Server 8.4 LTS (Windows MSI)** from https://dev.mysql.com/downloads/mysql/ and **MySQL Workbench** separately from https://dev.mysql.com/downloads/workbench/.
2. Run it. Choose a **Custom** or **Server only** setup and include **MySQL Server 8.4** and **MySQL Workbench**.
3. Configuration screens:
   - **Type**: Development Computer
   - **Port**: `3306` (leave default)
   - **Authentication**: use the recommended strong password encryption
   - **Root password**: choose one and **write it down safely**. You'll need it in Step 2. Do not use a password you use elsewhere.
   - **Windows Service**: tick *Configure MySQL Server as a Windows Service* and *Start at system startup*.
4. Finish.

Add MySQL's command-line tool to PATH (so `mysql` works in PowerShell):
1. Find the folder, usually `C:\Program Files\MySQL\MySQL Server 8.4\bin`.
2. Environment Variables → System variables → **Path** → **Edit** → **New** → paste that folder → OK.
3. Reopen PowerShell.

✅ **Verify**
```powershell
mysql --version
mysql -u root -p -e "SELECT VERSION();"
```
Enter your root password when asked. Expected: a table showing `8.4.x` (or `8.0.x`).

**If you get "Can't connect to MySQL server on localhost":** the service isn't running. Press Win+R → `services.msc` → find **MySQL84** (or MySQL80) → right-click → **Start**.

### B2.7 VS Code + extensions

```powershell
winget install --id Microsoft.VisualStudioCode -e
```
Manual download: https://code.visualstudio.com

Reopen PowerShell, then install the extensions we'll use:
```powershell
code --install-extension vscjava.vscode-java-pack
code --install-extension vmware.vscode-boot-dev-pack
code --install-extension ms-python.python
code --install-extension dbaeumer.vscode-eslint
code --install-extension esbenp.prettier-vscode
code --install-extension bradlc.vscode-tailwindcss
```
(If any extension ID fails, search for it by name in VS Code's Extensions panel: "Extension Pack for Java", "Spring Boot Extension Pack", "Python", "ESLint", "Prettier", "Tailwind CSS IntelliSense".)

✅ **Verify**
```powershell
code --version
code --list-extensions
```

### B2.8 (Optional) IntelliJ IDEA

Download from https://www.jetbrains.com/idea/download/ and use the free version. As a student you may also qualify for JetBrains' free educational licence; check their site. **VS Code alone is enough** for this whole project, so skip this if your laptop is slow.

### B2.9 (Optional) Postman or Bruno

```powershell
winget install --id Postman.Postman -e
```
or Bruno (lightweight, no account needed): https://www.usebruno.com
We'll use one of these from Phase 2 to test login APIs. You can also skip it; I'll give `curl` commands too.

### B2.10 (Optional, later) Docker Desktop

Only if you have **16 GB RAM** and want it now. Otherwise wait until Phase 4/8.

1. Enable WSL 2 (PowerShell **as administrator**):
   ```powershell
   wsl --install
   ```
   Restart the laptop when asked.
2. Install Docker Desktop:
   ```powershell
   winget install --id Docker.DockerDesktop -e
   ```
3. Start Docker Desktop from the Start menu and wait until it says "Engine running".

✅ **Verify**
```powershell
docker --version
docker run --rm hello-world
```
Expected: "Hello from Docker!".

---

## B3. macOS notes

Install **Homebrew** first (https://brew.sh shows the one-line install command), then:

```bash
brew install git
brew install --cask temurin@21
brew install node          # or: brew install node@22 (LTS) and follow the printed PATH note
brew install python@3.12
brew install mysql@8.4
brew services start mysql@8.4
brew install --cask visual-studio-code mysqlworkbench
# optional
brew install --cask intellij-idea-ce docker
```

- Set a MySQL root password: `mysql_secure_installation` (follow prompts).
- If `mysql` isn't found after installing `mysql@8.4`, Homebrew prints an `echo 'export PATH=...' >> ~/.zshrc` line. Run it, then `source ~/.zshrc`.
- If `java -version` shows the wrong version: `export JAVA_HOME=$(/usr/libexec/java_home -v 21)` (add it to `~/.zshrc`).
- Use `python3` and `pip3` instead of `python`/`pip`.
- In VS Code, press Cmd+Shift+P → "Shell Command: Install 'code' command in PATH".

## B4. Linux (Ubuntu/Debian) notes

```bash
sudo apt update
sudo apt install -y git curl
sudo apt install -y openjdk-21-jdk
# Node LTS: use nvm (https://github.com/nvm-sh/nvm), then:
nvm install --lts
sudo apt install -y python3 python3-venv python3-pip
sudo apt install -y mysql-server
sudo systemctl enable --now mysql
sudo mysql_secure_installation
```
- On Ubuntu, `root` logs in with `sudo mysql` by default. In Step 2 we'll create a separate app user, so this is fine.
- VS Code: download the `.deb` from https://code.visualstudio.com and `sudo apt install ./code_*.deb`.
- If `openjdk-21-jdk` isn't available on an older Ubuntu, install Temurin 21 from https://adoptium.net/installation/linux/.

---

## B5. Create the project folder structure

We use a **monorepo**: one Git repository holding all parts. Choose a short path **without spaces** (spaces in paths cause Java/Node build issues on Windows).

### Windows (PowerShell)
```powershell
mkdir C:\dev
cd C:\dev
mkdir smart-krishi-karnataka
cd smart-krishi-karnataka
mkdir frontend, backend, ml-service, database, docs, infra
mkdir database\seed, database\sample-imports
mkdir docs\architecture, docs\research, docs\api
```

### macOS / Linux
```bash
mkdir -p ~/dev/smart-krishi-karnataka && cd ~/dev/smart-krishi-karnataka
mkdir -p frontend backend ml-service infra \
         database/seed database/sample-imports \
         docs/architecture docs/research docs/api
```

### What each folder is for

```
smart-krishi-karnataka/
├── frontend/              React + TypeScript + Tailwind app (Phase 1 Step 4)
├── backend/               Spring Boot API, security, Fair-Return Engine,
│                          Flyway DB migrations live inside here (Step 3)
├── ml-service/            Python FastAPI: forecasting, anomaly, matching (Step 5)
├── database/
│   ├── seed/              Reference data: crops, districts, APMC markets
│   └── sample-imports/    Example CSVs for price import (marked DEMO)
├── infra/                 docker-compose, OSRM setup, deployment files (later)
├── docs/
│   ├── architecture/      Diagrams and design notes
│   ├── research/          IEEE paper drafts, literature notes, evaluation plan
│   └── api/               API documentation
├── .gitignore
├── .env.example           Lists required settings, with NO real secrets
└── README.md
```

> **Why are DB migrations inside `backend/`?** We'll use **Flyway**, which runs SQL files from `backend/src/main/resources/db/migration` automatically when the backend starts. This gives you a versioned, repeatable schema (good practice and good for your report).

### Create the three starter files

Open the folder in VS Code:
```powershell
code .
```

In VS Code, create these files in the **top-level** `smart-krishi-karnataka` folder (right-click in the Explorer panel → New File).

**File: `smart-krishi-karnataka/.gitignore`**
```gitignore
# ---------- Secrets & local config ----------
.env
*.env
!.env.example
application-local.properties
application-local.yml

# ---------- OS / editor ----------
.DS_Store
Thumbs.db
.vscode/*
!.vscode/extensions.json
.idea/
*.iml

# ---------- Java / Spring Boot ----------
backend/target/
backend/build/
*.class
*.log
hs_err_pid*

# ---------- Node / React ----------
frontend/node_modules/
frontend/dist/
frontend/.vite/
npm-debug.log*

# ---------- Python ----------
ml-service/.venv/
ml-service/venv/
__pycache__/
*.pyc
.pytest_cache/
ml-service/models/*.pkl
ml-service/models/*.joblib

# ---------- Uploads (never commit user photos) ----------
uploads/
backend/uploads/
```

**File: `smart-krishi-karnataka/.env.example`**
```dotenv
# Copy this file to ".env" and fill in real values.
# NEVER commit the real .env file to GitHub.

# ----- Database (we create this user in Phase 1 Step 2) -----
DB_HOST=localhost
DB_PORT=3306
DB_NAME=smart_krishi
DB_USERNAME=smart_krishi_app
DB_PASSWORD=change_me

# ----- Security (generated in Phase 2) -----
JWT_SECRET=change_me_to_a_long_random_value

# ----- Services -----
ML_SERVICE_URL=http://localhost:8000
ROUTING_PROVIDER=osrm
OSRM_BASE_URL=https://router.project-osrm.org

# ----- Market data provider (configured in Phase 3) -----
MARKET_DATA_PROVIDER=csv
DATA_GOV_IN_API_KEY=
```

**File: `smart-krishi-karnataka/README.md`**
```markdown
# Smart Krishi – Karnataka

AI-assisted agricultural market intelligence, net-return-based market
recommendation and farmer–buyer–transport connectivity platform for Karnataka.

## Components
| Folder | Tech | Port |
|---|---|---|
| frontend | React + TypeScript + Tailwind | 5173 |
| backend | Java 21 + Spring Boot | 8080 |
| ml-service | Python + FastAPI | 8000 |
| database | MySQL 8 | 3306 |

## Status
Phase 1 – Step 1: development environment ready.

## Data disclaimer
Any record labelled DEMO is illustrative only and is not real market data.
Recommendations are estimates, not guarantees.
```

### First Git commit

Back in PowerShell (inside `C:\dev\smart-krishi-karnataka`):
```powershell
git init
git add .
git commit -m "Phase 1 Step 1: project structure, gitignore, env example, README"
git log --oneline
```
Expected: one line showing your commit message.

> Git does not track empty folders. That's fine; the folders will be filled in the next steps. (Optional: add an empty file named `.gitkeep` inside each empty folder if you want them in Git now.)

We'll connect this to GitHub in a later step; you don't need a GitHub account yet.

---

## B6. Final verification: run all of these together

Open a **new** PowerShell window and run:

```powershell
git --version
java -version
javac -version
node -v
npm -v
python --version
pip --version
mysql --version
code --version
```

Then:
```powershell
mysql -u root -p -e "SELECT VERSION();"
```

(macOS/Linux: same commands, but use `python3`/`pip3`; on Ubuntu use `sudo mysql -e "SELECT VERSION();"`.)

### ✅ Checklist: tick every line before Step 2

- [ ] `git --version` works, and `git config --global user.name` shows your name
- [ ] `java -version` and `javac -version` both show **21**
- [ ] `JAVA_HOME` points to the JDK 21 folder
- [ ] `node -v` shows an even-numbered LTS version; `npm -v` works
- [ ] `python --version` shows **3.11 or 3.12**
- [ ] `mysql -u root -p` logs in and shows version **8.x**
- [ ] VS Code opens with `code .` and has the Java, Spring Boot, Python, ESLint, Prettier and Tailwind extensions
- [ ] The folder `smart-krishi-karnataka` exists with `frontend`, `backend`, `ml-service`, `database`, `docs`, `infra`
- [ ] `git log --oneline` shows your first commit
- [ ] (Optional) `docker run --rm hello-world` works

## B7. What to send back

Reply in the thread with **either**:
- "**Step 1 done**" and paste the output of the B6 commands, **or**
- the **exact error message** (copy the text or a screenshot) and which step it happened on.

Also tell me:
1. Your OS (Windows 10 / 11, macOS, Ubuntu…)
2. Your laptop RAM (8 GB / 16 GB…). This decides whether we use Docker.
3. Which editor you chose (VS Code only, or VS Code + IntelliJ).

**Next: Phase 1, Step 2 — Create the MySQL database, a secure app user, and verify the connection.**
