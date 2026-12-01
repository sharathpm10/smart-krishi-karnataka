# Smart Krishi – Karnataka
## Phase 1, Step 2: Check your tools, then create the MySQL database

**Your laptop:** Windows 11, 8 GB RAM, RTX 3050.
**Time needed:** about 30 minutes.

---

## Part 1: Check the tools you already have (5 minutes)

You already have VS Code, a JDK, Python and SQL installed. Each part of the project needs a particular version, so check them first. Open a **new PowerShell** window and run:

```powershell
git --version
java -version
javac -version
node -v
npm -v
python --version
mysql --version
code --version
```

Compare what you see with this table:

| Command | You need | If it doesn't match |
|---|---|---|
| `java -version` / `javac -version` | **21** (17 also works) | If it says 8 or 11, install JDK 21 (guide 00, section B2.3). If `javac` is "not recognized", you only have a JRE, so install the JDK. |
| `python --version` | **3.11, 3.12 or 3.13** | 3.14 or newer: install 3.12 alongside it (guide 00, B2.5). We'll pick 3.12 using `py -3.12` later. |
| `mysql --version` | **MySQL 8.x** | See the "SQL" note below. |
| `node -v` | an even-numbered LTS, **v20 or newer** | "not recognized" or older: guide 00, B2.4 |
| `git --version` | any recent version | "not recognized": guide 00, B2.2 |

### Important: which "SQL" do you have?
"SQL" can mean different products. This project uses **MySQL**.
- If `mysql --version` prints `mysql  Ver 8.x...`, you're fine.
- If it says **"not recognized"**, open the Start menu and search for "MySQL":
  - If **MySQL Workbench** or a **MySQL 8.x Command Line Client** appears, MySQL is installed but not on your PATH. Follow guide 00, section B2.6, "Add MySQL's command-line tool to PATH".
  - If you only find **SQL Server Management Studio** or **Microsoft SQL Server**, that's a different database. Install MySQL 8.4 (guide 00, B2.6). Both can be installed at the same time.

Also check that the MySQL service is running: press **Win + R**, type `services.msc`, find **MySQL84** or **MySQL80**, and make sure its status is **Running**.

### Decision: no Docker for now
8 GB of RAM is enough for this project, but Docker Desktop would use 2–4 GB of it by itself. We'll **run MySQL, the backend, the frontend and the ML service directly on Windows**, which is lighter and easier to debug. Docker is optional and we can return to it at deployment (Phase 8). The RTX 3050 isn't needed for anything here. Our ML models (regression, Random Forest) train quickly on the CPU.

**Memory tip while developing:** close Chrome tabs you don't need. Later we'll run the backend, frontend and ML service together, and with 8 GB, a browser with many tabs makes everything slow.

---

## Part 2: Create the database and an app user

### What we're doing and why
- **Database `smart_krishi`**: one database holding all our tables.
- **Character set `utf8mb4`**: needed so **Kannada text** (ಟೊಮೇಟೊ, ಮಾರುಕಟ್ಟೆ) is stored correctly. With the wrong character set, Kannada shows up as `????`.
- **A separate user `smart_krishi_app`**: the backend should **never** use `root`. This user can only touch the `smart_krishi` database. This is the *principle of least privilege*, a good point for your report and viva.
- **Database `smart_krishi_test`**: an empty copy for automated tests in later phases, so tests never damage your real data.

### Step 2.1: Make a strong password for the app user
In PowerShell:
```powershell
-join ((48..57) + (65..90) + (97..122) | Get-Random -Count 24 | ForEach-Object {[char]$_})
```
This prints a random 24-character password made only of letters and numbers. **Copy it into a notes file somewhere safe.** You'll paste it twice below.

### Step 2.2: Save the setup script in the project
In VS Code, open `C:\dev\smart-krishi-karnataka`. Create the folder `database\setup`, then in it create the file:

