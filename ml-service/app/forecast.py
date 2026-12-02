"""
Price forecasting: small, explainable models chosen by a backtest on the crop's OWN history.

Why not a big model? Daily APMC price series for one crop in one market are short and full of
gaps. Simple models often beat complex ones on such data, and every step can be explained in a
viva. The service tries each candidate model on past data it has NOT seen ("rolling-origin
backtest"), keeps the one with the smallest average error, and reports that error honestly.

Candidate models (all work on the modal price, Rs per quintal):
  NAIVE          tomorrow = last observed price
  MOVING_AVERAGE tomorrow = mean of the last 7 observations
  LINEAR_TREND   straight line fitted (least squares) to the last 30 days, extended forward

The backtest checks predictions 1..horizon days ahead, so the reported error matches what the
user is shown. The range around the forecast comes from those backtest errors (10th..90th
percentile), so it widens automatically when the model has been wrong more often.
"""
from __future__ import annotations

from dataclasses import dataclass
from datetime import date, timedelta

import numpy as np

MIN_POINTS = 14          # fewer observations than this: we refuse to forecast
MAX_HORIZON = 14         # days ahead
MA_WINDOW = 7
TREND_WINDOW_DAYS = 30
BACKTEST_STEPS = 20      # how many past "pretend it's today" points are tested at most

MODELS = ("NAIVE", "MOVING_AVERAGE", "LINEAR_TREND")


@dataclass(frozen=True)
class Point:
    day: date
    price: float


def _predict(model: str, history: list[Point], target: date) -> float:
    prices = np.array([p.price for p in history], dtype=float)
    if model == "NAIVE":
        return float(prices[-1])
    if model == "MOVING_AVERAGE":
        return float(prices[-MA_WINDOW:].mean())
    if model == "LINEAR_TREND":
        last = history[-1].day
        recent = [p for p in history if (last - p.day).days < TREND_WINDOW_DAYS]
        if len(recent) < 3:
            return float(prices[-1])
        x = np.array([(p.day - last).days for p in recent], dtype=float)
        y = np.array([p.price for p in recent], dtype=float)
        slope, intercept = np.polyfit(x, y, 1)
        return float(intercept + slope * (target - last).days)
    raise ValueError(model)


def _backtest(model: str, points: list[Point], horizon: int) -> list[tuple[float, float]]:
    """(actual, predicted) pairs. From each past "origin" day we use ONLY the data up to that day,
    predict every observed price 1..horizon days later, and compare with what really happened."""
    pairs: list[tuple[float, float]] = []
    first_origin = max(MIN_POINTS // 2, len(points) - BACKTEST_STEPS - 1)
    for i in range(first_origin, len(points)):
        history = points[:i]
        origin = history[-1].day
        for target in points[i:]:
            gap = (target.day - origin).days
            if gap > horizon:
                break
            pairs.append((target.price, _predict(model, history, target.day)))
    return pairs


def forecast(points: list[Point], horizon: int, today: date) -> dict:
    points = sorted(points, key=lambda p: p.day)
    # one value per day (if a day has two rows, keep the mean)
    by_day: dict[date, list[float]] = {}
    for p in points:
        by_day.setdefault(p.day, []).append(p.price)
    points = [Point(d, float(np.mean(v))) for d, v in sorted(by_day.items())]

    if len(points) < MIN_POINTS:
        return {"ok": False, "reason": "NOT_ENOUGH_DATA", "pointsUsed": len(points), "minPoints": MIN_POINTS}

    horizon = max(1, min(horizon, MAX_HORIZON))
    scores = []
    for m in MODELS:
        pairs = _backtest(m, points, horizon)
        if not pairs:
            continue
        actual = np.array([a for a, _ in pairs])
        pred = np.array([p for _, p in pairs])
        errors = actual - pred
        mae = float(np.mean(np.abs(errors)))
        mape = float(np.mean(np.abs(errors) / np.maximum(actual, 1.0)) * 100)
        scores.append({"model": m, "mae": round(mae, 1), "mape": round(mape, 1), "tested": len(pairs), "_errors": errors})
    if not scores:
        return {"ok": False, "reason": "NOT_ENOUGH_DATA", "pointsUsed": len(points), "minPoints": MIN_POINTS}
    best = min(scores, key=lambda s: (s["mae"], MODELS.index(s["model"])))
    low_q, high_q = np.percentile(best["_errors"], [10, 90])

    last_day = points[-1].day
    start = max(today, last_day) + timedelta(days=1)
    out = []
    for k in range(horizon):
        d = start + timedelta(days=k)
        value = max(0.0, _predict(best["model"], points, d))
        out.append({
            "date": d.isoformat(),
            "price": round(value),
            "low": round(max(0.0, value + float(low_q))),
            "high": round(max(0.0, value + float(high_q))),
        })
    return {
        "ok": True,
        "model": best["model"],
        "pointsUsed": len(points),
        "lastObserved": {"date": last_day.isoformat(), "price": round(points[-1].price)},
        "daysSinceLastObservation": (today - last_day).days,
        "backtest": [{k: v for k, v in s.items() if k != "_errors"} for s in scores],
        "forecast": out,
    }
