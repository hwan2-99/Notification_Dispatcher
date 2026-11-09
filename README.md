# 알림 발송 시스템

클라이언트의 알림 발송 요청을 저장하고 Kafka를 통해 비동기로 처리하는 알림 서비스입니다.

1주차 목표인 알림 등록 API, Kafka Producer/Consumer, 멱등성 처리, Mock 발송, 상태 저장을 구현했습니다. 

### 기능 요구사항

- `POST /notifications`로 알림 발송 요청을 등록한다.
- 등록한 알림은 Kafka 이벤트로 발행한다.
- Consumer는 이벤트를 소비해 Mock 알림을 발송한다.
- 발송 결과를 콘솔 로그로 확인할 수 있다.
- 알림의 요청 시각, 발송 시각, 상태를 DB에 저장한다.

### 비기능 요구사항

- 같은 요청이 반복되어도 알림 레코드가 중복 생성되지 않아야 한다.
- 동시에 같은 요청이 들어와도 하나의 요청만 처리해야 한다.
- DB 트랜잭션이 롤백된 이벤트는 Kafka로 발행하지 않아야 한다.
- API 등록과 실제 발송을 분리해 발송 처리 속도가 API 응답을 지연시키지 않아야 한다.

### 1주차 구현 체크리스트

- [x] 알림 등록 API (`POST /notifications`)
- [x] Kafka Producer
- [x] Kafka Consumer
- [x] Redis와 DB를 이용한 멱등성 처리
- [x] Mock send 콘솔 로그
- [x] H2 알림 상태 저장

## 2. 기술 스택

| 구분 | 기술 |
|---|---|
| Language | Java 21 |
| Framework | Spring Boot 4.1.2 |
| Database | H2, MySQL 8.4 |
| Persistence | Spring Data JPA |
| Message Queue | Apache Kafka 4.1 |

## 3. 아키텍처

### 모듈 구조

```text
notification-service
├── modules
│   ├── api
│   │   ├── notification      # Controller, API DTO
│   │   └── global            # 공통 응답, 예외 처리
│   ├── core
│   │   ├── application       # 유스케이스와 서비스
│   │   ├── port              # 입력/출력 Port
│   │   ├── entity            # 도메인 객체
│   │   └── event             # 알림 이벤트
│   └── infra
│       ├── persistence       # JPA Entity, Repository Adapter
│       ├── kafka             # Producer, Consumer
│       ├── redis             # 멱등성 AOP
│       └── notification      # Mock Sender
├── compose.yml
├── build.gradle
└── settings.gradle
```

- `core`는 `api`, `infra`를 참조하지 않습니다.
- `api`는 core의 입력 Port를 통해 알림을 등록합니다.
- `infra`는 core의 출력 Port를 JPA, Kafka, Redis로 구현합니다.
- 실행 모듈인 `api`가 런타임에 `infra`를 조립합니다.

core에는 Spring의 서비스와 트랜잭션 추상화만 남아 있으며 JPA, Kafka, Redis 타입은 포함하지 않았습니다.

## 4. 구현 내용

### 알림 등록 API

요청 DTO는 필수값과 길이를 검증한 뒤 core의 `RegisterNotificationCommand`로 변환합니다. 알림은 최초 등록 시 `PENDING` 상태로 생성됩니다.

```text
POST /notifications
```

| 필드 | 필수 | 제약 |
|---|---:|---|
| `requestId` | O | 최대 100자, 클라이언트가 생성한 고유 요청 ID |
| `recipient` | O | 최대 255자 |
| `channel` | O | `EMAIL`, `SMS`, `PUSH` |
| `title` | X | 최대 200자 |
| `content` | O | 최대 2,000자 |

### Kafka Producer와 Consumer

- 토픽: `notification.requested.v1`
- 파티션: 3개
- Kafka Key: `requestId`
- 이벤트 본문에는 `requestId`만 전달하고, Consumer가 DB에서 발송 정보를 조회하는 Thin Event 방식을 사용합니다.
- Producer는 DB 트랜잭션이 커밋된 후 이벤트를 발행합니다.
- Consumer는 `requestId`로 알림을 조회하고 Mock 발송을 수행합니다.
- Consumer는 `PENDING → PROCESSING` 조건부 UPDATE에 성공한 경우에만 발송합니다.
- 이미 다른 Consumer가 선점했거나 `SENT`인 알림은 다시 발송하지 않습니다.

