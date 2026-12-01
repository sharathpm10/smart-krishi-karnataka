# Smart Krishi – Karnataka

AI-assisted agricultural market intelligence, net-return-based market
recommendation and farmer–buyer–transport connectivity platform for Karnataka.

> **Status: Phase 1 starter.** All parts are connected (React → Spring Boot → MySQL,
> plus an optional Python ML service). There is no login, market data or
> recommendation engine yet. Those come in Phases 2–6.

## Components
| Folder | Technology | Port | Start command (Windows) |
|---|---|---|---|
| `backend/` | Java 21, Spring Boot 4, Flyway | 8080 | `.\mvnw.cmd spring-boot:run` |
| `frontend/` | React 19, TypeScript, Tailwind CSS 4, Vite | 5173 | `npm install` then `npm run dev` |
| `ml-service/` | Python, FastAPI | 8000 | `.\.venv\Scripts\activate` then `uvicorn app.main:app --reload --port 8000` |
| MySQL 8 | database `smart_krishi` | 3306 | runs as a Windows service |

Step-by-step instructions: **`docs/guides/02-phase1-connect-frontend-backend.md`**.

## API so far
| Method | URL | What it returns |
|---|---|---|
| GET | `/api/health` | Backend, database and ML service status |
| GET | `/api/districts` | Karnataka districts (English + Kannada) from MySQL |

## Tests
- Backend: `cd backend` → `.\mvnw.cmd test` (uses an in-memory database, MySQL not needed)
- Frontend: `cd frontend` → `npm run build`
- ML service: `cd ml-service` → `python -m pytest`

## Data disclaimer
Any record labelled DEMO is illustrative only and is not real market data.
Recommendations will be estimates, never guarantees.
