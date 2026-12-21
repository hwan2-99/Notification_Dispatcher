from __future__ import annotations

import os
from dataclasses import dataclass
from pathlib import Path


def _as_bool(value: str | None, default: bool) -> bool:
    if value is None:
        return default
    return value.strip().lower() in {"1", "true", "yes", "on"}


@dataclass(frozen=True)
class Settings:
    kafka_bootstrap_servers: str
    kafka_group_id: str
    kafka_input_topic: str
    kafka_output_topic: str
    kafka_enabled: bool
    analysis_timeout_seconds: float
    openai_api_key: str | None
    openai_model: str
    openai_timeout_seconds: float
    ai_enabled: bool
    runbook_directory: Path

    @classmethod
    def from_env(cls) -> "Settings":
        default_runbooks = Path(__file__).resolve().parent.parent / "runbooks"
        api_key = os.getenv("OPENAI_API_KEY") or None
        return cls(
            kafka_bootstrap_servers=os.getenv("KAFKA_BOOTSTRAP_SERVERS", "localhost:9092"),
            kafka_group_id=os.getenv("KAFKA_GROUP_ID", "notification-failure-analysis-agent"),
            kafka_input_topic=os.getenv(
                "KAFKA_INPUT_TOPIC",
                "notification.failure-analysis.requested.v1",
            ),
            kafka_output_topic=os.getenv(
                "KAFKA_OUTPUT_TOPIC",
                "notification.failure-analysis.completed.v1",
            ),
            kafka_enabled=_as_bool(os.getenv("KAFKA_ENABLED"), True),
            analysis_timeout_seconds=float(os.getenv("ANALYSIS_TIMEOUT_SECONDS", "12")),
            openai_api_key=api_key,
            openai_model=os.getenv("OPENAI_MODEL", "gpt-6.3-astra"),
            openai_timeout_seconds=float(os.getenv("OPENAI_TIMEOUT_SECONDS", "8")),
            ai_enabled=_as_bool(os.getenv("AI_ENABLED"), True) and api_key is not None,
            runbook_directory=Path(os.getenv("RUNBOOK_DIRECTORY", str(default_runbooks))),
        )
