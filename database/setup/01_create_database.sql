-- =====================================================================
-- Smart Krishi – Karnataka
-- Phase 1 Step 2: create databases and the application user.
-- Run as the MySQL root user. Safe to run more than once.
--
-- CHANGE_ME is a PLACEHOLDER. Type your real password only at the mysql>
-- prompt (see docs/guides/01-phase1-step2-database.md). Never commit it.
-- Tables are NOT created here: Flyway creates them when the backend starts.
-- =====================================================================
CREATE DATABASE IF NOT EXISTS smart_krishi
  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE DATABASE IF NOT EXISTS smart_krishi_test
  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE USER IF NOT EXISTS 'smart_krishi_app'@'localhost' IDENTIFIED BY 'CHANGE_ME';

GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, DROP, INDEX, REFERENCES
  ON smart_krishi.* TO 'smart_krishi_app'@'localhost';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, DROP, INDEX, REFERENCES
  ON smart_krishi_test.* TO 'smart_krishi_app'@'localhost';

SHOW DATABASES LIKE 'smart_krishi%';
SHOW GRANTS FOR 'smart_krishi_app'@'localhost';
