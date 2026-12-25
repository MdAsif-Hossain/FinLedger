import pytest
from fastapi.testclient import TestClient

from app.main import app


@pytest.mark.parametrize("amount,count,score", [(49999, 2, 0), (50000, 2, 60), (49999, 3, 40), (50000, 3, 100)])
def test_boundaries(monkeypatch, amount, count, score):
    monkeypatch.setenv("RISK_TOKEN", "a" * 32)
    response = TestClient(app).post("/risk/score", headers={"Authorization": "Bearer " + "a" * 32},
                                   json={"amountCents": amount, "currency": "EUR", "recentOutgoingCount": count})
    assert response.status_code == 200
    assert response.json()["score"] == score
    assert response.json()["ruleVersion"] == "demo-v1"


@pytest.mark.parametrize("changes", [{"amountCents": 0}, {"amountCents": True}, {"amountCents": "75"},
                                    {"amountCents": 1000001}, {"currency": "USD"}, {"recentOutgoingCount": -1}, {"name": "Mina"}])
def test_invalid_contract(monkeypatch, changes):
    monkeypatch.setenv("RISK_TOKEN", "a" * 32)
    payload = {"amountCents": 7500, "currency": "EUR", "recentOutgoingCount": 0} | changes
    response = TestClient(app).post("/risk/score", headers={"Authorization": "Bearer " + "a" * 32}, json=payload)
    assert response.status_code == 422


def test_requires_secret(monkeypatch):
    monkeypatch.setenv("RISK_TOKEN", "a" * 32)
    assert TestClient(app).post("/risk/score", json={"amountCents": 1, "currency": "EUR", "recentOutgoingCount": 0}).status_code == 401
