from __future__ import annotations

from datetime import datetime
from enum import StrEnum

from pydantic import BaseModel, ConfigDict, Field


def _to_camel(value: str) -> str:
    head, *tail = value.split("_")
    return head + "".join(part.capitalize() for part in tail)


class CamelModel(BaseModel):
    model_config = ConfigDict(
        alias_generator=_to_camel,
        populate_by_name=True,
        use_enum_values=False,
    )


class FailureCategory(StrEnum):
    RATE_LIMIT = "RATE_LIMIT"
    PROVIDER_UNAVAILABLE = "PROVIDER_UNAVAILABLE"
    DELIVERY_UNCERTAIN = "DELIVERY_UNCERTAIN"
    AUTHENTICATION = "AUTHENTICATION"
    CLIENT_ERROR = "CLIENT_ERROR"
    UNKNOWN = "UNKNOWN"


class FailureSeverity(StrEnum):
    LOW = "LOW"
    MEDIUM = "MEDIUM"
    HIGH = "HIGH"
    CRITICAL = "CRITICAL"


class AnalysisMode(StrEnum):
    AI = "AI"
    FALLBACK = "FALLBACK"


class FailureEvent(CamelModel):
    analysis_id: str = Field(min_length=1, max_length=160)
    request_id: str = Field(min_length=1, max_length=100)
    notification_status: str = Field(min_length=1, max_length=30)
    channel: str = Field(min_length=1, max_length=30)
    error_message: str = Field(min_length=1, max_length=4_000)
    external_status_code: int | None = Field(default=None, ge=100, le=599)
    retry_count: int = Field(ge=0)
    occurred_at: datetime


class Classification(BaseModel):
    category: FailureCategory
    severity: FailureSeverity
    reason: str = Field(min_length=1, max_length=500)


class Recommendation(BaseModel):
    summary: str = Field(min_length=1, max_length=1_000)
    recommended_action: str = Field(min_length=1, max_length=4_000)


class FailureAnalysisResult(CamelModel):
    analysis_id: str
    request_id: str
    notification_status: str
    category: FailureCategory
    severity: FailureSeverity
    summary: str
    recommended_action: str
    runbook_references: list[str]
    mode: AnalysisMode
    model: str | None
    analyzed_at: datetime


class HealthResponse(CamelModel):
    status: str
    ai_configured: bool
    kafka_enabled: bool
    model: str | None
