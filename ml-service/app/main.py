"""
Smart Krishi – Karnataka: ML service (Phase 6).

Only the Spring Boot backend calls this service; the browser never calls it directly.
The service keeps NO database of its own: the backend sends the price history with each request,
so the data shown to users and the data used by the models are always the same rows.

Run (from the ml-service folder, with the virtual environment active):
    uvicorn app.main:app --reload --port 8000
"""
from datetime import date, datetime, timezone

from fastapi import FastAPI
from pydantic import BaseModel, Field

from app import anomaly, forecast

SERVICE_NAME = "smart-krishi-ml"
VERSION = "0.6.0"

app = FastAPI(title="Smart Krishi ML Service", version=VERSION)


@app.get("/health")
def health() -> dict:
    """Used by the backend's /api/health to check this service is reachable."""
    return {
        "status": "UP",
        "service": SERVICE_NAME,
        "version": VERSION,
        # nothing is pre-trained: each request is fitted on the history it brings
        "models_loaded": ["forecast:" + "|".join(forecast.MODELS), "anomaly:modified-z"],
        "timestamp": datetime.now(timezone.utc).isoformat(),
    }


class PricePoint(BaseModel):
    date: date
    price: float = Field(gt=0)


class ForecastRequest(BaseModel):
    points: list[PricePoint] = Field(max_length=2000)
    horizon: int = Field(default=7, ge=1, le=forecast.MAX_HORIZON)
    today: date


@app.post("/forecast")
def make_forecast(req: ForecastRequest) -> dict:
    pts = [forecast.Point(p.date, p.price) for p in req.points]
    return forecast.forecast(pts, req.horizon, req.today)


class AnomalyRow(BaseModel):
    id: int
    price: float = Field(gt=0)
    history: list[float] = Field(default_factory=list, max_length=400)
    peers: list[float] = Field(default_factory=list, max_length=400)


class AnomalyRequest(BaseModel):
    rows: list[AnomalyRow] = Field(max_length=5000)


@app.post("/anomalies")
def find_anomalies(req: AnomalyRequest) -> dict:
    results = [anomaly.check(r.model_dump()) for r in req.rows]
    return {
        "zLimit": anomaly.Z_LIMIT,
        "jumpLimitPercent": anomaly.JUMP_LIMIT * 100,
        "results": results,
    }
