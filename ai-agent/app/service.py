from __future__ import annotations

from datetime import datetime, timezone

from app.config import Settings
from app.graph import FailureAnalysisGraph
from app.models import AnalysisMode, FailureAnalysisResult, FailureEvent
from app.retriever import RunbookRetriever


class FailureAnalysisService:
    def __init__(self, settings: Settings) -> None:
        self.settings = settings
        self.retriever = RunbookRetriever(settings.runbook_directory)
        self.graph = FailureAnalysisGraph(settings, self.retriever)

    async def analyze(self, event: FailureEvent) -> FailureAnalysisResult:
        state = await self.graph.analyze(event)
        return self._result(state)

    def fallback(self, event: FailureEvent) -> FailureAnalysisResult:
        return self._result(self.graph.deterministic(event))

    def _result(self, state: dict[str, object]) -> FailureAnalysisResult:
        event = state["event"]
        classification = state["classification"]
        runbooks = state["runbooks"]
        recommendation = state["recommendation"]
        mode = state.get("mode", AnalysisMode.FALLBACK)
        return FailureAnalysisResult(
            analysis_id=event.analysis_id,
            request_id=event.request_id,
            notification_status=event.notification_status,
            category=classification.category,
            severity=classification.severity,
            summary=recommendation.summary,
            recommended_action=recommendation.recommended_action,
            runbook_references=[document.source for document in runbooks],
            mode=mode,
            model=self.settings.openai_model if mode == AnalysisMode.AI else None,
            analyzed_at=datetime.now(timezone.utc),
        )
