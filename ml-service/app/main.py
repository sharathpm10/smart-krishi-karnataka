"""
Smart Krishi – Karnataka: ML service (Phase 1 stub).

Only the Spring Boot backend calls this service; the browser never calls it directly.
Phase 6 adds forecasting, anomaly detection, buyer matching and image assessment.

Run (from the ml-service folder, with the virtual environment active):
    uvicorn app.main:app --reload --port 8000
"""
from datetime import datetime, timezone

from fastapi import FastAPI

SERVICE_NAME = "smart-krishi-ml"
VERSION = "0.1.0"

app = FastAPI(title="Smart Krishi ML Service", version=VERSION)


@app.get("/health")
def health() -> dict:
    """Used by the backend's /api/health to check this service is reachable."""
    return {
        "status": "UP",
        "service": SERVICE_NAME,
        "version": VERSION,
        "models_loaded": [],  # no models yet: nothing is trained in Phase 1
        "timestamp": datetime.now(timezone.utc).isoformat(),
    }
