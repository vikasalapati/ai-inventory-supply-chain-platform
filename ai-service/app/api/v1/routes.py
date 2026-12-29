from fastapi import APIRouter

from app.core.config import settings
from app.ml.anomaly import detect_anomalies
from app.ml.forecaster import MODEL_VERSION, generate_forecast
from app.schemas.forecast import AnomalyRequest, AnomalyResponse, ForecastRequest, ForecastResponse

router = APIRouter(prefix="/internal/v1", tags=["Forecasting & Anomalies"])


@router.get("/health")
def health() -> dict[str, str]:
    return {"status": "UP", "service": "ai-service", "modelVersion": MODEL_VERSION}


@router.get("/model/info")
def model_info() -> dict[str, object]:
    return {
        "modelVersion": MODEL_VERSION,
        "env": settings.ai_service_env,
        "models": [
            "moving_average_cold_start (<14 days)",
            "seasonal_dow_ewma (14+ days baseline)",
            "ridge_lag_seasonality (28+ days holdout tournament)",
        ],
        "anomalyDetector": "modified_z_score_mad",
    }


@router.post("/forecast", response_model=ForecastResponse)
def forecast(request: ForecastRequest) -> ForecastResponse:
    return generate_forecast(request)


@router.post("/anomalies", response_model=AnomalyResponse)
def anomalies(request: AnomalyRequest) -> AnomalyResponse:
    return detect_anomalies(request)
