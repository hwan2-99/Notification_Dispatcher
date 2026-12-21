# Notification Failure Analysis Agent

알림 발송 실패 이벤트를 Kafka에서 받아 LangGraph로 분류하고, 로컬 대응 매뉴얼을 검색해 운영자 권장 조치를 생성합니다. 분석 결과는 별도 Kafka 토픽으로 발행되며 알림 발송 성공 여부나 재시도 상태를 직접 변경하지 않습니다.

## 처리 흐름

```text
failure event -> classify -> retrieve runbooks -> recommend -> completed event
```

- `OPENAI_API_KEY`가 있으면 OpenAI 모델로 구조화된 분류와 권고를 생성합니다.
- 키가 없거나 모델 호출이 실패·시간 초과하면 동일 LangGraph 흐름에서 규칙 기반 분류와 매뉴얼 원문으로 결과를 생성합니다.
- 이벤트에는 수신자, 제목, 본문, API 키를 포함하지 않습니다.
- `DELIVERY_UNKNOWN`은 중복 발송 방지를 위해 자동 재발송을 권고하지 않습니다.

## 환경 변수

| 이름 | 기본값 | 설명 |
|---|---|---|
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Kafka 주소 |
| `KAFKA_ENABLED` | `true` | Kafka worker 실행 여부 |
| `ANALYSIS_TIMEOUT_SECONDS` | `12` | 전체 분석 제한 시간 |
| `OPENAI_API_KEY` | 없음 | OpenAI API 키 |
| `OPENAI_MODEL` | `gpt-6.3-astra` | 분석 모델 |
| `AI_ENABLED` | `true` | LLM 분석 활성화. 키가 없으면 자동 비활성화 |

OpenAI API 사용료는 ChatGPT 구독과 별도로 부과됩니다. 키는 환경 변수나 비밀 저장소로만 전달하고 저장소에 커밋하지 않습니다.

## 직접 호출

Kafka 없이 API만 확인하려면 `KAFKA_ENABLED=false`로 실행하고 `POST /analyses`에 실패 이벤트를 전송합니다. 상태 확인은 `GET /health`를 사용합니다.
