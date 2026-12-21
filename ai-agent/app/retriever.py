from __future__ import annotations

import re
from dataclasses import dataclass
from pathlib import Path

from app.models import FailureCategory


TOKEN_PATTERN = re.compile(r"[0-9A-Za-z가-힣_]+")


@dataclass(frozen=True)
class RunbookDocument:
    source: str
    title: str
    category: FailureCategory
    content: str

    def fallback_action(self) -> str:
        lines = [line[2:].strip() for line in self.content.splitlines() if line.startswith("- ")]
        if not lines:
            return "원본 오류와 알림 상태를 보존하고 운영자가 외부 제공자 상태를 확인합니다."
        return " ".join(lines[:3])


class RunbookRetriever:
    def __init__(self, directory: Path) -> None:
        self._documents = self._load(directory)
        if not self._documents:
            raise ValueError(f"대응 매뉴얼을 찾을 수 없습니다: {directory}")

    def retrieve(
        self,
        query: str,
        category: FailureCategory,
        limit: int = 2,
    ) -> list[RunbookDocument]:
        query_tokens = self._tokens(query)

        category_documents = [
            document for document in self._documents if document.category == category
        ]
        candidates = category_documents or self._documents

        def score(document: RunbookDocument) -> tuple[int, str]:
            document_tokens = self._tokens(document.title + " " + document.content)
            overlap = len(query_tokens & document_tokens)
            return overlap, document.source

        ranked = sorted(candidates, key=score, reverse=True)
        return ranked[: max(1, limit)]

    @staticmethod
    def _tokens(value: str) -> set[str]:
        return {token.lower() for token in TOKEN_PATTERN.findall(value)}

    @staticmethod
    def _load(directory: Path) -> list[RunbookDocument]:
        documents: list[RunbookDocument] = []
        for path in sorted(directory.glob("*.md")):
            text = path.read_text(encoding="utf-8")
            metadata, content = RunbookRetriever._frontmatter(text)
            documents.append(
                RunbookDocument(
                    source=path.name,
                    title=metadata.get("title", path.stem),
                    category=FailureCategory(metadata.get("category", "UNKNOWN")),
                    content=content.strip(),
                )
            )
        return documents

    @staticmethod
    def _frontmatter(text: str) -> tuple[dict[str, str], str]:
        if not text.startswith("---\n"):
            return {}, text
        _, raw_metadata, content = text.split("---", 2)
        metadata: dict[str, str] = {}
        for line in raw_metadata.strip().splitlines():
            key, separator, value = line.partition(":")
            if separator:
                metadata[key.strip()] = value.strip()
        return metadata, content
