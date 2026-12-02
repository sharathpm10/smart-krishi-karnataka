# Deployment with Docker

The whole platform (MySQL, ML service, backend, web app) starts with one command.
Tested: all four containers healthy, database migrated to v7, login and admin pages working,
no browser console errors with the web server's Content-Security-Policy.

## 1. What runs

| Container | Image | Port on your computer |
|---|---|---|
| `mysql` | mysql:8.4, data in the `mysql-data` volume | none (only the backend can reach it) |
| `ml` | built from `ml-service/Dockerfile` (python:3.12-slim) | none |
| `backend` | built from `backend/Dockerfile` (Maven build → Java 21 runtime, non-root) | none |
| `web` | built from `frontend/Dockerfile` (Node build → nginx) | **8088** → http://localhost:8088 |

nginx serves the React app and forwards `/api` to the backend, so the browser talks to one address.

## 2. One-time setup

1. Install **Docker Desktop** for Windows and start it (WSL 2 backend). It needs about 4 GB of free RAM while running.
2. In `.env` (never commit it), make sure these are set: `DB_PASSWORD`, `JWT_SECRET`, `ADMIN_PHONE`, `ADMIN_PASSWORD`, and the new `MYSQL_ROOT_PASSWORD` (any long password). `DATA_GOV_IN_API_KEY` is optional.

## 3. Start, stop, update

```
cd /d C:\dev\smart-krishi-karnataka
docker compose up -d --build      # first time: 5–15 minutes (downloads and builds)
docker compose ps                 # all should be "running" / "healthy"
docker compose logs -f backend    # watch the backend (Ctrl + C to stop watching)
docker compose down               # stop (data is kept)
```
Open **http://localhost:8088**. The Docker database is **separate** from your laptop's MySQL, so it starts empty: the admin account is created from `.env`, and prices come from the automatic import or an upload.

## 4. Putting it on a real server (outline)

On a Linux VM with Docker: copy the project (without `.env`), create `.env` on the server, run `docker compose up -d --build`, and put a reverse proxy with HTTPS in front of port 8088 (for example Caddy: `example.org { reverse_proxy localhost:8088 }` gets a free certificate automatically). Set `CORS_ALLOWED_ORIGINS` to the public address. Back up the `mysql-data` volume regularly (`docker compose exec mysql mysqldump ...`). This server setup was **not** tested in this project.

## 5. Limits

- No HTTPS on localhost; use a reverse proxy with a certificate for any public use.
- One instance of each container; no load balancing. Login limits are kept in memory and reset on restart.
- The automatic price import only runs while the backend container is running.
