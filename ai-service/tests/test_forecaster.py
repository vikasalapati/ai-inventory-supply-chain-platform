from datetime import date, timedelta
import math

from fastapi.testclient import TestClient

from app.core.config import settings
from app.main import app

client = TestClient(app)
AUTH_HEADERS = {"X-Service-Token": settings.ai_service_token}


def test_health_is_accessible_without_service_token():
    res = client.get("/internal/v1/health")
    assert res.status_code == 200
    assert res.json()["status"] == "UP"


def test_forecast_rejects_missing_service_token():
    res = client.post(
        "/internal/v1/forecast",
        json={"product_id": "p1", "warehouse_id": "w1", "horizon_days": 7, "history": []},
    )
    assert res.status_code == 401


def test_cold_start_handles_short_history():
    start = date(2026, 12, 1)
    history = [{"date": (start + timedelta(days=i)).isoformat(), "quantity": 10} for i in range(5)]
    res = client.post(
        "/internal/v1/forecast",
        headers=AUTH_HEADERS,
        json={"product_id": "p1", "warehouse_id": "w1", "horizon_days": 7, "history": history},
    )
    assert res.status_code == 200
    body = res.json()
    assert body["model_name"] == "moving_average_cold_start"
    assert body["confidence_level"] == "LOW"
    assert len(body["points"]) == 7
    assert all(pt["lower_bound"] <= pt["predicted_qty"] <= pt["upper_bound"] for pt in body["points"])


def test_tournament_forecasts_seasonal_demand():
    start = date(2026, 9, 1)
    history = []
    for i in range(90):
        d = start + timedelta(days=i)
        qty = 20 + 6 * math.sin(2 * math.pi * d.weekday() / 7.0) + (i * 0.05)
        history.append({"date": d.isoformat(), "quantity": round(qty, 1)})

    res = client.post(
        "/internal/v1/forecast",
        headers=AUTH_HEADERS,
        json={
            "product_id": "p1",
            "warehouse_id": "w1",
            "horizon_days": 14,
            "lead_time_days": 7,
            "history": history,
        },
    )
    assert res.status_code == 200
    body = res.json()
    assert body["confidence_level"] == "HIGH"
    assert body["mae"] is not None
    assert body["recommended_safety_stock"] > 0
    assert len(body["points"]) == 14


def test_anomaly_detector_flags_spike():
    start = date(2026, 11, 1)
    history = [
        {"date": (start + timedelta(days=i)).isoformat(), "quantity": 10 + (i % 3)}
        for i in range(30)
    ]
    history[20]["quantity"] = 95  # Clear abnormal spike!

    res = client.post(
        "/internal/v1/anomalies",
        headers=AUTH_HEADERS,
        json={"product_id": "p1", "warehouse_id": "w1", "history": history},
    )
    assert res.status_code == 200
    anomalies = res.json()["anomalies"]
    assert len(anomalies) >= 1
    assert anomalies[0]["actual_qty"] == 95.0
    assert anomalies[0]["severity"] == "HIGH"
