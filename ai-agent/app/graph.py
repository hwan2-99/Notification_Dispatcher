from __future__ import annotations

import logging
from typing import TypedDict

from langchain_core.messages import HumanMessage, SystemMessage
from langchain_openai import ChatOpenAI
from langgraph.graph import END, START, StateGraph

from app.config import Settings
from app.models import (
    AnalysisMode,
    Classification,
    FailureCategory,
    FailureEvent,
    FailureSeverity,
    Recommendation,
)
from app.retriever import RunbookDocument, RunbookRetriever


logger = logging.getLogger(__name__)


class AnalysisState(TypedDict, total=False):
    event: FailureEvent
    classification: Classification
    runbooks: list[RunbookDocument]
    recommendation: Recommendation
    mode: AnalysisMode


class FailureAnalysisGraph:
    def __init__(self, settings: Settings, retriever: RunbookRetriever) -> None:
        self.settings = settings
        self.retriever = retriever
        self._classification_model = None
        self._recommendation_model = None

        if settings.ai_enabled:
            model = ChatOpenAI(
                model=settings.openai_model,
                api_key=settings.openai_api_key,
                temperature=0,
                timeout=settings.openai_timeout_seconds,
                max_retries=1,
            )
            self._classification_model = model.with_structured_output(Classification)
            self._recommendation_model = model.with_structured_output(Recommendation)

        builder = StateGraph(AnalysisState)
        builder.add_node("classify", self._classify)
        builder.add_node("retrieve_runbooks", self._retrieve_runbooks)
        builder.add_node("recommend", self._recommend)
        builder.add_edge(START, "classify")
        builder.add_edge("classify", "retrieve_runbooks")
        builder.add_edge("retrieve_runbooks", "recommend")
        builder.add_edge("recommend", END)
        self.compiled = builder.compile()

    async def analyze(self, event: FailureEvent) -> AnalysisState:
        return await self.compiled.ainvoke({"event": event})

    def deterministic(self, event: FailureEvent) -> AnalysisState:
        classification = self.rule_classification(event)
        runbooks = self.retriever.retrieve(self._query(event, classification), classification.category)
        recommendation = self._fallback_recommendation(event, classification, runbooks)
        return {
            "event": event,
            "classification": classification,
            "runbooks": runbooks,
            "recommendation": recommendation,
            "mode": AnalysisMode.FALLBACK,
        }

    async def _classify(self, state: AnalysisState) -> dict[str, object]:
        event = state["event"]
        fallback = self.rule_classification(event)
        if self._classification_model is None:
            return {"classification": fallback, "mode": AnalysisMode.FALLBACK}

        prompt = (
            "알림 외부 발송 실패를 분류하세요. 입력에 없는 사실을 만들지 마세요. "
            "재시도 횟수와 현재 상태를 고려하되 복구 작업을 실행하지는 마세요.\n"
            f"status={event.notification_status}\n"
            f"channel={event.channel}\n"
            f"httpStatus={event.external_status_code}\n"
            f"retryCount={event.retry_count}\n"
            f"error={event.error_message}"
        )
        try:
            result = await self._classification_model.ainvoke(
                [SystemMessage(content="당신은 알림 시스템 장애 분류기입니다."), HumanMessage(content=prompt)]
            )
            return {"classification": result, "mode": AnalysisMode.AI}
        except Exception:
            logger.exception("LLM failure classification failed; using deterministic fallback")
            return {"classification": fallback, "mode": AnalysisMode.FALLBACK}

    async def _retrieve_runbooks(self, state: AnalysisState) -> dict[str, object]:
        event = state["event"]
        classification = state["classification"]
        runbooks = self.retriever.retrieve(self._query(event, classification), classification.category)
        return {"runbooks": runbooks}

    async def _recommend(self, state: AnalysisState) -> dict[str, object]:
        event = state["event"]
        classification = state["classification"]
        runbooks = state["runbooks"]
        fallback = self._fallback_recommendation(event, classification, runbooks)
        if self._recommendation_model is None or state.get("mode") == AnalysisMode.FALLBACK:
            return {"recommendation": fallback, "mode": AnalysisMode.FALLBACK}

        context = "\n\n".join(
            f"[source={document.source}]\n{document.content}" for document in runbooks
        )
        prompt = (
            "아래 대응 매뉴얼에 근거해 장애 요약과 운영자 권장 조치를 작성하세요. "
            "매뉴얼에 없는 자동 복구를 제안하거나 실행했다고 표현하지 마세요. "
            "DELIVERY_UNCERTAIN은 중복 발송 위험 때문에 자동 재발송을 권장하지 마세요.\n\n"
            f"분류={classification.category.value}\n"
            f"심각도={classification.severity.value}\n"
            f"오류={event.error_message}\n\n"
            f"대응 매뉴얼:\n{context}"
        )
        try:
            result = await self._recommendation_model.ainvoke(
                [SystemMessage(content="당신은 알림 장애 대응을 보조하는 운영 분석가입니다."), HumanMessage(content=prompt)]
            )
            return {"recommendation": result, "mode": AnalysisMode.AI}
        except Exception:
            logger.exception("LLM recommendation failed; using runbook fallback")
            return {"recommendation": fallback, "mode": AnalysisMode.FALLBACK}

    @staticmethod
    def rule_classification(event: FailureEvent) -> Classification:
        message = event.error_message.lower()
        status = event.external_status_code

        if status == 429 or "retry-after" in message or "rate limit" in message:
            return Classification(
                category=FailureCategory.RATE_LIMIT,
                severity=FailureSeverity.MEDIUM,
                reason="외부 제공자의 호출량 제한 신호가 확인되었습니다.",
            )
        if (
            event.notification_status == "DELIVERY_UNKNOWN"
            or status == 504
            or "read timed out" in message
            or "read timeout" in message
        ):
            return Classification(
                category=FailureCategory.DELIVERY_UNCERTAIN,
                severity=FailureSeverity.HIGH,
                reason="외부 처리 여부를 확정할 수 없는 응답 유실 가능성이 있습니다.",
            )
        if status in {401, 403} or "unauthorized" in message or "forbidden" in message:
            return Classification(
                category=FailureCategory.AUTHENTICATION,
                severity=FailureSeverity.CRITICAL,
                reason="자격 증명 또는 권한 설정 오류 가능성이 있습니다.",
            )
        if (
            (status is not None and 500 <= status <= 599)
            or "connection" in message
            or "connect timeout" in message
            or "connect timed out" in message
        ):
            severity = FailureSeverity.CRITICAL if event.notification_status == "DEAD" else FailureSeverity.HIGH
            return Classification(
                category=FailureCategory.PROVIDER_UNAVAILABLE,
                severity=severity,
                reason="외부 제공자 장애 또는 연결 실패 신호가 확인되었습니다.",
            )
        if status is not None and 400 <= status <= 499:
            return Classification(
                category=FailureCategory.CLIENT_ERROR,
                severity=FailureSeverity.MEDIUM,
                reason="요청 형식 또는 수신자 데이터 오류 가능성이 있습니다.",
            )
        return Classification(
            category=FailureCategory.UNKNOWN,
            severity=FailureSeverity.HIGH,
            reason="알려진 규칙으로 원인을 확정할 수 없습니다.",
        )

    @staticmethod
    def _query(event: FailureEvent, classification: Classification) -> str:
        return " ".join(
            [
                classification.category.value,
                classification.reason,
                event.notification_status,
                str(event.external_status_code or ""),
                event.error_message,
            ]
        )

    @staticmethod
    def _fallback_recommendation(
        event: FailureEvent,
        classification: Classification,
        runbooks: list[RunbookDocument],
    ) -> Recommendation:
        primary = runbooks[0]
        return Recommendation(
            summary=(
                f"{classification.category.value} 유형의 알림 발송 실패입니다. "
                f"현재 상태는 {event.notification_status}이며 원본 오류는 보존되었습니다."
            ),
            recommended_action=primary.fallback_action(),
        )
