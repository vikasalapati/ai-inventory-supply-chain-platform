from __future__ import annotations

from datetime import date, timedelta
import math
import numpy as np
import pandas as pd
from sklearn.linear_model import Ridge

from app.schemas.forecast import ForecastPoint, ForecastRequest, ForecastResponse

MODEL_VERSION = "1.0.0"


def _build_daily_series(request: ForecastRequest) -> pd.Series:
    """Fills missing calendar days with 0.0 so lags & weekly seasonality align accurately."""
    if not request.history:
        return pd.Series(dtype=float)

    df = pd.DataFrame([{"date": pt.date, "quantity": float(pt.quantity)} for pt in request.history])
    df["date"] = pd.to_datetime(df["date"])
    grouped = df.groupby("date", as_index=True)["quantity"].sum().sort_index()

    full_idx = pd.date_range(start=grouped.index.min(), end=grouped.index.max(), freq="D")
    return grouped.reindex(full_idx, fill_value=0.0)


def _mae(y_true: np.ndarray, y_pred: np.ndarray) -> float:
    return float(np.mean(np.abs(y_true - y_pred)))


def _mape(y_true: np.ndarray, y_pred: np.ndarray) -> float | None:
    nonzero = y_true > 0
    if not np.any(nonzero):
        return None
    return float(np.mean(np.abs((y_true[nonzero] - y_pred[nonzero]) / y_true[nonzero])) * 100.0)


def _seasonal_dow_ewma(series: pd.Series, horizon: int) -> tuple[np.ndarray, float]:
    """
    Stage 1 Explainable Baseline: Day-of-week weighted mean blended with recent EWMA level.
    Captures retail weekend spikes even with modest history (14-27 days).
    """
    overall_ewma = float(series.ewm(span=min(14, len(series)), adjust=False).mean().iloc[-1])
    dow_means = series.groupby(series.index.dayofweek).mean().to_dict()
    global_mean = float(series.mean())

    preds: list[float] = []
    last_date = series.index.max()
    for step in range(1, horizon + 1):
        target = last_date + timedelta(days=step)
        dow = target.dayofweek
        seasonal_factor = (dow_means.get(dow, global_mean) / global_mean) if global_mean > 0 else 1.0
        seasonal_factor = float(np.clip(seasonal_factor, 0.5, 1.8))
        preds.append(max(0.0, overall_ewma * seasonal_factor))

    residual_std = float(series.tail(min(28, len(series))).std(ddof=1)) if len(series) > 1 else max(1.0, overall_ewma * 0.35)
    return np.array(preds, dtype=float), max(0.5, residual_std)


def _make_features(values: list[float], target_date: pd.Timestamp, day_index: int) -> list[float]:
    lag_1 = values[-1]
    lag_7 = values[-7] if len(values) >= 7 else float(np.mean(values))
    rolling_7 = float(np.mean(values[-7:])) if len(values) >= 7 else float(np.mean(values))
    rolling_14 = float(np.mean(values[-14:])) if len(values) >= 14 else rolling_7
    dow = target_date.dayofweek
    sin_dow = math.sin(2.0 * math.pi * dow / 7.0)
    cos_dow = math.cos(2.0 * math.pi * dow / 7.0)
    return [lag_1, lag_7, rolling_7, rolling_14, sin_dow, cos_dow, float(day_index)]


def _ridge_ml_forecast(train: pd.Series, horizon: int) -> tuple[np.ndarray, float]:
    """
    Stage 2 ML Model: Regularized Ridge Regression using lag, rolling, cyclical day-of-week,
    and linear trend features — evaluated recursively for multi-step horizons.
    """
    values = train.values.astype(float).tolist()
    dates = list(train.index)
    X_rows: list[list[float]] = []
    y_rows: list[float] = []

    start_idx = 7
    for idx in range(start_idx, len(values)):
        X_rows.append(_make_features(values[:idx], dates[idx], idx))
        y_rows.append(values[idx])

    X = np.array(X_rows, dtype=float)
    y = np.array(y_rows, dtype=float)

    model = Ridge(alpha=2.0)
    model.fit(X, y)

    in_sample_pred = np.clip(model.predict(X), 0.0, None)
    residual_std = float(np.std(y - in_sample_pred, ddof=1)) if len(y) > 2 else max(1.0, float(np.mean(y)) * 0.3)

    history_buf = list(values)
    last_date = dates[-1]
    preds: list[float] = []
    for step in range(1, horizon + 1):
        target_date = last_date + timedelta(days=step)
        feat = np.array([_make_features(history_buf, target_date, len(history_buf))], dtype=float)
        pred = max(0.0, float(model.predict(feat)[0]))
        preds.append(pred)
        history_buf.append(pred)

    return np.array(preds, dtype=float), max(0.5, residual_std)


