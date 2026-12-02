from fastapi.testclient import TestClient

from app.anomaly import modified_z
from app.main import app

client = TestClient(app)


def test_modified_z_by_hand():
    # median 10, deviations 0,1,1,2,2 -> MAD 1 ; z(20) = 0.6745 * 10 / 1
    assert round(modified_z(20, [8, 9, 10, 11, 12]), 3) == 6.745


def test_normal_price_is_not_flagged_and_spike_is():
    hist = [2000, 2050, 1980, 2020, 2010, 1990, 2030]
    peers = [1950, 2000, 2100, 2050]
    body = client.post("/anomalies", json={"rows": [
        {"id": 1, "price": 2040, "history": hist, "peers": peers},
        {"id": 2, "price": 6000, "history": hist, "peers": peers},
    ]}).json()
    ok, spike = body["results"]
    assert ok["anomaly"] is False
    assert spike["anomaly"] is True
    assert set(spike["reasons"]) == {"FAR_FROM_MARKET_HISTORY", "BIG_JUMP_FROM_PREVIOUS", "FAR_FROM_OTHER_MARKETS"}


def test_too_little_history_is_reported_as_not_checked():
    body = client.post("/anomalies", json={"rows": [{"id": 3, "price": 9999, "history": [1000], "peers": []}]}).json()
    assert body["results"][0] == {"id": 3, "anomaly": False, "reasons": [], "zHistory": None, "zPeers": None,
                                  "jumpPercent": None, "checked": False}
