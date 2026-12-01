# Smart Krishi – Karnataka
## Phase 2: Registration, login, four roles and their dashboards

**Before you start:** Phase 1 works on your laptop. The backend, frontend and MySQL are connected, and you made your first Git commit.
**Time:** about 30–45 minutes.

---

## 0. What Phase 2 adds

| Feature | How it works | Where in the code |
|---|---|---|
| **Registration** for Farmer, Buyer/Trader and Transport provider | Choose a role, fill the form, and the account is created. Farmers are active at once. Buyers and transporters wait for admin verification. | `RegisterPage.tsx` → `POST /api/auth/register` → `AuthService.register` |
| **Login with mobile number + password** | The backend checks the password and returns a signed **JWT** (login token), valid for 2 hours. | `LoginPage.tsx` → `POST /api/auth/login` → `AuthService.login`, `JwtService` |
| **Password safety** | Passwords are stored only as **BCrypt hashes** (cost 12), never in plain text. | `SecurityConfig.passwordEncoder()` |
| **Role-based access** | `/api/farmer/**` only for FARMER, `/api/buyer/**` only for BUYER, `/api/transport/**` only for TRANSPORTER, `/api/admin/**` only for ADMIN. Each user sees **only their own** profile. | `SecurityConfig.securityFilterChain()`, `ProfileController` |
| **Four separate dashboards** | `/farmer`, `/buyer`, `/transport`, `/admin`. Opening another role's page redirects you to your own. | `pages/dashboards/*`, `auth/RequireRole.tsx` |
| **Admin verification** | The admin sees pending buyers and transporters and can Verify, Reject, Suspend or Re-activate them. | `AdminDashboard.tsx` → `AdminController` |
| **First admin from `.env`** | No default admin password exists in the code. The first admin is created from `ADMIN_PHONE` + `ADMIN_PASSWORD`. Nobody can register as admin. | `AdminBootstrap.java` |
| **Brute-force protection** | 5 wrong passwords for one phone number block that number for 15 minutes. | `LoginAttemptService.java` |
| **Audit log** | Registration, login success and failure, and admin actions are recorded with time and IP. Failed logins store a masked phone like `98xxxxxx10`. | `AuditService.java`, table `audit_logs` |
| **Complete Kannada/English** | Every button, label, message and **error message** is translated. Kannada is the default, and the choice is remembered. | `src/i18n/locales/kn.json`, `en.json` |

**Honest scope:** the dashboard cards like "Today's market prices" and "Net-return calculator" are clearly labelled **"Coming in Phase 3/4/5/7"**. They are placeholders, not working features yet.

### How login works (good for your viva)
```
 Browser                      Spring Boot                         MySQL
   │ POST /api/auth/login         │                                  │
   │ {phone, password} ─────────► │ find user by phone ────────────► │
   │                              │ BCrypt.matches(password, hash)   │
   │                              │ create JWT {sub: id, role, exp}  │
   │ ◄──────── {token, user} ──── │ signed with JWT_SECRET           │
   │ saves token                  │                                  │
   │                              │                                  │
   │ GET /api/farmer/profile      │                                  │
   │ Authorization: Bearer <JWT>► │ verify signature + expiry        │
   │                              │ role == FARMER ? else 403        │
   │ ◄──────── profile JSON ───── │ load ONLY this user's row ─────► │
```
The JWT is **signed, not encrypted**. Anyone can read what's inside, but nobody can change it without `JWT_SECRET`. That's why it holds only the user id, role and name, never the password or phone.

---

## 1. Update your project files

You have Phase 1 in `C:\dev\smart-krishi-karnataka`. Phase 2 **replaces** the `backend\src` and `frontend\src` folders and some config files. Your `.env` file and your Git history are kept.

1. Download **`smart-krishi-karnataka-phase2.zip`** and extract it to `C:\dev\tmp` (right-click → Extract All → type `C:\dev\tmp`).
2. In a terminal (Command Prompt), run these one at a time:
   ```
   cd /d C:\dev\smart-krishi-karnataka
   rmdir /s /q backend\src
   rmdir /s /q frontend\src
   xcopy /e /y /i C:\dev\tmp\smart-krishi-karnataka C:\dev\smart-krishi-karnataka
   rmdir /s /q C:\dev\tmp
   ```
   - The two `rmdir` lines remove old source files that Phase 2 deleted or renamed, so they can't cause conflicts. Everything is in Git, so nothing is lost.
   - `xcopy` copies the new files over. It does **not** touch your `.env`, because the zip doesn't contain one.