#### DB 저장과 Kafka 발행의 원자성 한계

알림 정보는 DB 트랜잭션이 커밋된 이후 Kafka에 비동기로 발행합니다. 따라서 DB에는 알림이 `PENDING`으로 저장됐지만 Kafka 발행이 실패해 Consumer가 이벤트를 받지 못하는 상태가 발생할 수 있습니다.
현재는 `KafkaTemplate.send()`의 비동기 결과를 확인하고, 발행에 실패한 `requestId`와 토픽, 예외 정보를 로그로 남겨 누락된 요청을 추적할 수 있도록 했습니다. 발행 성공 시에도 `requestId`, 파티션, 오프셋을 기록합니다. 다만 로그 기록만으로 자동 복구되지는 않기 때문에 추적한 로그를 이용해 복구하는 로직을 추가할 예정입니다.
Mock 발송 로그는 다음 형식으로 출력됩니다.

```text
[MOCK NOTIFICATION SENT] requestId=order-1001-payment-completed, recipient=user@example.com, channel=EMAIL, content=주문 결제가 완료되었습니다.
```

### 알림 상태 전이

현재 다음 상태 전이를 지원합니다.

```text
PENDING ── 원자적 선점 ──> PROCESSING ── 발송 성공 ──> SENT
```

- 등록 시 `requestedAt`을 저장합니다.
- DB 조건부 UPDATE에 성공한 Consumer만 `PROCESSING` 상태를 선점합니다.
- 발송 성공 시 `sentAt`을 저장합니다.
- 이미 `SENT`이면 `markAsSent()`가 상태와 시각을 변경하지 않습니다.
- `PROCESSING` 상태가 아니면 `SENT`로 전이할 수 없습니다.
- 선점과 Mock 발송은 같은 트랜잭션에서 처리하므로 발송 도중 예외가 발생하면 상태가 `PENDING`으로 롤백됩니다.

### 멱등성 처리

멱등성은 Redis와 DB의 두 단계로 처리합니다.

```text
1차: Redis SET NX + TTL
2차: notifications.request_id UNIQUE
```

#### Redis

- 키: `notification:register:{requestId}`
- TTL: 5분
- 최초 요청만 core 서비스로 전달합니다.
- 중복 키가 존재하면 `409 Conflict`를 반환합니다.
- 서비스 실행에 실패하면 Redis 키를 삭제해 재시도를 허용합니다.

#### DB

- `request_id`에 UNIQUE 제약조건을 적용했습니다.
- `existsByRequestId()`는 빠른 사전 검증 용도입니다.
- 동시에 요청이 들어오는 경쟁 상황은 DB UNIQUE 제약조건이 최종 방어합니다.
- `DataIntegrityViolationException`은 `DUPLICATE_NOTIFICATION` 비즈니스 오류로 변환합니다.

#### 기존 중복 응답 방식의 한계와 개선

초기 구현은 Redis 키가 존재하는 모든 재요청을 `409 Conflict`로 차단했습니다. 이 방식은 중복 저장을 막을 수 있지만, 최초 요청이 DB에 정상 접수된 뒤 응답 전달 과정에서 네트워크가 끊기면 클라이언트가 기존 알림의 ID와 상태를 확인할 수 없다는 한계가 있습니다. 또한 같은 `requestId`에 동일한 내용이 들어온 경우와 다른 내용이 들어온 경우를 구분하지 못했습니다.

이 한계를 보완하기 위해 Redis 키는 등록 처리 중인 동일 요청의 동시 실행을 막는 잠금으로 사용하는 방식으로 변경하고, 처리가 끝나면 성공 여부와 관계없이 삭제하도록 변경했습니다. 잠금이 해제된 이후의 재요청은 DB에 저장된 알림과 요청 내용을 비교해 다음과 같이 처리합니다.

