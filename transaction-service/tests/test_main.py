from decimal import Decimal

import pytest
from fastapi.testclient import TestClient

from app.main import TxType, app, apply_transaction

client = TestClient(app)


def test_health():
    resp = client.get("/health")
    assert resp.status_code == 200
    assert resp.json()["status"] == "ok"


def test_apply_deposit():
    assert apply_transaction(Decimal("10"), Decimal("5"), TxType.deposit) == Decimal("15")


def test_apply_withdrawal_insufficient_funds():
    with pytest.raises(ValueError):
        apply_transaction(Decimal("1"), Decimal("5"), TxType.withdrawal)


def test_deposit_then_withdraw_updates_balance():
    assert client.post(
        "/transactions", json={"account_id": 7, "amount": "100.00", "type": "deposit"}
    ).status_code == 201
    assert client.post(
        "/transactions", json={"account_id": 7, "amount": "30.50", "type": "withdrawal"}
    ).status_code == 201
    assert client.get("/accounts/7/balance").json()["balance"] == "69.50"


def test_overdraft_is_rejected():
    resp = client.post(
        "/transactions", json={"account_id": 8, "amount": "1.00", "type": "withdrawal"}
    )
    assert resp.status_code == 422


def test_negative_amount_is_invalid():
    resp = client.post(
        "/transactions", json={"account_id": 9, "amount": "-5", "type": "deposit"}
    )
    assert resp.status_code == 422


def test_get_transaction_by_id():
    created = client.post(
        "/transactions", json={"account_id": 11, "amount": "5.00", "type": "deposit"}
    ).json()
    assert client.get(f"/transactions/{created['id']}").json()["account_id"] == 11
    assert client.get("/transactions/99999").status_code == 404