3. Check what changed (optional, but a good habit):
   ```
   git status
   ```
   You'll see many modified (`M`) and new (`??`) files. **`.env` must not appear.**

---

## 2. Add the new security settings to `.env`

Open it:
```
notepad C:\dev\smart-krishi-karnataka\.env
```
Add these lines at the end. Keep your existing DB lines.
```
# ----- Security (Phase 2) -----
JWT_SECRET=PASTE_THE_GENERATED_SECRET_HERE
JWT_EXPIRY_MINUTES=120
ADMIN_PHONE=9xxxxxxxxx
ADMIN_NAME=Project Admin
ADMIN_PASSWORD=ChooseAStrongOne2026
```

**2a. Generate `JWT_SECRET`.** Run this in a terminal. It prints a random 64-character secret using Windows' secure random generator:
```
powershell -Command "$b=New-Object byte[] 48; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)"
```
Copy the printed line and paste it after `JWT_SECRET=` with no spaces. **Never share it or commit it.** If someone had it, they could create fake login tokens.

**2b. Choose the admin account:**
- `ADMIN_PHONE`: a real-looking 10-digit number starting with 6–9. Use a number you will **not** register as a farmer, buyer or transporter (each phone can have only one account).
- `ADMIN_PASSWORD`: at least 10 characters. Write it down safely.

Save and close Notepad.

> If `JWT_SECRET` is missing or too short, the backend **refuses to start** and the error says so. This is deliberate: it stops you running with an insecure setup.

---

## 3. Backend: run the tests, then start it (Terminal 1)

Stop the old backend first if it's running (Ctrl + C in its terminal).
```
cd /d C:\dev\smart-krishi-karnataka\backend
mvnw.cmd test
```
The first run downloads the new security libraries (1–3 minutes).

✅ **Expected:**
```
Tests run: 4, Failures: 0, Errors: 0, Skipped: 0 -- in com.smartkrishi.ApiIntegrationTest
Tests run: 13, Failures: 0, Errors: 0, Skipped: 0 -- in com.smartkrishi.AuthAndRolesIntegrationTest
BUILD SUCCESS
```
The 13 new tests prove, among other things, that:
- passwords are stored as hashes (`$2a$...`), never as plain text
- a wrong password and an unknown phone give the **same** error, so attackers can't discover registered numbers
- 5 wrong passwords block the phone
- a farmer gets **403 Forbidden** on buyer and admin APIs
- nobody can register as ADMIN
- an admin can verify a buyer, and that action is written to the audit log
- a suspended user can't log in

Then start it:
```
mvnw.cmd spring-boot:run
```
✅ **Expected** in the log:
```
Migrating schema `smart_krishi` to version "2 - users profiles audit"
Successfully applied 1 migration to schema `smart_krishi`, now at version v2
Started SmartKrishiApplication in X seconds
Admin account created for phone ending NN.
```
Flyway added 5 new tables automatically: `users`, `farmer_profiles`, `buyer_profiles`, `transport_profiles` and `audit_logs`. You didn't write any SQL by hand.

---

## 4. Frontend: install the new packages and start (Terminal 2)

Stop the old `npm run dev` (Ctrl + C), then:
```
cd /d C:\dev\smart-krishi-karnataka\frontend
npm install
npm run dev
```
`npm install` adds three new packages: `react-router` (pages), `i18next` + `react-i18next` (translations).

Open **http://localhost:5173**. Compare with the screenshots in `docs/guides/phase2-screens/`. They were taken from this exact code running against MySQL.

---

## 5. Test every role (15 minutes): do these in order

### 5.1 Farmer (in Kannada)
1. Click **ಉಚಿತ ಖಾತೆ ತೆರೆಯಿರಿ** (Create a free account) → **ರೈತ** (Farmer).
2. Click **ಖಾತೆ ತೆರೆಯಿರಿ** with an empty form. Red messages in **Kannada** appear under each field (screenshot `02`).
3. Fill it in: name, a 10-digit phone, password `Krishi2026`, district, village. Submit.
4. ✅ You land on **/farmer** with "ನಮಸ್ಕಾರ, …", status **ಸಕ್ರಿಯ** (Active), and the Phase 3–7 cards (screenshot `03`).

### 5.2 Buyer and Transport provider
1. Click **ಲಾಗ್ ಔಟ್**, then register a **Buyer** with a *different* phone. GST is optional, but if you type one it must look like `29ABCDE1234F1Z5`.
2. ✅ The dashboard shows a yellow **"Verification pending"** box.
3. Log out, then register a **Transport provider** (licence like `KA05 20210012345`). It's also pending (screenshot `07`, mobile view).