**File: `smart-krishi-karnataka/database/setup/01_create_database.sql`**
```sql
-- =====================================================================
-- Smart Krishi – Karnataka
-- Phase 1 Step 2: create databases and the application user
-- Run as the MySQL root user. Safe to run more than once.
--
-- The password below is a PLACEHOLDER. Do NOT commit a real password.
-- Replace CHANGE_ME only in the MySQL prompt or a local copy you
-- never commit.
-- =====================================================================

-- 1. Main database. utf8mb4 is needed to store Kannada correctly.
CREATE DATABASE IF NOT EXISTS smart_krishi
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

-- 2. Separate database for automated tests (used from Phase 2 on).
CREATE DATABASE IF NOT EXISTS smart_krishi_test
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

-- 3. Application user. It can only log in from this laptop (localhost).
CREATE USER IF NOT EXISTS 'smart_krishi_app'@'localhost'
  IDENTIFIED BY 'CHANGE_ME';

-- 4. Least privilege: only what the app and Flyway migrations need,
--    and only on our two databases. No GRANT OPTION, no global rights.
GRANT SELECT, INSERT, UPDATE, DELETE,
      CREATE, ALTER, DROP, INDEX, REFERENCES
  ON smart_krishi.* TO 'smart_krishi_app'@'localhost';

GRANT SELECT, INSERT, UPDATE, DELETE,
      CREATE, ALTER, DROP, INDEX, REFERENCES
  ON smart_krishi_test.* TO 'smart_krishi_app'@'localhost';

-- 5. Show the result.
SHOW DATABASES LIKE 'smart_krishi%';
SHOW GRANTS FOR 'smart_krishi_app'@'localhost';
```

> Spring Boot's **Flyway** tool will create all the tables (users, crops, markets, prices and the rest) in Step 3 and Phase 3. That's why we only create empty databases here. Writing tables by hand would make the schema hard to repeat on another laptop or server.

### Step 2.3: Run it
Log in to MySQL as root:
```powershell
mysql -u root -p
```
Enter your root password. You'll see the `mysql>` prompt.

Now paste the following lines **one block at a time**, with **your password from Step 2.1** in place of `CHANGE_ME`. (Because we type the password into the prompt, the file saved in Git keeps only the placeholder.)

```sql
CREATE DATABASE IF NOT EXISTS smart_krishi CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS smart_krishi_test CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS 'smart_krishi_app'@'localhost' IDENTIFIED BY 'PASTE_YOUR_PASSWORD_HERE';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, DROP, INDEX, REFERENCES ON smart_krishi.* TO 'smart_krishi_app'@'localhost';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, DROP, INDEX, REFERENCES ON smart_krishi_test.* TO 'smart_krishi_app'@'localhost';
SHOW DATABASES LIKE 'smart_krishi%';
SHOW GRANTS FOR 'smart_krishi_app'@'localhost';
exit
```

**Expected:** each line says `Query OK`. `SHOW DATABASES` lists `smart_krishi` and `smart_krishi_test`. `SHOW GRANTS` lists `USAGE ON *.*` plus the two `GRANT SELECT, INSERT, ...` lines.

**Common problems**
| Error | Fix |
|---|---|
| `ERROR 1045 Access denied for user 'root'` | Wrong root password. If you've forgotten it, tell me and I'll walk you through resetting it. |
| `ERROR 2003 Can't connect to MySQL server` | The MySQL service is stopped. Start it in `services.msc`. |
| `ERROR 1819 Your password does not satisfy the current policy` | Your MySQL has a password-strength plugin. Add a symbol, e.g. put `#9` at the end of the password, and use the same password everywhere. |
| `Unknown collation 'utf8mb4_0900_ai_ci'` | You have MySQL 5.7, which is too old. Install MySQL 8.4. |
| You made a typo in the password | Run `ALTER USER 'smart_krishi_app'@'localhost' IDENTIFIED BY 'new_password';` as root. |

