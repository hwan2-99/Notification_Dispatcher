from __future__ import annotations

import asyncio
import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI

from app.config import Settings
from app.kafka_worker import KafkaAnalysisWorker
from app.models import FailureAnalysisResult, FailureEvent, HealthResponse
from app.service import FailureAnalysisService


logging.basicConfig(level=logging.INFO)

settings = Settings.from_env()
analysis_service = FailureAnalysisService(settings)


@asynccontextmanager
async def lifespan(app: FastAPI):
    worker = None
    task = None
    if settings.kafka_enabled:
        worker = KafkaAnalysisWorker(settings, analysis_service)
        task = asyncio.create_task(worker.run())
    app.state.worker = worker
    try:
        yield
    finally:
        if worker is not None:
            worker.stop()
        if task is not None:
            await task


app = FastAPI(title="Notification Failure Analysis Agent", lifespan=lifespan)


@app.get("/health", response_model=HealthResponse)
async def health() -> HealthResponse:
    return HealthResponse(
        status="UP",
        ai_configured=settings.ai_enabled,
        kafka_enabled=settings.kafka_enabled,
        model=settings.openai_model if settings.ai_enabled else None,
    )


@app.post("/analyses", response_model=FailureAnalysisResult)
async def analyze(event: FailureEvent) -> FailureAnalysisResult:
    try:
        return await asyncio.wait_for(
            analysis_service.analyze(event),
            timeout=settings.analysis_timeout_seconds,
        )
    except Exception:
        return analysis_service.fallback(event)