- 동일한 `requestId`와 동일한 요청 내용이면 새 알림과 이벤트를 생성하지 않고 기존 접수 결과를 반환합니다.
- 동일한 `requestId`에 다른 요청 내용이 들어오면 멱등키가 잘못 재사용된 것으로 판단해 `409 Conflict`를 반환합니다.
- 최초 접수 결과와 현재 상태는 `GET /notifications/requests/{requestId}`로 조회할 수 있습니다.
- Redis TTL 5분은 애플리케이션이 비정상 종료되어 잠금 키를 삭제하지 못한 경우를 위한 만료 시간입니다.

#### Consumer 발송 선점

Kafka의 중복 전달과 동시 소비에 대비해 발송 전에 DB 상태를 원자적으로 선점합니다.

```sql
UPDATE notifications
SET status = 'PROCESSING'
WHERE request_id = ?
  AND status = 'PENDING';
```

- 변경된 행이 `1`이면 해당 Consumer가 발송 권한을 얻습니다.
- 변경된 행이 `0`이면 다른 Consumer가 처리 중이거나 이미 완료한 알림이므로 정상 종료합니다.
- 조회 후 상태 변경이 아니라 조건부 UPDATE 한 번으로 경쟁 조건을 방지합니다.

## 5. 주요 설계 의사결정

### requestId를 멱등성 키로 선택

- 서버가 생성하는 `notificationId`는 클라이언트 재시도마다 새로 만들어져 같은 요청을 판별할 수 없습니다.
- 내용 해시는 동일한 내용을 의도적으로 재발송하는 경우까지 중복으로 판단할 수 있습니다.
- 클라이언트가 생성한 `requestId`는 재시도에서도 같은 값을 유지할 수 있어 요청의 의도가 가장 명확합니다.
- 대신 클라이언트가 고유한 값을 제공해야 하므로 필수값으로 검증하고 누락 시 `400`을 반환합니다.

### Redis만 사용하지 않고 DB UNIQUE를 함께 사용

- Redis는 DB 접근 전에 중복 요청을 빠르게 차단할 수 있습니다.
- Redis 키 만료나 장애만으로는 영구적인 중복 방지를 보장할 수 없습니다.
- DB UNIQUE를 최종 기준으로 두어 Redis TTL 이후에도 같은 `requestId`가 저장되지 않게 했습니다.

### 단일 모듈 대신 모듈러 모놀리스 선택

- Producer와 Consumer를 바로 별도 서비스로 분리하면 배포와 운영 복잡도가 먼저 증가합니다.
- 추후 처리량과 장애 격리가 필요하면 Consumer를 별도 실행 모듈로 분리할 수 있습니다.

### Consumer 선점과 트랜잭션 범위

- `PENDING → PROCESSING` 선점과 Mock 발송, `SENT` 저장을 하나의 트랜잭션에서 처리합니다.
- 발송 실패 시 선점 상태도 롤백되므로 다시 처리할 수 있습니다.
- 현재 Mock 발송은 처리 시간이 짧아 이 방식을 선택했습니다.
- 실제 외부 API가 느리다면 긴 DB 트랜잭션을 피하기 위해 별도 선점 트랜잭션과 만료 복구 정책이 필요합니다.
- 외부 발송 성공 후 DB 커밋이 실패하는 문제는 외부 API에도 `requestId`를 멱등성 키로 전달해 보완해야 합니다.

## 6. 셀프 리뷰

이번 구현에서는 API를 빠르게 만드는 것보다 중복 요청과 트랜잭션 경계를 먼저 명확히 하는 데 집중했습니다. Redis는 등록 중복을 빠르게 차단하고 DB UNIQUE는 최종 데이터 정합성을 보장하도록 역할을 나눴습니다. Consumer에서는 `PENDING → PROCESSING` 조건부 UPDATE로 발송 권한을 선점해 동시 중복 발송을 방지했습니다. 또한 Kafka를 사용한다는 이유만으로 결합도가 자동으로 낮아지는 것은 아니라고 판단해, core가 JPA·Kafka·Redis를 직접 알지 않도록 멀티모듈과 Port/Adapter 구조를 적용했습니다.