### Step 2.4: Test the app user and Kannada support
Log in as the **app user** (not root):
```powershell
mysql -u smart_krishi_app -p smart_krishi
```
Enter the app user's password. Then run:

```sql
-- Should be utf8mb4 / utf8mb4_0900_ai_ci
SELECT @@character_set_database, @@collation_database;

-- Temporary table to test Kannada storage
CREATE TABLE kannada_test (id INT PRIMARY KEY, name_kn VARCHAR(100));
INSERT INTO kannada_test VALUES (1, 'ಟೊಮೇಟೊ'), (2, 'ಮಾರುಕಟ್ಟೆ');
SELECT id, name_kn, CHAR_LENGTH(name_kn) AS chars FROM kannada_test;
DROP TABLE kannada_test;

-- The app user must NOT be able to see other databases:
SHOW DATABASES;
exit
```

**Expected:**
- `utf8mb4` and `utf8mb4_0900_ai_ci`.
- `chars` is **6** for ಟೊಮೇಟೊ and **9** for ಮಾರುಕಟ್ಟೆ. These numbers prove the Kannada was stored correctly, even if your terminal shows the letters oddly.
- `SHOW DATABASES` shows only `information_schema`, `performance_schema`, `smart_krishi` and `smart_krishi_test`. It does **not** show `mysql` or `sys`.

> **Kannada looks like boxes or `?` in PowerShell?** That's usually the terminal font, not the database. Check the `chars` numbers above. If they're 6 and 9, the data is correct. You can also see the text properly in MySQL Workbench (optional, Step 2.5).
> If `chars` shows larger numbers, or the text is saved as `????`, run `chcp 65001` in PowerShell, start `mysql` with `--default-character-set=utf8mb4`, and try again.

### Step 2.5 (optional): Connect with MySQL Workbench
1. Open **MySQL Workbench** → click **+** next to *MySQL Connections*.
2. Connection name: `Smart Krishi (app user)`. Hostname `127.0.0.1`, Port `3306`, Username `smart_krishi_app`, Default Schema `smart_krishi`.
3. **Test Connection** → enter the password → it should say "Successfully made the MySQL connection".

From Step 3 onwards you can use Workbench to watch the tables Flyway creates.

### Step 2.6: Save the password in your local `.env` file (never in Git)
In PowerShell, in the project folder:
```powershell
cd C:\dev\smart-krishi-karnataka
Copy-Item .env.example .env
notepad .env
```
Change the line `DB_PASSWORD=change_me` to `DB_PASSWORD=<your app user password>`. Save and close.

Make sure Git is ignoring it:
```powershell
git status
git check-ignore -v .env
```
`git status` must **not** list `.env`. `git check-ignore` should print a line mentioning `.gitignore` and `.env`. If `.env` *does* show up in `git status`, stop and tell me. Don't commit it.

### Step 2.7: Commit
```powershell
git add database/setup/01_create_database.sql
git commit -m "Phase 1 Step 2: database setup script (utf8mb4, least-privilege app user)"
git log --oneline
```
You should see two commits.

---

## ✅ Step 2 checklist

- [ ] Version check: Java 17 or 21 (`javac` works), Python 3.11–3.13, **MySQL 8.x**, Node 20+, Git
- [ ] `smart_krishi` and `smart_krishi_test` databases exist
- [ ] You can log in with `mysql -u smart_krishi_app -p smart_krishi`
- [ ] Character set is `utf8mb4`, and the Kannada test gave chars = 6 and 9
- [ ] The app user's `SHOW DATABASES` doesn't list `mysql`
- [ ] `.env` contains the real password and `git status` does **not** list it
- [ ] Second Git commit done

## What to send back
Paste the output of the Part 1 version commands. Then say **"Step 2 done"**, or send the exact error and which sub-step it came from (e.g. "2.3"). **Never paste your passwords in the chat.**

**Next: Phase 1, Step 3. Generate the Spring Boot backend, connect it to this database with Flyway, and see a `/api/health` endpoint answer in your browser.**
