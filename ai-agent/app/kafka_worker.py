from __future__ import annotations

import asyncio
import logging

from confluent_kafka import Consumer, KafkaError, Producer

from app.config import Settings
from app.models import FailureEvent
from app.service import FailureAnalysisService


logger = logging.getLogger(__name__)


class KafkaAnalysisWorker:
    def __init__(self, settings: Settings, service: FailureAnalysisService) -> None:
        self.settings = settings
        self.service = service
        self.consumer = Consumer(
            {
                "bootstrap.servers": settings.kafka_bootstrap_servers,
                "group.id": settings.kafka_group_id,
                "auto.offset.reset": "earliest",
                "enable.auto.commit": False,
                "allow.auto.create.topics": False,
            }
        )
        self.producer = Producer({"bootstrap.servers": settings.kafka_bootstrap_servers})
        self._stopped = asyncio.Event()

    async def run(self) -> None:
        self.consumer.subscribe([self.settings.kafka_input_topic])
        logger.info("Kafka failure analysis worker started topic=%s", self.settings.kafka_input_topic)
        try:
            while not self._stopped.is_set():
                message = await asyncio.to_thread(self.consumer.poll, 1.0)
                if message is None:
                    continue
                if message.error():
                    if message.error().code() != KafkaError._PARTITION_EOF:
                        logger.error("Kafka consume error: %s", message.error())
                    continue
                await self._handle(message)
        finally:
            self.consumer.close()
            self.producer.flush(5)

    def stop(self) -> None:
        self._stopped.set()

    async def _handle(self, message) -> None:
        try:
            event = FailureEvent.model_validate_json(message.value())
        except Exception:
            logger.exception("Invalid failure analysis event; skipping poison message")
            self.consumer.commit(message=message, asynchronous=False)
            return

        try:
            try:
                result = await asyncio.wait_for(
                    self.service.analyze(event),
                    timeout=self.settings.analysis_timeout_seconds,
                )
            except Exception:
                logger.exception(
                    "AI analysis failed or timed out; publishing deterministic fallback analysisId=%s",
                    event.analysis_id,
                )
                result = self.service.fallback(event)

            self.producer.produce(
                self.settings.kafka_output_topic,
                key=event.request_id,
                value=result.model_dump_json(by_alias=True),
            )
            remaining = await asyncio.to_thread(self.producer.flush, 10)
            if remaining:
                raise RuntimeError(f"분석 결과 {remaining}건을 Kafka에 발행하지 못했습니다.")
            self.consumer.commit(message=message, asynchronous=False)
        except Exception:
            logger.exception("Failure analysis event handling failed; offset will not be committed")
