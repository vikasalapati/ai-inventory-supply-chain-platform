from datetime import date
from typing import Literal

from pydantic import BaseModel, Field


class HistoryPoint(BaseModel):
    date: date
    quantity: float = Field(ge=0)


class ForecastRequest(BaseModel):
    product_id: str
    warehouse_id: str
    sku: str = ""
    horizon_days: int = Field(default=30, ge=1, le=90)
    lead_time_days: int = Field(default=7, ge=0, le=180)
    history: list[HistoryPoint] = Field(default_factory=list, max_length=730)


class ForecastPoint(BaseModel):
    date: date
    predicted_qty: float = Field(ge=0)
    lower_bound: float = Field(ge=0)
    upper_bound: float = Field(ge=0)


class ForecastResponse(BaseModel):
    product_id: str
    warehouse_id: str
    model_name: str
    model_version: str
    confidence_level: Literal["LOW", "MEDIUM", "HIGH"]
    mae: float | None = None
    mape: float | None = None
    history_days: int
    recommended_safety_stock: int
    points: list[ForecastPoint]
    notes: str | None = None


class AnomalyRequest(BaseModel):
    product_id: str
    warehouse_id: str
    history: list[HistoryPoint] = Field(default_factory=list, max_length=730)


class AnomalyPoint(BaseModel):
    date: date
    actual_qty: float
    expected_qty: float
    score: float
    severity: Literal["MEDIUM", "HIGH"]
    explanation: str


class AnomalyResponse(BaseModel):
    product_id: str
    warehouse_id: str
    method: str
    anomalies: list[AnomalyPoint]
