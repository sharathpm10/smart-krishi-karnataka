"""
Price anomaly detection with robust statistics (no training needed, easy to explain).

For each new price we ask two questions:
 1. Is it far from THIS market's own recent prices for this crop?
 2. Is it far from OTHER markets' prices for this crop on the same day?

"Far" uses the modified z-score of Iglewicz and Hoaglin (1993):
      z = 0.6745 x (x - median) / MAD,   MAD = median(|x_i - median|)
The median and MAD are not pulled around by a single wrong value (unlike mean and standard
deviation). |z| > 3.5 is their recommended cut-off for "possible outlier".
We also flag a day-to-day jump of more than 50% in the same market.

A flag means "please check this row", not "this is wrong": real prices do spike.
"""
from __future__ import annotations

import numpy as np

Z_LIMIT = 3.5
JUMP_LIMIT = 0.5
MIN_HISTORY = 5
MIN_PEERS = 3


def modified_z(value: float, sample: list[float]) -> float | None:
    arr = np.asarray(sample, dtype=float)
    med = float(np.median(arr))
    mad = float(np.median(np.abs(arr - med)))
    if mad == 0:
        # all equal: any different value is unusual, but we can't size it; use 1% of median
        mad = max(med * 0.01, 1.0)
    return 0.6745 * (value - med) / mad


def check(row: dict) -> dict:
    """row: {id, price, history:[float...] (same market, before this day, oldest first), peers:[float...]}"""
    reasons = []
    z_hist = z_peer = jump = None
    history = row.get("history") or []
    peers = row.get("peers") or []
    price = float(row["price"])
    if len(history) >= MIN_HISTORY:
        z_hist = modified_z(price, history[-30:])
        if abs(z_hist) > Z_LIMIT:
            reasons.append("FAR_FROM_MARKET_HISTORY")
        prev = float(history[-1])
        if prev > 0:
            jump = (price - prev) / prev
            if abs(jump) > JUMP_LIMIT:
                reasons.append("BIG_JUMP_FROM_PREVIOUS")
    if len(peers) >= MIN_PEERS:
        z_peer = modified_z(price, peers)
        if abs(z_peer) > Z_LIMIT:
            reasons.append("FAR_FROM_OTHER_MARKETS")
    return {
        "id": row["id"],
        "anomaly": bool(reasons),
        "reasons": reasons,
        "zHistory": None if z_hist is None else round(z_hist, 2),
        "zPeers": None if z_peer is None else round(z_peer, 2),
        "jumpPercent": None if jump is None else round(jump * 100, 1),
        "checked": z_hist is not None or z_peer is not None,
    }