### 5.3 Admin
1. Log out, then log in with your `ADMIN_PHONE` and `ADMIN_PASSWORD`.
2. ✅ **/admin** shows user counts, **2 waiting for verification**, and the audit log (screenshot `05`).
3. Click **Verify** on the buyer. ✅ "Status updated." The row disappears from *Pending*, and a `USER_STATUS_CHANGED` line appears in the audit log.
4. Log out, then log in as the buyer. ✅ The status is now **Active** (screenshot `06`).

### 5.4 Security checks (try to break it)
| Try this | Expected result |
|---|---|
| Log in with a wrong password | "Mobile number or password is incorrect." (screenshot `04`) |
| Wrong password **5 times** for the same phone | "Too many wrong attempts. Please wait 15 minutes…" The correct password is also refused for 15 minutes (or until you restart the backend). |
| While logged in as the farmer, type `http://localhost:5173/admin` in the address bar | You're sent back to `/farmer` |
| Logged out, open `http://localhost:8080/api/auth/me` in the browser | `{"code":"UNAUTHORIZED",...}` with HTTP 401 |
| Admin → **All** → **Suspend** the farmer, then try to log in as the farmer | "This account is suspended. Please contact the admin." |
| Look at the `users` table | Passwords appear only as `$2a$12$...` hashes |

To see the tables:
```
mysql -u smart_krishi_app -p smart_krishi -e "SELECT id, full_name, role, status, LEFT(password_hash, 7) AS hash_start FROM users; SELECT action, user_id, details, created_at FROM audit_logs ORDER BY id DESC LIMIT 10;"
```

---

## 6. Save your work
```
cd /d C:\dev\smart-krishi-karnataka
git status
git add .
git commit -m "Phase 2: registration, JWT login, roles, admin verification, Kannada/English"
git log --oneline
```
Again, **`.env` must not be listed** in `git status`.

---

## 7. Troubleshooting

| Problem | Fix |
|---|---|
| Backend stops with `JWT_SECRET is missing or shorter than 32 characters` | Section 2a: paste the generated secret into `.env`, then save. Check the line starts exactly with `JWT_SECRET=`. |
| No "Admin account created" line, and the admin can't log in | Check `ADMIN_PHONE` is 10 digits starting with 6–9 and `ADMIN_PASSWORD` has at least 10 characters. The log prints a warning explaining which one is wrong. If that phone was already registered as a farmer, use a different number. |
| `Validate failed: Migrations have failed validation` | You edited `V1__create_districts.sql`. Restore it with `git checkout backend/src/main/resources/db/migration/V1__create_districts.sql`. |
| Frontend: `Failed to resolve import "react-router"` | You skipped `npm install`. Stop Vite, run `npm install`, then `npm run dev`. |
| Frontend shows old Phase 1 page | Hard refresh with **Ctrl + F5**. Make sure `frontend\src` was replaced (Section 1). |
| "Too many wrong attempts" while testing | Wait 15 minutes or restart the backend (the counter is kept in memory). |
| Logged out unexpectedly after 2 hours | Expected: tokens expire after `JWT_EXPIRY_MINUTES`. Log in again. |
| Changed the admin password in `.env` but the old one still works | `.env` is used **only to create** the first admin. It never changes an existing account. Password change comes in a later phase. |

---

## 8. Security notes for your report (honest limitations)

- **Token storage:** the frontend keeps the JWT in `localStorage` so a page refresh doesn't log you out. Any script running on the page could read it, so the app uses no third-party scripts, and React escapes all text. A stronger option for production is an `HttpOnly` cookie with CSRF protection (planned for Phase 8).
- **Login blocking** is kept in memory and resets when the backend restarts. With several servers it would move to a shared store such as Redis.
- **Suspension** takes effect at the next login or page load. An already-issued token stays valid until it expires (at most 2 hours). Shorter expiry or a token deny-list are possible improvements.
- **Verification** is manual: the admin checks documents outside the app. GST and licence numbers are checked only for **format**, not against government databases. No official verification API is connected.
- **No OTP / SMS** yet. Phone numbers aren't proven to belong to the user. An SMS OTP provider needs a paid account and API key, so it's left as future work.

**Next: Phase 3.** The crop and variety database, Karnataka APMC markets, daily market-price records with source and timestamp, CSV import by the admin, price history, and clear **DEMO** labels until a verified data source is connected.
