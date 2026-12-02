from datetime import date, timedelta

from fastapi.testclient import TestClient

from app import forecast
from app.main import app

client = TestClient(app)
TODAY = date(2026, 12, 1)


def series(values, start=TODAY - timedelta(days=40)):
    return [{"date": (start + timedelta(days=i)).isoformat(), "price": v} for i, v in enumerate(values)]


def test_refuses_with_too_little_data():
    body = client.post("/forecast", json={"points": series([2000] * 5), "horizon": 7, "today": TODAY.isoformat()}).json()
    assert body["ok"] is False
    assert body["reason"] == "NOT_ENOUGH_DATA"


def test_flat_prices_forecast_the_same_price():
    body = client.post("/forecast", json={"points": series([2000] * 30), "horizon": 7, "today": TODAY.isoformat()}).json()
    assert body["ok"] is True
    assert len(body["forecast"]) == 7
    assert all(f["price"] == 2000 for f in body["forecast"])


def test_clear_trend_picks_linear_trend_and_continues_it():
    # +10 Rs per day, exactly
    values = [1000 + 10 * i for i in range(35)]
    pts = [forecast.Point(TODAY - timedelta(days=34 - i), v) for i, v in enumerate(values)]
    out = forecast.forecast(pts, 3, TODAY)
    assert out["model"] == "LINEAR_TREND"
    assert [f["price"] for f in out["forecast"]] == [1350, 1360, 1370]
    trend = next(s for s in out["backtest"] if s["model"] == "LINEAR_TREND")
    assert trend["mae"] < 1


def test_range_contains_forecast_and_horizon_is_capped():
    import random
    random.seed(1)
    values = [2000 + random.randint(-150, 150) for _ in range(40)]
    body = client.post("/forecast", json={"points": series(values), "horizon": 14, "today": TODAY.isoformat()}).json()
    for f in body["forecast"]:
        assert f["low"] <= f["price"] <= f["high"]
    assert client.post("/forecast", json={"points": series(values), "horizon": 30, "today": TODAY.isoformat()}).status_code == 422
