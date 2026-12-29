from __future__ import annotations

import numpy as np
import pandas as pd

from app.schemas.forecast import AnomalyPoint, AnomalyRequest, AnomalyResponse


def detect_anomalies(request: AnomalyRequest) -> AnomalyResponse:
    """
    Detects abnormal daily demand spikes or drops using Modified Z-Score (MAD).
    MAD (Median Absolute Deviation) is much more robust than mean/std because a single
    massive spike doesn't distort the median!
    """
    if len(request.history) < 10:
        return AnomalyResponse(
            product_id=request.product_id,
            warehouse_id=request.warehouse_id,
            method="modified_z_score_mad",
            anomalies=[],
        )

    df = pd.DataFrame([{"date": pt.date, "quantity": float(pt.quantity)} for pt in request.history])
    df["date"] = pd.to_datetime(df["date"])
    grouped = df.groupby("date", as_index=True)["quantity"].sum().sort_index()
    full_idx = pd.date_range(start=grouped.index.min(), end=grouped.index.max(), freq="D")
    series = grouped.reindex(full_idx, fill_value=0.0)

    values = series.values.astype(float)
    median = float(np.median(values))
    abs_dev = np.abs(values - median)
    mad = float(np.median(abs_dev))

    # Avoid division by zero on very flat demand series
    scale = mad if mad > 0.0 else float(np.std(values))
    if scale <= 0.0:
        return AnomalyResponse(
            product_id=request.product_id,
            warehouse_id=request.warehouse_id,
            method="modified_z_score_mad",
            anomalies=[],
        )

    anomalies: list[AnomalyPoint] = []
    for ts, actual in zip(series.index, values):
        mod_z = 0.6745 * (actual - median) / scale if mad > 0.0 else (actual - median) / scale
        if abs(mod_z) >= 3.5:
            direction = "spike" if mod_z > 0 else "drop"
            severity = "HIGH" if abs(mod_z) >= 5.0 else "MEDIUM"
            anomalies.append(
                AnomalyPoint(
                    date=ts.date(),
                    actual_qty=round(float(actual), 2),
                    expected_qty=round(median, 2),
                    score=round(float(abs(mod_z)), 2),
                    severity=severity,
                    explanation=f"Unusual demand {direction}: {actual:.0f} units vs median {median:.1f} (score {abs(mod_z):.1f}).",
                )
            )

    anomalies.sort(key=lambda a: a.date, reverse=True)
    return AnomalyResponse(
        product_id=request.product_id,
        warehouse_id=request.warehouse_id,
        method="modified_z_score_mad",
        anomalies=anomalies[:20],
    )
