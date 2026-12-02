# Smart Krishi – Karnataka
## Phase 8: Docker deployment, documentation, project report and IEEE paper

**Before you start:** the automatic daily prices update is committed (you did this: commit `62f302d`).
**Time:** about 30 minutes for steps 1–3, plus the time to fill in the report and paper. Step 4 (Docker) is optional.

---

## 0. What is new

| What | Where |
|---|---|
| Docker files for every part, and one `docker-compose.yml` that starts everything | `backend/Dockerfile`, `ml-service/Dockerfile`, `frontend/Dockerfile`, `frontend/nginx.conf`, `docker-compose.yml` |
| Final documentation | `docs/api.md` (all 69 endpoints), `docs/architecture.md`, `docs/deployment.md`, `docs/testing.md`, `docs/user-manual.md` |
| **Project report** in your college (DSATM/VTU) format, 44 pages | `docs/report/SmartKrishi_Project_Report.docx` |
| **IEEE conference paper** in the template you gave, 4 pages | `docs/report/SmartKrishi_IEEE_Paper.docx` |
| Version 0.8.0 | `backend/pom.xml`, `application.yml` |

No Java, TypeScript or Python code changed in this phase, and there is no new database migration.

---

## 1. Copy the files

1. Close VS Code's running servers (press **Ctrl + C** in each terminal).
2. Extract `smart-krishi-karnataka-phase8.zip`.
3. Open the extracted `smart-krishi-karnataka` folder, select everything inside it, copy it, and paste it into `C:\dev\smart-krishi-karnataka`. Choose **Replace the files in the destination**.

Your `.env` is **not** in the zip, so your keys and passwords stay as they are.

---

## 2. Run the tests

In the VS Code terminal (cmd):
```
cd /d C:\dev\smart-krishi-karnataka\backend
mvnw.cmd test
```
At the end you should see a line like this (it may start with `[INFO]` or `[WARNING]`):
```
Tests run: 60, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

**Send me a screenshot of these last lines.** Last time the output you pasted was cut off before this line, so the report says the laptop result is still to be recorded.

---

## 3. Start the app as usual and check the version

Start the backend (`mvnw.cmd spring-boot:run` in `backend`), the ML service and the frontend as before. Open http://localhost:8080/api/health. It should show `"version":"0.8.0"`.

---

## 4. (Optional) Run everything with Docker

Your laptop has 8 GB RAM. Docker Desktop needs about 4 GB while it runs, so close Chrome tabs and other apps first. You do **not** need Docker for the demo; steps 1–3 are enough. Docker is how the project would be put on a server.

1. Install **Docker Desktop for Windows** from docker.com and start it. Accept the WSL 2 option if it asks. Restart if it asks.
2. Add a MySQL root password to `.env` **without showing it** on screen. In cmd:
   ```
   cd /d C:\dev\smart-krishi-karnataka
   findstr /b /c:"MYSQL_ROOT_PASSWORD=" .env >nul && echo FOUND || echo MISSING
   ```
   If it says **MISSING**, run this one line (it makes a random password and adds it on a new line):
   ```
   powershell -NoProfile -Command "Add-Content -Path .env -Value ([Environment]::NewLine + 'MYSQL_ROOT_PASSWORD=' + [guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N'))"
   ```
   If it says **FOUND** but you never set a value, open `.env` in VS Code and type a long password after `MYSQL_ROOT_PASSWORD=` yourself. Do not screenshot `.env`.
3. Start everything:
   ```
   docker compose up -d --build
   docker compose ps
   ```
   The first time takes 5–15 minutes. Wait until `mysql`, `ml` and `backend` say **healthy**.
4. Open **http://localhost:8088** and log in with your admin phone and password. Click **Hide** on the password box before any screenshot.
   The Docker database is separate from your laptop's MySQL, so it starts with no prices. Press **Import now** on the Price uploads page to fetch today's prices.
5. Stop it when you are done (your data is kept): `docker compose down`

If `docker compose up` fails, send me a screenshot of the last 20 lines of the error (not of `.env`).

---

## 5. Finish the project report

Open `docs\report\SmartKrishi_Project_Report.docx` in Word. Everything highlighted in **yellow** needs your details:

| Placeholder | What to type |
|---|---|
| `[Student Name 1–4]`, `[USN 1–4]` | Your team's names and USNs (cover, certificate, declaration, acknowledgement) |
| `[Guide Name]`, `[Designation]` | Your guide's name and designation, e.g. Assistant Professor |
| `[Coordinator names]` | Your project coordinators |
| `[Course code]` | Your PBL course code |
| `[III/IV]` | Your semester |
| `[verify URL]` in reference [15] | Open the Krishi Marata Vahini website and paste its real address |
| Annexure-1 publication line | Only fill it after the paper is actually accepted; otherwise delete the line |

Then remove the yellow highlight (select all → Text Highlight Color → No Color).

Also please:
- **Check the Contents, List of Figures and List of Tables page numbers** after you type your names. They were filled in automatically from my render; Word may move a few lines. Correct any number that changed.
- **Check every reference** by opening it (Google Scholar or the website). I have checked that they exist and describe them correctly to the best of my knowledge, but your guide will expect you to know them.
- **Do not add numbers that were not measured.** Every number in the report comes from a real test run or your real data.gov.in import, and DEMO results are labelled DEMO. Keep it that way.
- The report uses the logos from the template you sent. If your department has a different format for the year (2026-27) or for the certificate text, change it there.

## 6. Finish the IEEE paper

Open `docs\report\SmartKrishi_IEEE_Paper.docx`.
- Fill in the author blocks (names, emails, guide). IEEE allows up to 6 authors in this layout; there are 5 slots used (4 students + guide). Ask your guide whether they should be an author.
- The bottom of page 1 has a yellow line for the copyright notice. The conference gives you this line **after** acceptance; until then delete it.
- Check the conference's page limit and rules before submitting. Submit only with your guide's approval.

---

## 7. Save your work in git

```
cd /d C:\dev\smart-krishi-karnataka
git status
```
Check that **`.env` is NOT in the list**. Then:
```
git add .
git commit -m "Phase 8: Docker deployment, docs, project report and IEEE paper"
```

---

## 8. What to send me
1. The screenshot of the `Tests run: 60, Failures: 0` lines (step 2).
2. The health page showing 0.8.0 (step 3).
3. If you tried Docker: the `docker compose ps` output.
4. Any page of the report or paper where the layout looks wrong in Word.
