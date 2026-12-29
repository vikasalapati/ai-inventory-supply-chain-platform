import hmac
import logging
import uuid

from fastapi import FastAPI, Request
from fastapi.responses import JSONResponse

from app.api.v1.routes import router as v1_router
from app.core.config import settings

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s %(levelname)s [%(name)s] %(message)s",
)
logger = logging.getLogger("ai-service")

app = FastAPI(
    title="ChainPulse AI Forecasting & Anomaly Service",
    version="1.0.0",
    description="Internal stateless ML service called only by Spring Boot (never exposed publicly).",
)


@app.middleware("http")
async def internal_auth_and_trace_middleware(request: Request, call_next):
    trace_id = request.headers.get("X-Trace-Id") or uuid.uuid4().hex[:16]

    # Health probe remains open inside the private network for container orchestrators.
    if request.url.path != "/internal/v1/health":
        provided = request.headers.get("X-Service-Token", "")
        # Constant-time comparison defends against timing side-channel attacks.
        if not hmac.compare_digest(provided, settings.ai_service_token):
            return JSONResponse(
                status_code=401,
                content={
                    "title": "Unauthorized Service Call",
                    "status": 401,
                    "detail": "Missing or invalid X-Service-Token header.",
                    "traceId": trace_id,
                },
                headers={"X-Trace-Id": trace_id},
            )

    logger.info("trace=%s %s %s", trace_id, request.method, request.url.path)
    response = await call_next(request)
    response.headers["X-Trace-Id"] = trace_id
    return response


app.include_router(v1_router)
