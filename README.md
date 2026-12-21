# 알림 발송 시스템

클라이언트의 알림 요청을 **먼저 안전하게 접수**하고, Kafka와 Mock Send API를 통해 비동기로 발송한 뒤, 실패 원인과 최종 상태를 다시 확인할 수 있게 만든 알림 서비스입니다.

이 프로젝트에서 말하는 `202 Accepted`는 **알림 발송 완료**가 아니라 **DB에 알림과 Outbox가 함께 저장되어 처리 책임을 인수했다는 뜻**입니다. Kafka 발행, 외부 API 호출, 최종 발송 결과는 이후 단계에서 각각 추적합니다.

## 핵심 문제와 해결 방향

| 문제 | 선택 | 보장 범위 |
|---|---|---|
| 응답 유실 후 같은 요청이 다시 들어옴 | 클라이언트의 `requestId`를 멱등성 키로 사용 | 같은 내용이면 기존 결과 반환, 다른 내용이면 `409 Conflict` |
| DB 저장은 성공했지만 Kafka 발행이 실패함 | 알림과 Transactional Outbox를 같은 트랜잭션에 저장 | 미발행 이벤트를 DB에 남기고 재발행 가능 |
| Kafka가 같은 메시지를 다시 전달함 | DB 조건부 UPDATE로 발송 권한 선점 | `PENDING/RETRY_WAIT → PROCESSING`에 성공한 Consumer만 외부 API 호출 |
| 외부 API가 실패하거나 느림 | 타임아웃, 실패 유형 분류, 재시도 간격과 횟수 저장 | 성공·재시도 대기·영구 실패·결과 불명 상태를 구분 |
| 재시도를 모두 소진함 | `DEAD` 상태와 DLT, 조회·수동 재처리 API 제공 | 자동 처리 중단 후 원인 확인 및 운영자 재처리 가능 |
| 처리 도중 프로세스가 종료됨 | 오래된 `PROCESSING` 복구 스케줄러 | 제한시간을 넘긴 작업을 `RETRY_WAIT`로 복구 |
| 실패 원인과 대응 방법을 운영자가 매번 해석함 | Kafka로 격리한 LangGraph 분석과 대응 매뉴얼 검색 | 발송 흐름과 분리된 분석 결과 제공, 자동 복구는 실행하지 않음 |

성능 테스트에서 확인한 병목과 개선 과정은 본문에서 결과만 요약하고, 상세 내용은 [알림 발송 API 성능 개선 과정](./docs/알림발송_API_성능개선과정.md)에 분리했습니다.

## 목차

