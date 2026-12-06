"""Transaction microservice (FastAPI)."""
from decimal import Decimal
from enum import Enum

from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field

app = FastAPI(title="transaction-service")


class TxType(str, Enum):
    deposit = "deposit"
    withdrawal = "withdrawal"


class TransactionIn(BaseModel):
    account_id: int = Field(gt=0)
    amount: Decimal = Field(gt=0, max_digits=12, decimal_places=2)
    type: TxType


class Transaction(TransactionIn):
    id: int


_transactions: dict[int, Transaction] = {}
_balances: dict[int, Decimal] = {}


def apply_transaction(balance: Decimal, amount: Decimal, tx_type: TxType) -> Decimal:
    """Return the new balance, or raise ValueError if funds are insufficient."""
    if tx_type is TxType.deposit:
        return balance + amount
    if amount > balance:
        raise ValueError("insufficient funds")
    return balance - amount


@app.get("/health")
def health() -> dict:
    return {"status": "ok", "service": "transaction-service"}


@app.post("/transactions", status_code=201)
def create_transaction(tx: TransactionIn) -> Transaction:
    current = _balances.get(tx.account_id, Decimal("0"))
    try:
        _balances[tx.account_id] = apply_transaction(current, tx.amount, tx.type)
    except ValueError as err:
        raise HTTPException(status_code=422, detail=str(err)) from err
    created = Transaction(id=len(_transactions) + 1, **tx.model_dump())
    _transactions[created.id] = created
    return created


@app.get("/transactions/{tx_id}")
def get_transaction(tx_id: int) -> Transaction:
    if tx_id not in _transactions:
        raise HTTPException(status_code=404, detail="transaction not found")
    return _transactions[tx_id]


@app.get("/accounts/{account_id}/balance")
def get_balance(account_id: int) -> dict:
    """Current balance of an account (0 if it has no transactions yet)."""
    return {"account_id": account_id, "balance": str(_balances.get(account_id, Decimal("0")))}