def generate_forecast(request: ForecastRequest) -> ForecastResponse:
    """
    Model-selection orchestrator (Walk -> Jog -> Run):
    - < 14 days: Cold-start moving average (confidence=LOW)
    - 14..27 days: Day-of-week seasonal EWMA baseline (confidence=MEDIUM)
    - >= 28 days: Rolling holdout tournament between Seasonal EWMA vs. Ridge ML;
                  picks whichever model achieved LOWER 7-day holdout MAE!
    """
    series = _build_daily_series(request)
    history_days = int(len(series))
    start_date = (series.index.max().date() + timedelta(days=1)) if history_days > 0 else (date.today() + timedelta(days=1))

    if history_days == 0:
        points = [
            ForecastPoint(date=start_date + timedelta(days=i), predicted_qty=0.0, lower_bound=0.0, upper_bound=1.0)
            for i in range(request.horizon_days)
        ]
        return ForecastResponse(
            product_id=request.product_id,
            warehouse_id=request.warehouse_id,
            model_name="cold_start_no_history",
            model_version=MODEL_VERSION,
            confidence_level="LOW",
            mae=None,
            mape=None,
            history_days=0,
            recommended_safety_stock=0,
            points=points,
            notes="No historical sales available yet. Import CSV history or record sales to improve predictions.",
        )

    if history_days < 14:
        avg = max(0.0, float(series.mean()))
        std = max(0.5, float(series.std(ddof=1)) if history_days > 1 else avg * 0.4)
        preds = np.full(request.horizon_days, avg, dtype=float)
        model_name = "moving_average_cold_start"
        confidence = "LOW"
        mae_val = None
        mape_val = None
        notes = f"Cold start ({history_days} days < 14). Using simple moving average with wider confidence interval."
    elif history_days < 28:
        preds, std = _seasonal_dow_ewma(series, request.horizon_days)
        model_name = "seasonal_dow_ewma"
        confidence = "MEDIUM"
        # Quick 7-day holdout evaluation on baseline
        train, test = series.iloc[:-7], series.iloc[-7:]
        val_pred, _ = _seasonal_dow_ewma(train, 7)
        mae_val = round(_mae(test.values, val_pred), 2)
        raw_mape = _mape(test.values, val_pred)
        mape_val = round(raw_mape, 1) if raw_mape is not None else None
        notes = f"Using seasonal day-of-week EWMA baseline ({history_days} days history)."
    else:
        # Holdout tournament: train on [0..-7], evaluate on last 7 actual days
        train, test = series.iloc[:-7], series.iloc[-7:]
        base_val, _ = _seasonal_dow_ewma(train, 7)
        ml_val, _ = _ridge_ml_forecast(train, 7)

        base_mae = _mae(test.values, base_val)
        ml_mae = _mae(test.values, ml_val)

        if ml_mae <= base_mae:
            preds, std = _ridge_ml_forecast(series, request.horizon_days)
            model_name = "ridge_lag_seasonality"
            winner_val = ml_val
            mae_val = round(ml_mae, 2)
            notes = f"ML tournament winner: Ridge Regression (7d holdout MAE {ml_mae:.2f} vs baseline {base_mae:.2f})."
        else:
            preds, std = _seasonal_dow_ewma(series, request.horizon_days)
            model_name = "seasonal_dow_ewma"
            winner_val = base_val
            mae_val = round(base_mae, 2)
            notes = f"Baseline winner: Seasonal EWMA (7d holdout MAE {base_mae:.2f} vs Ridge {ml_mae:.2f})."

        raw_mape = _mape(test.values, winner_val)
        mape_val = round(raw_mape, 1) if raw_mape is not None else None
        confidence = "HIGH" if history_days >= 60 else "MEDIUM"

    # 90% prediction interval grows gently with forecast horizon sqrt(t)
    points: list[ForecastPoint] = []
    for i, pred in enumerate(preds):
        step_spread = 1.64 * std * math.sqrt(1.0 + (i / max(request.horizon_days, 1)) * 0.5)
        p_val = round(max(0.0, float(pred)), 2)
        lo = round(max(0.0, p_val - step_spread), 2)
        hi = round(max(p_val, p_val + step_spread), 2)
        points.append(
            ForecastPoint(
                date=start_date + timedelta(days=i),
                predicted_qty=p_val,
                lower_bound=lo,
                upper_bound=hi,
            )
        )

    # Safety stock = 1.64 * daily_std * sqrt(lead_time_days) (classic supply-chain formula!)
    recommended_safety = int(math.ceil(1.64 * std * math.sqrt(max(1, request.lead_time_days))))

    return ForecastResponse(
        product_id=request.product_id,
        warehouse_id=request.warehouse_id,
        model_name=model_name,
        model_version=MODEL_VERSION,
        confidence_level=confidence,
        mae=mae_val,
        mape=mape_val,
        history_days=history_days,
        recommended_safety_stock=recommended_safety,
        points=points,
        notes=notes,
    )