- [요구사항 해석](#요구사항-해석)
- [전체 처리 흐름](#전체-처리-흐름)
- [알림 발송을 끝까지 추적하는 방법](#알림-발송을-끝까지-추적하는-방법)
- [멱등성과 중복 발송 방지](#멱등성과-중복-발송-방지)
- [실패 분류와 재시도](#실패-분류와-재시도)
- [LangGraph 실패 분석](#langgraph-실패-분석)
- [오래된 알림 정리](#오래된-알림-정리)
- [API](#api)
- [실행 방법](#실행-방법)
- [설정](#설정)
- [테스트와 성능 검증](#테스트와-성능-검증)
- [프로젝트 구조와 기술 스택](#프로젝트-구조와-기술-스택)
- [설계 판단과 한계](#설계-판단과-한계)

## 요구사항 해석

### 기능 요구사항

- `POST /notifications`로 알림 발송 요청을 등록합니다.
- 등록한 알림을 Kafka 이벤트로 발행합니다.
- Consumer가 Mock Send API를 호출하고 결과를 DB에 기록합니다.
- 알림의 요청 시각, 발송 시각, 재시도 횟수와 실패 원인을 조회할 수 있습니다.
- 자동 재시도를 소진한 `DEAD` 알림을 조회하고 수동 재처리할 수 있습니다.

### 비기능 요구사항

- 같은 요청이 반복되어도 알림과 Outbox가 중복 생성되지 않아야 합니다.
- 동시 요청과 Kafka 중복 전달 상황에서도 외부 발송 권한은 하나의 처리자만 가져야 합니다.
- DB 트랜잭션이 롤백된 요청은 Kafka로 발행되지 않아야 합니다.
- DB 접수와 Kafka 발행 사이의 장애로 알림이 유실되지 않아야 합니다.
- 외부 API 호출은 DB 선점 트랜잭션 밖에서 실행해 느린 네트워크가 DB 커넥션을 오래 점유하지 않게 합니다.
- 재시도 가능한 실패와 불가능한 실패, 결과를 알 수 없는 실패를 구분합니다.
- 실패한 요청은 `requestId`, 상태, 재시도 횟수, 마지막 오류로 추적할 수 있어야 합니다.

### 외부 API에 대한 가정

- Mock Send API의 `2xx`와 응답 본문 `result=SUCCESS`, 동일한 `requestId`를 확인한 시점을 발송 성공으로 간주합니다.
- 외부 제공자는 `Idempotency-Key`를 지원하며, 애플리케이션은 `requestId`를 키로 전달합니다. 같은 키와 payload의 재호출은 최초 발송 결과를 반환하고 실제 발송을 반복하지 않습니다.
- 외부 API는 별도의 결과 조회 API나 Webhook을 제공하지 않는다고 가정합니다.
- 연결 실패는 외부 서버가 요청을 받지 못한 것으로 보고 재시도합니다.
- read timeout은 외부 서버가 요청을 처리했는지 알 수 없으므로 자동 재시도하지 않고 `DELIVERY_UNKNOWN`으로 남깁니다. 중복 발송보다 운영자 확인을 우선한 선택입니다.

## 전체 처리 흐름

![알림 발송 시스템 전체 처리 흐름](./docs/images/notification-delivery-flow.svg)

### 1. 요청 접수

1. Redis `SET NX`로 같은 `requestId`의 동시 등록을 잠시 직렬화합니다.
2. DB에 같은 `requestId`가 있는지 확인합니다.
3. 기존 요청과 내용이 같으면 기존 접수 결과를 반환합니다.
4. 내용이 다르면 멱등성 키 오사용으로 보고 `409 Conflict`를 반환합니다.
5. 새 요청이면 `notifications`와 `notification_outbox`를 하나의 DB 트랜잭션에 저장합니다.
6. 트랜잭션이 커밋되면 클라이언트에 `202 Accepted`를 반환합니다.

### 2. Kafka 발행

1. Outbox Dispatcher가 `PENDING` 또는 재시도 시각이 지난 `RETRY_WAIT` 이벤트를 조회합니다.
2. 조건부 벌크 UPDATE로 이번 작업이 발행할 이벤트를 `PROCESSING`으로 선점합니다.
3. Kafka에는 payload를 크게 만들지 않고 `requestId`만 포함한 Thin Event를 발행합니다.
4. 성공한 이벤트는 `PUBLISHED`, 실패한 이벤트는 `RETRY_WAIT` 또는 `DEAD`로 기록합니다.
5. 처리 도중 프로세스가 종료된 Outbox는 `processing-timeout`이 지난 뒤 다시 선점할 수 있습니다.

### 3. 외부 발송

1. Consumer가 이벤트의 `requestId`로 알림을 조건부 선점합니다.
2. 선점 트랜잭션을 종료한 뒤 토큰 버킷의 초당 호출량과 Semaphore의 동시 호출 상한을 통과할 때까지 Consumer 스레드에서 기다립니다.
3. `Idempotency-Key: {requestId}` 헤더로 Mock Send API를 호출합니다.
4. 외부 응답을 성공, 재시도 가능, 영구 실패, 결과 불명으로 분류하고 별도 트랜잭션으로 DB에 반영합니다.
5. 재시도가 필요하면 Kafka Retry Topic을 사용하거나, `Retry-After` 스케줄러가 Outbox를 다시 발행 대기 상태로 전환합니다.

## 알림 발송을 끝까지 추적하는 방법

### 알림 상태

![알림 상태 전이](./docs/images/notification-state-transitions.svg)

| 상태 | 의미 | 자동 처리 여부 |
|---|---|---|
| `PENDING` | 접수됐고 아직 발송을 선점하지 않음 | 처리 대상 |
| `PROCESSING` | 한 Consumer가 발송 권한을 선점함 | 처리 중 |
| `RETRY_WAIT` | 재시도 가능하며 `nextRetryAt`까지 대기 | 만기 후 자동 재시도 |
| `SENT` | 외부 API 성공 응답과 응답 본문을 검증함 | 종료 |
| `FAILED` | 반복해도 해결되기 어려운 영구 실패 | 종료 |
| `DELIVERY_UNKNOWN` | timeout 등으로 실제 발송 여부를 알 수 없음 | 운영자 확인 |
| `DEAD` | 설정한 자동 재시도를 모두 소진함 | 조회 후 수동 재처리 가능 |

알림 조회 응답에는 `retryCount`, `lastError`, `lastAttemptAt`, `nextRetryAt`, `processingStartedAt`을 포함해 현재 상태뿐 아니라 실패와 복구 과정도 확인할 수 있게 했습니다.

### Outbox 상태

Outbox는 알림 발송 상태와 별도로 Kafka 발행 책임을 추적합니다.

```text
PENDING → PROCESSING → PUBLISHED
               └────→ RETRY_WAIT → PROCESSING
               └────→ DEAD

PUBLISHED 또는 DEAD → PENDING  # 알림 재발행 요청
```

`notifications.status=SENT`는 외부 발송 결과이고, `notification_outbox.status=PUBLISHED`는 Kafka가 이벤트를 확인했다는 뜻입니다. 두 상태를 같은 성공으로 취급하지 않습니다.

## 멱등성과 중복 발송 방지

### 등록 요청: Redis 잠금 + DB UNIQUE

```text
1차 방어: Redis SET NX, key=notification:register:{requestId}, TTL=5분
2차 방어: notifications.request_id UNIQUE
3차 판단: 기존 payload와 재요청 payload 비교
```

Redis 키는 영구적인 처리 완료 기록이 아니라 **동시에 실행 중인 같은 요청을 막는 잠금**입니다. 처리가 끝나면 성공 여부와 관계없이 삭제하며, TTL은 애플리케이션 비정상 종료로 키 삭제가 누락될 때를 위한 안전장치입니다.

| 재요청 상황 | 응답 |
|---|---|
| 같은 `requestId`, 같은 요청 내용 | 새 레코드와 이벤트를 만들지 않고 기존 결과 반환 |
| 같은 `requestId`, 다른 요청 내용 | `409 IDEMPOTENCY_KEY_CONFLICT` |
| 첫 요청이 아직 처리 중 | `409 DUPLICATE_NOTIFICATION` |
| Redis 키가 만료됐지만 DB 기록이 존재 | DB 기록을 기준으로 동일성 판단 |

서버가 생성하는 알림 ID는 재요청마다 달라질 수 있고, payload 해시는 의도적인 동일 내용 재발송까지 막을 수 있습니다. 재시도에서도 클라이언트가 같은 값을 유지할 수 있는 `requestId`를 멱등성 키로 선택했습니다.

### Kafka 중복 전달: DB 조건부 선점

Kafka의 at-least-once 전달에서는 같은 메시지가 다시 소비될 수 있습니다. 발송 전 다음 의미의 조건부 UPDATE를 실행하고, 변경 행 수가 1인 Consumer만 Mock Send API를 호출합니다.

```sql
UPDATE notifications
SET status = 'PROCESSING',
    processing_started_at = :now,
    processing_attempt_id = :attemptId
WHERE request_id = :requestId
  AND (
    status = 'PENDING'
    OR (status = 'RETRY_WAIT' AND next_retry_at <= :now)
  );
```

Redis TTL이나 Consumer 메모리에 의존하지 않고 DB의 영속 상태를 최종 판단 기준으로 사용하므로, 시간이 지난 뒤 메시지가 재전달돼도 이미 완료된 `SENT` 알림은 다시 발송되지 않습니다.

선점할 때마다 UUID 기반 `processingAttemptId`를 새로 발급합니다. 외부 API 호출이 끝난 뒤에도 `requestId`, `PROCESSING`, `processingAttemptId`가 모두 일치할 때만 성공·실패 결과를 반영합니다. 복구된 작업 A를 다른 Consumer B가 다시 선점한 경우 A의 늦은 결과는 B의 상태를 변경하지 않고 폐기됩니다.

## 실패 분류와 재시도

### 외부 API 응답 분류

| 응답·예외 | 판단 | 상태 및 처리 |
|---|---|---|
| `2xx` + 유효한 성공 본문 | 발송 성공 | `SENT` |
| `429` + 유효한 `Retry-After` | 제공자가 재시도 시점 지정 | `RETRY_WAIT`, 지정 시각 이후 스케줄러 재발행 |
| `500`, `502` | 일시적인 서버·Gateway 장애 가능성 | `RETRY_WAIT`, Kafka Retry Topic 사용 |
| `503` + 유효한 `Retry-After` | 서버가 복구 예상 시점 지정 | `RETRY_WAIT`, 지정 시각 이후 Outbox 재발행 |
| `503` without `Retry-After` | 일시적인 서비스 불가 | `RETRY_WAIT`, Kafka Retry Topic 사용 |
| `504` | 실제 서버에서 처리된 뒤 응답만 늦었을 가능성 | `DELIVERY_UNKNOWN`, 자동 재시도하지 않음 |
| 그 외 `5xx` | 기능 미지원 또는 서버 구성 문제 가능성 | `FAILED` |
| 연결 거부·DNS·connect timeout | 요청이 외부 서버에 도달하지 못한 것으로 판단 | `RETRY_WAIT` |
| read timeout | 외부 처리 여부를 확정할 수 없음 | `DELIVERY_UNKNOWN`, 자동 재시도하지 않음 |
| 그 외 `4xx` | 요청을 반복해도 해결되지 않을 가능성이 큼 | `FAILED` |
| 응답 본문 불일치·파싱 실패 | 연동 계약 위반 | `FAILED` |

기본 발송 재시도 횟수는 3회이며 간격은 `1초 → 5초 → 15초`입니다. 재시도를 소진하면 DB 상태를 `DEAD`로 남기고 Kafka DLT에서도 `requestId`를 기록합니다.

### 두 종류의 재시도 경로

- `500`, `502`, `Retry-After`가 없는 `503`과 연결 실패는 `@RetryableTopic`을 통해 Retry Topic에서 다시 소비합니다.
- `429` 또는 `503`의 `Retry-After`는 제공자가 지정한 시각을 DB의 `nextRetryAt`에 저장합니다. 스케줄러가 만기된 알림과 기존 Outbox를 같은 트랜잭션에서 `PENDING`으로 전환합니다. 이후 Dispatcher가 Kafka 발행 결과를 추적하며 실패 시 다시 시도합니다.

두 경로 모두 다음 발송 전에 동일한 DB 조건부 선점을 통과해야 합니다.

현재 Mock API 계약에는 세부 오류 코드가 없으므로 HTTP 상태를 명시적으로 허용하는 방식으로 재시도 범위를 제한했습니다. 실제 제공자가 안정적인 오류 코드를 제공한다면 상태 코드보다 `일시 장애`, `영구 오류`, `처리 결과 불명`을 나타내는 제공자 오류 코드를 우선하는 것이 더 정확합니다.

### 멈춘 작업 복구

Consumer가 `PROCESSING`을 저장한 뒤 프로세스가 종료되면 해당 알림이 영원히 처리 중으로 남을 수 있습니다. 복구 스케줄러는 기본 30초 이상 지난 `PROCESSING`을 `RETRY_WAIT`로 바꾸고, 재처리 이벤트를 발행합니다.

복구할 때는 기존 `processingAttemptId`를 제거하고, 재선점 시 새로운 ID를 저장합니다. 이 식별자는 오래된 결과가 현재 처리 상태를 덮는 것을 방지하지만 이미 실행된 외부 API 호출을 취소하지는 못합니다.

외부 API 성공 직후 애플리케이션이 종료되면 DB에는 성공이 반영되지 않을 수 있습니다. 복구 후 다시 호출하더라도 같은 `requestId`가 제공자 멱등키로 전달되므로 Mock API는 최초 성공 결과를 재사용하고 실제 발송은 한 번만 수행합니다. 같은 키에 다른 payload가 오면 `409`로 거부합니다.

이 보장은 멱등키 결과를 보존하는 외부 제공자와의 계약에 의존합니다. Mock API 재시작으로 메모리 캐시가 사라지는 경우까지 보장하지 않으므로, 실제 제공자에서는 멱등키 보존 기간과 payload 충돌 정책을 계약으로 확인해야 합니다. 프로젝트 단독으로 외부 시스템까지 포함한 exactly-once를 주장하지는 않습니다.

## LangGraph 실패 분석

발송 실패가 DB에 반영된 트랜잭션이 커밋되면 `notification.failure-analysis.requested.v1` 토픽으로 분석 이벤트를 발행합니다. 이벤트에는 `requestId`, 상태, 채널, 외부 상태 코드, 재시도 횟수와 오류만 포함하고 수신자·제목·본문·자격 증명은 포함하지 않습니다.

별도 Python 서비스의 LangGraph는 다음 순서로 실행됩니다.

```text
실패 이벤트 → 유형·심각도 분류 → 로컬 대응 매뉴얼 검색 → 대응 권고 생성 → 결과 이벤트
```

- `OPENAI_API_KEY`가 있으면 구조화된 LLM 출력으로 분류와 대응 권고를 생성합니다.
- 키가 없거나 모델 호출이 실패·시간 초과하면 규칙 기반 분류와 검색된 매뉴얼로 fallback 결과를 생성합니다.
- 분석 결과는 `notification.failure-analysis.completed.v1` 토픽으로 돌아오며 Java 서비스가 `analysisId` 기준으로 멱등 저장합니다.
- Agent는 운영자 판단을 돕는 정보만 만들고 알림 상태 변경, 자동 재발송, 복구 명령 실행은 하지 않습니다.
- `DELIVERY_UNKNOWN`은 제공자 처리 여부 확인 전 자동 재발송을 권고하지 않도록 프롬프트와 fallback 매뉴얼 모두에서 제한합니다.

전체 분석이 느려져도 기존 발송·재시도 경로에는 영향을 주지 않습니다. 매뉴얼은 [`ai-agent/runbooks`](./ai-agent/runbooks)에 있으며 Agent 구성과 직접 호출 방법은 [`ai-agent/README.md`](./ai-agent/README.md)에 정리했습니다. fallback 직접 호출과 Kafka 종단 경로의 지연·성공률은 [LangGraph 실패 분석 Agent 성능 측정](./performance/results/failure-analysis-agent-benchmark.md)에서 확인할 수 있습니다.

## 오래된 알림 정리

- 기본 보관 기간은 90일이며 `requestedAt`이 기준 시각보다 오래된 종료 상태(`SENT`, `FAILED`, `DELIVERY_UNKNOWN`, `DEAD`)만 영구 삭제합니다.
- 처리 중인 `PENDING`, `PROCESSING`, `RETRY_WAIT`은 보관 기간이 지나도 제외하고, 삭제 대상 알림과 연결된 Outbox를 같은 트랜잭션에서 먼저 삭제합니다.
- 운영자의 명시적 선택 없이 데이터가 삭제되지 않도록 정리 스케줄러는 기본 비활성화합니다. 활성화하면 최초 1분 후부터 하루 간격으로 실행하고, 한 번에 1,000건씩 최대 10배치를 처리해 큰 삭제 트랜잭션을 피합니다.
- 정리 실행마다 삭제 건수, 초당 삭제 처리량, 실행시간, 남은 삭제 대상 수, 가장 오래된 대상의 초과 보관 시간을 기록합니다.
- 한 번의 실행에서 설정된 최대 삭제량을 모두 처리했는데 대상이 남으면 경고를 기록합니다. 이 상태가 반복되면 먼저 실행 간격을 줄이고, DB 지연과 잠금이 증가하지 않는 범위에서 배치 크기를 조정합니다.
- 실행 간격과 배치 크기를 조정해도 남은 대상 수와 초과 보관 시간이 계속 증가하거나 삭제 작업이 온라인 트래픽에 영향을 주면 날짜 파티션 또는 기간별 테이블로 전환을 검토합니다.

## API

### 알림 등록

```http
POST /notifications
Content-Type: application/json
```

```json
{
  "requestId": "order-1001-payment-completed",
  "requesterId": "requester-1",
  "recipient": "user@example.com",
  "channel": "EMAIL",
  "title": "결제 완료",
  "content": "주문 결제가 완료되었습니다."
}
```

| 필드 | 필수 | 제약 |
|---|---:|---|
| `requestId` | O | 최대 100자 |
| `requesterId` | O | 최대 100자 |
| `recipient` | O | 최대 255자 |
| `channel` | O | `EMAIL`, `SMS`, `PUSH` |
| `title` | X | 최대 200자 |
| `content` | O | 최대 2,000자 |

성공 시 `202 Accepted`를 반환합니다.

```json
{
  "success": true,
  "message": "알림 발송 요청이 등록되었습니다.",
  "data": {
    "id": 1,
    "requestId": "order-1001-payment-completed",
    "requesterId": "requester-1",
    "recipient": "user@example.com",
    "channel": "EMAIL",
    "title": "결제 완료",
    "content": "주문 결제가 완료되었습니다.",
    "status": "PENDING",
    "requestedAt": "2026-11-19T10:00:00",
    "sentAt": null,
    "retryCount": 0,
    "lastError": null,
    "lastAttemptAt": null,
    "nextRetryAt": null,
    "processingStartedAt": null
  }
}
```

### requestId로 상태 조회

```http
GET /notifications/requests/{requestId}
```

등록 응답을 받지 못했거나 발송 진행 상태를 확인할 때 사용합니다.

### 요청자별 최근 7일 내역 조회

```http
GET /requesters/{requesterId}/notifications?deliveryResult=SUCCESS&cursor={cursor}&size=20
```

- 최초 조회일을 포함한 최근 7일을 조회합니다. 예를 들어 기준일이 11월 30일이면 `11월 24일 00:00 이상, 12월 1일 00:00 미만`이 조회 범위입니다.
- `requestedAt DESC, id DESC` 순서의 Cursor 기반 페이징을 사용하며 `size`는 기본 20, 최대 100입니다.
- 응답의 `deliveryResult`는 내부 상태를 `PENDING`, `SUCCESS`, `FAILURE`, `UNKNOWN`으로 묶어 표현합니다.
- 선택 항목인 `deliveryResult`를 전달하면 해당 결과만 조회하며, 생략하면 전체 결과를 조회합니다.
- 다음 페이지는 같은 `deliveryResult`와 응답의 `nextCursor`를 전달합니다. 마지막 페이지는 `hasNext=false`, `nextCursor=null`입니다.
- `(requester_id, requested_at, id)` 복합 인덱스로 요청자 조건, 최근 7일 범위, 최근순 정렬과 Cursor 탐색을 지원합니다.

### DEAD 알림 조회

```http
GET /notifications?status=DEAD&page=0&size=20
```

- 현재는 `DEAD` 상태 조회만 지원합니다.
- `page`는 0 이상, `size`는 1~100입니다.
- 응답에는 `content`, `page`, `size`, `totalElements`, `totalPages`가 포함됩니다.

### DEAD 알림 수동 재처리

```http
POST /notifications/requests/{requestId}/retry
```

알림의 `DEAD → PENDING` 전환과 기존 Outbox의 재발행 준비를 같은 트랜잭션에서 처리합니다. Outbox 준비에 실패하면 알림 상태 변경도 롤백합니다. 존재하지 않는 요청은 `404`, `DEAD`가 아닌 요청은 `409`를 반환합니다.

### 최신 실패 분석 조회

```http
GET /notifications/requests/{requestId}/analysis
```

가장 최근의 장애 유형·심각도·요약·운영자 권장 조치·참조한 대응 매뉴얼과 분석 모드(`AI` 또는 `FALLBACK`)를 반환합니다. 분석이 아직 완료되지 않았거나 실패 이력이 없으면 `404 NOTIFICATION_005`를 반환합니다.

### 주요 오류 코드

| HTTP | 코드 | 의미 |
|---:|---|---|
| 400 | `COMMON_001` | 요청 형식 또는 검증 오류 |
| 404 | `NOTIFICATION_001` | 알림을 찾을 수 없음 |
| 409 | `NOTIFICATION_002` | 같은 요청이 현재 처리 중 |
| 409 | `NOTIFICATION_003` | 같은 requestId에 다른 요청 내용 사용 |
| 409 | `NOTIFICATION_004` | DEAD 상태가 아닌 알림의 수동 재처리 요청 |
| 404 | `NOTIFICATION_005` | 실패 분석 결과가 아직 없음 |
| 500 | `COMMON_002` | 처리되지 않은 서버 오류 |

## 실행 방법

### 요구 환경

- Java 21
- Docker 및 Docker Compose
- Node.js 20 이상: 저장소에 포함된 Mock Send API 실행 시 사용
- OpenAI API 키: 선택 사항. 없으면 LangGraph Agent가 규칙·매뉴얼 기반 fallback으로 동작

### 1. 인프라 실행

```bash
docker compose up -d
docker compose ps
```

MySQL `3306`, Kafka `9092`, Redis `6379`, LangGraph Agent `8090`을 실행합니다. OpenAI 분석을 사용하려면 실행 전에 `OPENAI_API_KEY`를 환경 변수로 설정합니다. API 키는 ChatGPT 구독과 별도로 과금되는 OpenAI API 자격 증명입니다.

### 2. Mock Send API 실행

```bash
node performance/mock-server/server.mjs
```

기본 포트는 `8081`입니다. 지연과 실패를 주입할 수도 있습니다.

```bash
MOCK_DELAY_MS=300 MOCK_FAIL_FIRST=2 MOCK_FAILURE_STATUS=500 \
  node performance/mock-server/server.mjs
```

### 3. 애플리케이션 실행

MySQL 프로필 실행을 권장합니다.

```bash
SPRING_PROFILES_ACTIVE=mysql ./gradlew :api:bootRun
```

별도 설정 없이 실행하면 H2 인메모리 DB를 사용하는 `local` 프로필이 활성화됩니다. Kafka와 Redis, Mock Send API는 두 프로필 모두 필요합니다.

```bash
./gradlew :api:bootRun
```

### 4. 동작 확인

```bash
curl -i -X POST http://localhost:8080/notifications \
  -H 'Content-Type: application/json' \
  -d '{
    "requestId":"order-1001-payment-completed",
    "requesterId":"requester-1",
    "recipient":"user@example.com",
    "channel":"EMAIL",
    "title":"결제 완료",
    "content":"주문 결제가 완료되었습니다."
  }'
```

```bash
curl http://localhost:8080/notifications/requests/order-1001-payment-completed
```

실패가 발생해 분석 이벤트가 처리된 뒤 다음 API로 결과를 확인합니다.

```bash
curl http://localhost:8080/notifications/requests/order-1001-payment-completed/analysis
```

## 설정

주요 설정은 환경변수로 재정의할 수 있습니다.

| 환경변수 | 기본값 | 설명 |
|---|---:|---|
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Kafka broker |
| `KAFKA_CONSUMER_GROUP` | `notification-service` | Consumer group |
| `KAFKA_CONSUMER_CONCURRENCY` | `3` | Consumer 동시성, 기본 파티션 수와 동일 |
| `NOTIFICATION_KAFKA_PARTITIONS` | `3` | 메인·재시도·DLT 알림 토픽 파티션 수 |
| `REDIS_HOST` / `REDIS_PORT` | `localhost` / `6379` | Redis 연결 |
| `MOCK_SEND_BASE_URL` | `http://localhost:8081` | Mock Send API 주소 |
| `MOCK_SEND_CONNECT_TIMEOUT` | `2s` | 연결 제한시간 |
| `MOCK_SEND_READ_TIMEOUT` | `5s` | 응답 대기 제한시간 |
| `NOTIFICATION_PROVIDER_REQUESTS_PER_SECOND` | `200` | 제공자 호출 토큰 버킷의 초당 보충량 |
| `NOTIFICATION_PROVIDER_MAX_CONCURRENT_CALLS` | `30` | 제공자 동시 호출 및 최대 버스트 상한 |
| `NOTIFICATION_KAFKA_LAG_ENABLED` | `true` | 메인 알림 토픽 Consumer lag 관측 활성화 |
| `NOTIFICATION_KAFKA_LAG_WARNING_THRESHOLD` | `1000` | 전체 lag 경고 전환 기준 |
| `NOTIFICATION_KAFKA_LAG_CRITICAL_THRESHOLD` | `5000` | 전체 lag 위험 전환 기준 |
| `NOTIFICATION_KAFKA_LAG_CHECK_INTERVAL` | `10s` | Consumer lag 측정 간격 |
| `NOTIFICATION_RETRY_MAX_COUNT` | `3` | 외부 발송 최대 재시도 횟수 |
| `NOTIFICATION_RETRY_DELAYS` | `1s,5s,15s` | 재시도 간격 |
| `NOTIFICATION_OUTBOX_FIXED_DELAY` | `100ms` | Outbox 폴링 간격 |
| `NOTIFICATION_OUTBOX_BATCH_SIZE` | `500` | 한 번에 처리할 Outbox 수 |
| `NOTIFICATION_OUTBOX_MAX_ATTEMPTS` | `10` | Kafka 발행 최대 시도 횟수 |
| `NOTIFICATION_PROCESSING_TIMEOUT` | `30s` | 멈춘 발송 작업 복구 기준 |
| `NOTIFICATION_WORKER_ENABLED` | `true` | Consumer와 백그라운드 Worker 활성화 |
| `NOTIFICATION_RETENTION_ENABLED` | `false` | 90일 초과 종료 알림 정리 활성화 |
| `NOTIFICATION_RETENTION_PERIOD` | `90d` | 종료 알림 보관 기간 |
| `NOTIFICATION_RETENTION_FIXED_DELAY` | `1d` | 이전 정리 완료 후 다음 실행까지의 간격 |
| `NOTIFICATION_RETENTION_INITIAL_DELAY` | `1m` | 애플리케이션 시작 후 최초 정리까지의 지연 |
| `NOTIFICATION_RETENTION_BATCH_SIZE` | `1000` | 한 배치에서 삭제할 최대 알림 수 |
| `NOTIFICATION_RETENTION_MAX_BATCHES_PER_RUN` | `10` | 한 번의 스케줄 실행에서 처리할 최대 배치 수 |
| `MYSQL_POOL_MAX_SIZE` | `30` | MySQL Hikari 최대 풀 크기 |
| `OPENAI_API_KEY` | 없음 | LangGraph Agent가 사용할 OpenAI API 키. 저장소에 커밋하지 않음 |
| `OPENAI_MODEL` | `gpt-6.3-astra` | 구조화된 실패 분석에 사용할 모델 |
| `AI_ENABLED` | `true` | LLM 분석 활성화. 키가 없으면 자동으로 fallback 사용 |
| `ANALYSIS_TIMEOUT_SECONDS` | `12` | Agent 전체 분석 제한시간 |

Actuator의 `/actuator/metrics`에서 `notification.provider.calls.active`, `notification.provider.calls.waiting`, `notification.kafka.consumer.lag.total`, `notification.kafka.consumer.lag.max`, `notification.kafka.consumer.lag.state`를 조회할 수 있습니다. lag 상태는 관측 불가 `-1`, 정상 `0`, 경고 `1`, 위험 `2`이며 임계치가 바뀌는 순간 로그와 `notification.kafka.consumer.lag.threshold.transitions` 카운터를 남깁니다. 경고·위험 로그를 운영 알림 시스템에 연결하면 적체 대응 신호로 사용할 수 있습니다.

## 테스트와 성능 검증

### 자동화 테스트

```bash
./gradlew test
```

도메인 상태 전이, 재시도 정책, 멱등성 AOP, HTTP 응답 분류, Kafka Producer/Consumer, Outbox 트랜잭션과 저장소, 복구 스케줄러, API 예외 응답을 단위·통합 테스트로 검증합니다.

### 최근 7일 조회 실행 계획

MySQL 8.4.13에 100,000건을 저장하고 요청자 한 명의 최근 7일 데이터 119건을 `LIMIT 21`로 조회했습니다. `(requester_id, requested_at, id)` 인덱스 추가 전후의 `EXPLAIN ANALYZE` 결과는 다음과 같습니다.

| 조회 | 인덱스 적용 전 | 인덱스 적용 후 |
|---|---|---|
| 첫 페이지 | 전체 100,000행 스캔·정렬, 약 `33.2ms` | 역방향 Index Range Scan으로 21행 조회, 약 `0.11ms` |
| Cursor 다음 페이지 | 전체 100,000행 스캔·정렬, 약 `32.8ms` | Cursor 범위 Index Range Scan으로 21행 조회, 약 `0.12ms` |

인덱스 적용 후 별도 정렬 없이 요청자와 날짜 범위에서 바로 최근순으로 읽었습니다. 측정 시간은 로컬 단일 실행 결과이므로 절대 성능보다는 실행 계획과 조회 행 수의 변화를 판단 근거로 사용합니다. 재현 쿼리는 [`performance/mysql/notification-history-explain.sql`](./performance/mysql/notification-history-explain.sql)에 있습니다.

Offset과 Cursor의 깊은 페이지 차이도 별도로 검증했습니다. 50만 건에서 앞의 20만 건을 지난 페이지를 조회했을 때, 인덱스 적용 후 Offset은 약 `262~318ms`가 걸렸고 Cursor는 Index Range Scan으로 20건만 읽어 약 `0.2~2.6ms`가 걸렸습니다. 실행 계획과 재현 방법은 [알림 조회 페이지네이션 성능 비교](./performance/results/notification-history-pagination-benchmark.md)에 정리했습니다.

상태 비율을 성공 95%, 처리 중 4%, 실패 0.8%, 결과 불명 0.2%로 구성한 50만 건에서도 필터별 실행 계획을 비교했습니다. `(requester_id, status, requested_at, id)` 인덱스와 상태별 제한 조회를 함께 적용해, 여러 상태를 묶는 처리 중·실패 필터의 중간 결과를 첫 페이지와 Cursor 다음 페이지 모두 최대 40건으로 제한했습니다. 실패 조회는 첫 페이지 `4.58ms → 0.677ms`, 다음 페이지 `8.36ms → 0.671ms`로 감소했으며, 단일 상태 필터는 기존 조회를 유지했습니다. 재현 조건과 전체 결과는 [알림 내역 상태 필터 성능 비교](./performance/results/notification-history-status-filter-benchmark.md)에 정리했습니다.

### k6 시나리오

```bash
# 고유 requestId 등록 처리량
RATE=200 DURATION=30s PRE_ALLOCATED_VUS=20 MAX_VUS=100 \
  ./performance/k6/run.sh unique-registration

# 같은 requestId 동시 요청의 멱등성
VUS=50 ITERATIONS_PER_VU=1 \
  ./performance/k6/run.sh idempotency

# 등록부터 SENT까지 종단 처리
VUS=10 ITERATIONS=100 MAX_WAIT_SECONDS=30 \
  ./performance/k6/run.sh delivery

# 6,000건 등록 후 실제 발송 처리량과 requested_at → sent_at 지연 측정
RATE=200 DURATION=30s TOTAL_REQUESTS=6000 MAX_WAIT_SECONDS=300 \
  ./performance/k6/run-delivery-throughput.sh
```

현재 등록 성능 테스트의 성공 기준은 실패율 1% 미만, p95 500ms 미만, dropped iteration 0건입니다. 200 RPS, 30초 후속 측정에서 6,000건을 드롭 없이 처리했고 p95는 초기 측정의 `64.9ms`에서 `22.5ms`로 감소했습니다. 리포트에 Git commit과 자원 사용량이 포함되지 않아 이 차이를 특정 변경 하나의 효과로 단정하지는 않습니다.

대량 종단 측정은 k6로 고유한 이메일 알림을 등록한 뒤 MySQL의 상태 집계만 주기적으로 확인하므로, 요청별 상태 API 폴링 부하가 발송 처리량에 섞이지 않습니다. 모든 알림이 종료 상태가 되면 저장된 `requested_at`, `sent_at`으로 발송 성공 건수, 전체 배치 완료 시간, 등록 종료 후 적체 해소 시간, 초당 발송 완료량과 p50·p95·p99 지연을 출력합니다. Mock API의 `/health` 응답에는 측정 당시의 지연·실패 설정이 포함됩니다.

외부 발송 응답을 50ms로 고정한 로컬 측정에서, Consumer 3개는 이메일 알림 6,000건을 발송하는 데 `137.251초`가 걸렸습니다. 토픽 파티션과 Consumer를 30개로 확장하고 DB 풀을 60개로 조정하자 처리량은 `43.716 → 199.879건/초`, 전체 완료 시간은 `137.251 → 30.018초`, 접수부터 발송까지의 p95는 `99.012 → 2.169초`로 개선됐습니다.

제공자 한도 200 RPS·동시 호출 30개와 lag 관측을 적용한 동일 조건 재측정에서는 처리량 `190.485건/초`, 전체 완료 `31.499초`, 접수→발송 p95 `2.572초`였습니다. 6,000건 모두 DB `SENT`와 제공자 고유 발송 6,000건으로 일치했고 실패·드롭·멱등 재생은 0건이었습니다. 보호 장치로 처리량이 4.7% 감소했지만 초기 구성 대비 4.36배를 유지했습니다. 측정 조건과 해석은 [알림 접수부터 발송까지 종단 성능 측정](./performance/results/delivery-throughput-benchmark.md)에 정리했습니다.

측정 범위, 병목 가설, 코드 변경, 1,000 RPS 한계 실험과 해석은 [알림 발송 API 성능 개선 과정](./docs/알림발송_API_성능개선과정.md)을 참고해 주세요.

## 프로젝트 구조와 기술 스택

### 모듈 구조

```text
notification-service
├── ai-agent
│   ├── app                     # LangGraph, Kafka worker, FastAPI
│   ├── runbooks                # 장애 유형별 운영 대응 매뉴얼
│   └── tests                   # 규칙 분류·RAG·직렬화 테스트
├── modules
│   ├── api
│   │   ├── notification       # REST Controller, API DTO
│   │   └── global             # 공통 응답과 예외 처리
│   ├── core
│   │   ├── application        # 유스케이스와 서비스
│   │   ├── port               # 입력/출력 Port
│   │   ├── entity             # 알림 도메인과 상태 전이
│   │   └── outbox             # Outbox 도메인
│   └── infra
│       ├── persistence        # JPA Entity, Repository Adapter
│       ├── kafka              # Producer, Consumer, Retry Topic
│       ├── redis              # 등록 멱등성 AOP
│       ├── notification       # Mock Send API Adapter와 복구 Scheduler
│       └── outbox             # Outbox Dispatcher
├── performance
│   ├── k6                     # 등록·멱등성·종단 발송 시나리오와 결과
│   └── mock-server            # 실패와 지연을 주입할 수 있는 로컬 Mock API
├── compose.yml
├── build.gradle
└── settings.gradle
```

`core`는 JPA, Kafka, Redis, HTTP 클라이언트 타입을 직접 참조하지 않습니다. `api`는 입력 Port를 통해 유스케이스를 호출하고, `infra`는 출력 Port를 JPA·Kafka·Redis·HTTP로 구현합니다. 메시지 브로커나 외부 API가 바뀌어도 핵심 정책의 수정 범위를 줄이기 위한 Port/Adapter 구조입니다.

### 기술 스택

| 구분 | 기술 |
|---|---|
| Language | Java 21, Python 3.12 |
| Framework | Spring Boot 4.1.2, LangGraph 1.x, FastAPI |
| Database | MySQL 8.4, H2 |
| Persistence | Spring Data JPA |
| Message Queue | Apache Kafka 4.1 |
| Cache/Lock | Redis 7 |
| HTTP Client | Spring `RestClient`, JDK HttpClient |
| AI | OpenAI API 선택 연동, 로컬 매뉴얼 기반 2-step RAG |
| Test | JUnit 5, AssertJ, Mockito, Spring Test, pytest |
| Load Test | k6 |

## 설계 판단과 한계

### Transactional Outbox를 선택한 이유

DB 커밋 후 Kafka를 직접 호출하는 방식은 DB에는 알림이 있지만 이벤트는 없는 상태를 자동 복구하기 어렵습니다. 분산 트랜잭션으로 DB와 Kafka를 한 번에 묶는 대신, 같은 로컬 트랜잭션에 Outbox를 저장하고 별도 Dispatcher가 발행하는 방식을 선택했습니다.

이 방식은 **이벤트 유실 가능성을 줄이지만 중복 발행 가능성은 남습니다.** Kafka 발행 성공 후 `PUBLISHED` 저장 전에 프로세스가 종료될 수 있기 때문입니다. Consumer의 DB 조건부 선점이 이 중복을 방어합니다.

### Thin Event를 선택한 이유

Kafka 이벤트에는 `requestId`만 담고 발송 시 최신 데이터를 DB에서 읽습니다. 이벤트 스키마와 개인정보 노출을 줄이고 재처리 시 동일한 DB 상태를 기준으로 판단할 수 있습니다. 대신 매 소비마다 DB 조회가 필요하므로 Kafka만으로 처리하는 구조보다 DB 부하가 커질 수 있습니다.

### 외부 호출과 트랜잭션을 분리한 이유

발송 권한 선점, 외부 HTTP 호출, 결과 저장을 각각 분리했습니다. 외부 API가 느릴 때 DB 트랜잭션과 커넥션을 오래 점유하지 않기 위해서입니다. 그 대가로 선점 후 프로세스가 종료되는 중간 상태가 생길 수 있어 `processingStartedAt`과 복구 스케줄러가 필요합니다.

### 아카이빙과 파티셔닝을 적용하지 않은 이유

현재 요구사항에는 90일이 지난 알림을 감사 목적으로 장기 보관해야 한다는 조건이 없어 별도 저장소로 아카이빙하지 않고 종료 알림과 Outbox를 영구 삭제합니다. 법적 보존이나 통계 요구가 생기면 삭제 전에 Object Storage 또는 이력 전용 테이블로 옮기는 방식을 검토합니다.

현재 데이터 규모에서는 복합 인덱스와 배치 삭제로 조회·정리 범위를 제한할 수 있어 파티셔닝을 적용하지 않았습니다. 데이터가 수천만 건 이상 누적되어 배치 삭제 비용이나 인덱스 크기가 운영 기준을 넘으면 `requested_at`의 월 단위 Range Partition을 후보로 검토합니다. MySQL 파티션 테이블의 Unique Key는 파티션 키를 포함해야 하므로 기존 `request_id` 유일성 보장과 스키마 변경 영향을 함께 검증해야 합니다.

### 현재 보장하지 않는 것

- 외부 시스템까지 포함한 exactly-once 발송은 보장하지 않습니다.
- `DELIVERY_UNKNOWN`을 자동 판정할 외부 결과 조회 API나 Webhook은 구현하지 않았습니다.
- `DEAD` 발생 시 담당자에게 보내는 운영 알림과 관리 UI는 구현하지 않았습니다.
- Agent는 운영자 권장 조치만 제공하며 자동 복구와 재발송 명령을 실행하지 않습니다.
- Circuit Breaker는 적용하지 않았습니다.
- 성능 결과는 로컬 단일 환경의 단기 테스트이며 장시간 soak test와 CPU·GC 관측은 추가로 필요합니다.
- `requestId`당 하나의 Outbox 행을 재사용하므로 재발행할 때 이전 발행 시도 횟수와 완료 시각이 초기화됩니다. 발행 이력을 감사 목적으로 보존하려면 발행 시도별 Outbox 행 또는 별도 이력 테이블이 필요합니다.

### 실제 운영 환경이라면 추가할 것

- 외부 API의 멱등키 보존 기간 계약과 발송 결과 조회 API
- Prometheus/Grafana 기반 API p95·p99, Hikari pool, Kafka lag, 재시도·DEAD 대시보드와 경보 연동
- Circuit Breaker와 jitter가 포함된 backoff
- 개인정보 마스킹과 법적 요구사항별 보관 기간 세분화
- 다중 정리 Worker 환경의 `SKIP LOCKED` 선점과 삭제 처리량 모니터링
- DEAD 운영 알림, 원인별 필터와 수동 재처리 감사 로그
