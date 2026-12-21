from datetime import datetime
from dataclasses import replace
from pathlib import Path

import pytest

from app.config import Settings
from app.models import AnalysisMode, FailureCategory, FailureEvent
from app.service import FailureAnalysisService


def settings() -> Settings:
    return Settings(
        kafka_bootstrap_servers="localhost:9092",
        kafka_group_id="test",
        kafka_input_topic="input",
        kafka_output_topic="output",
        kafka_enabled=False,
        analysis_timeout_seconds=1,
        openai_api_key=None,
        openai_model="test-model",
        openai_timeout_seconds=1,
        ai_enabled=False,
        runbook_directory=Path(__file__).resolve().parent.parent / "runbooks",
    )


def event(**overrides) -> FailureEvent:
    values = {
        "analysisId": "attempt-1",
        "requestId": "request-1",
        "notificationStatus": "DELIVERY_UNKNOWN",
        "channel": "EMAIL",
        "errorMessage": "read timed out",
        "externalStatusCode": 504,
        "retryCount": 0,
        "occurredAt": "2026-12-21T10:00:00",
    }
    values.update(overrides)
    return FailureEvent.model_validate(values)


@pytest.mark.asyncio
async def test_delivery_unknown_uses_safe_fallback_without_api_key() -> None:
    result = await FailureAnalysisService(settings()).analyze(event())

    assert result.category == FailureCategory.DELIVERY_UNCERTAIN
    assert result.mode == AnalysisMode.FALLBACK
    assert result.runbook_references == ["delivery-uncertain.md"]
    assert "자동 재발송하지 않고" in result.recommended_action
    assert result.model is None


@pytest.mark.asyncio
async def test_rate_limit_retrieves_rate_limit_runbook() -> None:
    result = await FailureAnalysisService(settings()).analyze(
        event(
            notificationStatus="RETRY_WAIT",
            errorMessage="HTTP 429 Retry-After=30",
            externalStatusCode=429,
            retryCount=1,
        )
    )

    assert result.category == FailureCategory.RATE_LIMIT
    assert result.runbook_references == ["rate-limit.md"]


@pytest.mark.asyncio
async def test_connect_timeout_is_provider_unavailable_not_delivery_unknown() -> None:
    result = await FailureAnalysisService(settings()).analyze(
        event(
            notificationStatus="RETRY_WAIT",
            errorMessage="connect timed out",
            externalStatusCode=None,
            retryCount=1,
        )
    )

    assert result.category == FailureCategory.PROVIDER_UNAVAILABLE
    assert result.runbook_references[0] == "provider-unavailable.md"


def test_camel_case_kafka_payload_round_trip() -> None:
    parsed = event()
    payload = parsed.model_dump(by_alias=True, mode="json")

    assert payload["analysisId"] == "attempt-1"
    assert payload["externalStatusCode"] == 504
    assert datetime.fromisoformat(payload["occurredAt"])


def test_openai_structured_output_graph_can_be_constructed_without_calling_api() -> None:
    configured = replace(settings(), openai_api_key="test-key", ai_enabled=True)

    service = FailureAnalysisService(configured)

    assert service.graph.compiled is not None
