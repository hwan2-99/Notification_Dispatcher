# 알림 발송 API 성능 개선 과정

이 문서는 `POST /notifications` 등록 API에 부하를 주면서 확인한 병목 가설, 변경 내용, 결과와 한계를 정리합니다. 성능 수치만 제시하기보다 **어떤 문제를 의심했고, 무엇을 바꿨으며, 결과를 어디까지 해석할 수 있는지** 남기는 것을 목표로 합니다.

## 1. 측정 대상과 성공 기준

### 측정 대상

- API: `POST /notifications`
- 시나리오: 매 요청마다 새로운 `requestId`를 사용하는 알림 등록
- 부하 모델: k6 `constant-arrival-rate`
- 기본 실행 시간: 30초
- 저장소: MySQL
- 연동 구성: Redis, Kafka, Mock Send API

등록 API의 `202 Accepted`는 실제 발송 완료가 아니라 `notifications`와 `notification_outbox`가 DB 트랜잭션에 저장된 시점입니다. 따라서 이 테스트가 직접 측정하는 범위는 **등록 요청 접수 지연시간**입니다. Kafka 소비부터 Mock Send API 호출, `SENT` 완료까지의 시간은 `delivery.js` 시나리오의 대상이며 현재 저장된 HTML 결과에는 포함되지 않습니다.

### 성공 기준

```javascript
thresholds: {
  registration_failures: ['rate<0.01'],
  registration_duration: ['p(95)<500'],
  dropped_iterations: ['count==0'],
}
```

| 지표 | 기준 | 의미 |
|---|---:|---|
| 등록 실패율 | 1% 미만 | HTTP 상태, 공통 응답, requestId 검증을 모두 통과해야 함 |
| 등록 응답 p95 | 500ms 미만 | 전체 요청의 95%가 500ms 안에 접수돼야 함 |
| dropped iteration | 0건 | k6가 목표 RPS에 맞춰 모든 요청을 시작해야 함 |

`registration_failures=0`이어도 dropped iteration이 있으면 목표 RPS를 처리했다고 볼 수 없습니다. 애플리케이션이 받은 요청은 성공했지만, 부하 생성기가 예정한 요청을 모두 시작하지 못했다는 의미이기 때문입니다.

## 2. 테스트 도구

저장소에 세 가지 k6 시나리오를 두었습니다.

| 스크립트 | 확인 목적 |
|---|---|
| `unique-registration.js` | 서로 다른 requestId 등록 처리량과 응답시간 |
| `idempotency.js` | 같은 requestId의 동시 요청이 한 건으로 수렴하는지 검증 |
| `delivery.js` | 등록부터 최종 `SENT`까지 종단 지연시간 검증 |

Mock Send API는 `performance/mock-server/server.mjs`로 실행하며 응답 지연, 최초 N회 실패, 실패 상태 코드를 환경변수로 주입할 수 있습니다.

## 3. 기준 성능

### 20 RPS 확인

첫 테스트에서는 15초 동안 300건을 처리했습니다.

| 목표 RPS | 처리 요청 | 실제 RPS | dropped | 평균 | p95 | p99 | 실패율 |
|---:|---:|---:|---:|---:|---:|---:|---:|
| 20 | 300 | 20.0 | 0 | 12.5ms | 20.3ms | 41.6ms | 0% |

낮은 부하에서 시나리오와 응답 검증이 정상 동작하는 것을 먼저 확인했습니다.

### 200 RPS 초기 측정

| 목표 RPS | 처리 요청 | 실제 RPS | dropped | 평균 | p95 | p99 | 실패율 |
|---:|---:|---:|---:|---:|---:|---:|---:|
| 200 | 6,001 | 199.6 | 0 | 24.2ms | 64.9ms | 225.1ms | 0% |

성공 기준은 이미 통과했지만 부하가 증가하면서 평균과 p95가 20 RPS 결과보다 상승했습니다. 또한 API 요청이 끝난 뒤 같은 애플리케이션에서 Outbox 발행, Kafka 소비, 외부 호출, 상태 저장이 함께 실행되어 DB와 로그 I/O를 경쟁하는 구조였습니다.

## 4. 병목 가설

코드 경로를 기준으로 다음 병목을 우선 의심했습니다.

### 가설 1. Outbox의 건별 DB 왕복

기존 Outbox 배치가 N건을 가져오면 다음 작업을 건별로 수행했습니다.

```text
발행 후보 ID 조회 1회
→ ID마다 조건부 선점 UPDATE N회
→ 선점 성공 항목 재조회 N회
→ Kafka 발행 성공 결과 UPDATE N회
```

배치가 커질수록 DB 호출 수가 선형으로 증가하고, 등록 트랜잭션과 같은 커넥션 풀을 경쟁합니다.

### 가설 2. 발송 성공 경로의 불필요한 SELECT

외부 발송 성공 후 알림을 다시 조회하고 도메인 객체를 변경해 저장했습니다. 성공 결과는 `requestId`와 현재 상태가 `PROCESSING`인지 확인하면 되므로 읽기 없이 조건부 UPDATE할 수 있습니다.

### 가설 3. 성공 건별 INFO 로그

Kafka 발행과 외부 발송이 성공할 때마다 INFO 로그를 기록했습니다. 처리량이 높아질수록 로그 포맷팅과 콘솔 I/O가 애플리케이션 작업과 경쟁할 수 있습니다.

### 가설 4. 기본 커넥션 풀과 Consumer 직렬 처리

기본 Hikari 풀 크기와 단일 Consumer 동시성으로는 API 등록, Outbox, Consumer 상태 변경, 복구 스케줄러가 동시에 DB를 사용할 때 대기가 발생할 수 있습니다. Kafka 토픽은 파티션이 3개인데 Consumer 동시성이 이를 활용하지 못하고 있었습니다.

## 5. 적용한 개선

### 5.1 Outbox 선점과 완료를 벌크 처리

변경 전에는 ID마다 `claim → findById → markPublished`를 호출했습니다. 변경 후에는 다음 네 단계로 고정했습니다.

```text
발행 후보 ID 조회
→ IN 절 벌크 선점
→ 이번 작업이 선점한 항목 일괄 조회
→ 성공 항목 벌크 완료
```

같은 `processingStartedAt`을 선점 토큰으로 사용해 이번 작업이 실제로 선점한 항목만 조회하고 완료합니다. 다른 Worker가 먼저 처리한 행은 상태 조건에 맞지 않아 변경되지 않습니다.

### 5.2 Kafka 발행을 배치 내 병렬 요청

선점한 Outbox를 `CompletableFuture`로 모두 발행하고 `allOf`로 결과를 모은 뒤 성공 목록을 한 번에 `PUBLISHED` 처리했습니다. 실패 항목은 원인과 시도 횟수를 보존하기 위해 개별적으로 `RETRY_WAIT` 또는 `DEAD` 처리합니다.

순서 보장이 필요한 알림은 같은 `requestId`를 Kafka key로 사용해 같은 파티션으로 보내지만, 서로 다른 요청 간 전체 순서는 요구사항으로 두지 않았습니다.

### 5.3 발송 성공을 직접 조건부 UPDATE

```sql
UPDATE notifications
SET status = 'SENT', sent_at = :sentAt, ...
WHERE request_id = :requestId
  AND status = 'PROCESSING'
  AND processing_attempt_id = :processingAttemptId;
```

성공 경로의 SELECT와 엔티티 변환을 제거했습니다. 선점마다 UUID 기반 `processingAttemptId`를 저장하고 결과 반영 조건에도 포함해, 복구 후 다른 Consumer가 재선점한 상태를 이전 작업의 늦은 결과가 변경하지 못하게 했습니다. 실패 결과는 재시도 횟수와 오류 정책을 도메인에서 계산해야 하므로 현재 선점 ID가 일치하는 행을 잠근 뒤 도메인 상태 전이를 적용합니다.

### 5.4 풀·배치·동시성 조정

| 설정 | 변경 전 | 변경 후 |
|---|---:|---:|
| Hikari 최대 풀 | 기본값 | 30 |
| Hikari 최소 idle | 기본값 | 10 |
| 커넥션 대기 제한 | 기본값 | 3초 |
| Kafka Consumer concurrency | 기본값 | 3 |
| Outbox polling | 1초 | 100ms |
| Outbox batch size | 100 | 500 |

풀 크기와 병렬성은 무조건 높인 것이 아니라 현재 Kafka 파티션 수 3개와 로컬 MySQL 환경에서 처리 경로가 동시에 실행되는 점을 기준으로 정했습니다. Outbox 폴링을 빠르게 하면 빈 조회와 DB 부하가 늘 수 있어 운영 환경에서는 지표를 보고 다시 조정해야 합니다.

### 5.5 성공 로그 레벨 조정

Kafka 발행 성공과 Mock Send 성공 로그를 INFO에서 DEBUG로 낮췄습니다. 실패 로그에는 `requestId`, HTTP 상태, 경과시간과 예외를 계속 남겨 추적 가능성을 유지했습니다.

### 5.6 API와 Worker 비교가 가능한 실행 옵션

`NOTIFICATION_WORKER_ENABLED`로 Consumer, Outbox Dispatcher, 재시도·복구 스케줄러를 끌 수 있게 했습니다. API-only 결과와 전체 처리 결과를 비교해 Worker의 자원 경쟁이 등록 API에 주는 영향을 확인하기 위한 진단 옵션입니다.

## 6. 200 RPS 후속 측정 결과

| 구분 | 처리 요청 | 실제 RPS | dropped | 평균 | p95 | p99 | 실패율 |
|---|---:|---:|---:|---:|---:|---:|---:|
| 초기 측정 | 6,001 | 199.6 | 0 | 24.2ms | 64.9ms | 225.1ms | 0% |
| 후속 측정 | 6,000 | 199.8 | 0 | 15.8ms | 22.5ms | 241.4ms | 0% |

### 변화

- 평균 응답시간: `24.2ms → 15.8ms`, 약 **34.8% 감소**
- p95 응답시간: `64.9ms → 22.5ms`, 약 **65.3% 감소**
- 처리량: 두 테스트 모두 목표 200 RPS 유지
- 실패율과 dropped iteration: 두 테스트 모두 0
- p99: `225.1ms → 241.4ms`로 소폭 증가

p95와 평균은 개선됐지만 p99는 좋아지지 않았습니다. 대부분의 요청은 빨라졌지만 일부 긴 요청의 원인을 제거했다고 말할 수는 없습니다. GC, 커넥션 대기, DB 쿼리 지연 같은 자원 지표가 함께 수집되지 않아 p99 원인은 현재 결과만으로 특정할 수 없었습니다.

또한 리포트에는 실행 당시 Git commit과 인프라 자원 설정이 기록돼 있지 않습니다. 따라서 두 실행 사이의 상관관계는 확인할 수 있지만, 위 차이를 특정 코드 변경 하나의 효과로 분리해서 주장하지 않습니다. 개별 대안은 뒤의 1,000 RPS 실험 결과와 코드 경로를 함께 보고 채택 여부를 판단했습니다.

## 7. 1,000 RPS 한계 탐색과 대안 비교

200 RPS 통과 후 목표를 1,000 RPS로 올려 구조별 차이를 확인했습니다. 아래 실행은 모두 30초 목표이므로 `처리 요청 + dropped ≈ 30,000`입니다.

| 실험 | 처리 요청 | 실제 RPS | dropped | 평균 | p95 | 해석 |
|---|---:|---:|---:|---:|---:|---|
| final | 26,124 | 813.5 | 3,877 | 1,703.0ms | 2,473.5ms | 전체 구성 기준 |
| insert-first | 25,219 | 780.6 | 4,782 | 2,086.8ms | 사전 조회 제거 가설이 이 실행에서는 악화 |
| direct-update | 27,520 | 863.6 | 2,481 | 1,612.7ms | 발송 성공 SELECT 제거 후 p95가 가장 낮음 |
| split-worker | 24,596 | 737.4 | 5,407 | 2,667.7ms | 같은 테스트 장비에서 프로세스 분리만으로는 악화 |
| API-only | 28,708 | 895.0 | 1,293 | 1,262.3ms | 처리량과 dropped는 가장 좋지만 등록 경로 자체도 목표 미달 |

### insert-first를 채택하지 않은 이유

새로운 requestId가 대부분이라면 기존 알림 SELECT를 생략하고 먼저 INSERT하는 방법을 생각할 수 있습니다. 그러나 단순히 UNIQUE 예외를 잡는 방식은 다음 문제가 있습니다.

- JPA 트랜잭션이 rollback-only가 된 뒤 같은 트랜잭션에서 기존 결과를 읽기 어렵습니다.
- 같은 requestId에 다른 payload가 들어온 충돌인지 비교해야 합니다.
- 해당 실행에서는 처리량과 p95, dropped가 모두 기준 실험보다 나빴습니다.

따라서 현재는 조회 우선 흐름을 유지했습니다. 향후 다시 시도한다면 MySQL native upsert와 충돌 시 별도 조회 트랜잭션을 함께 설계해야 합니다.

### direct-update를 채택한 이유

`direct-update`는 기준 실험보다 실제 처리량이 높고, dropped와 p95가 모두 감소했습니다. 성공 상태 전이는 현재 상태가 `PROCESSING`이고 `processingAttemptId`가 이번 선점과 일치하는지 확인하는 단일 UPDATE로 표현할 수 있으므로 현재 코드에 반영했습니다.

### split-worker 결과를 구조 자체의 실패로 단정하지 않는 이유

같은 장비에서 API와 Worker 프로세스를 나누면 CPU와 MySQL 등 기반 자원은 여전히 공유합니다. 인스턴스별 CPU·메모리·커넥션 풀 사용량을 수집하지 않았기 때문에, 이 결과만으로 물리적으로 분리된 Worker 아키텍처가 더 느리다고 일반화할 수 없습니다.

### API-only 결과가 보여준 것

Worker를 끄면 실제 처리량과 dropped가 개선되므로 백그라운드 처리가 등록 API와 자원을 경쟁한다는 가설은 일부 지지됩니다. 하지만 API-only도 1,000 RPS, p95 500ms, dropped 0 조건을 만족하지 못했습니다.

즉, Worker만 병목인 것은 아니며 동기 등록 경로의 다음 작업도 후보입니다.

```text
Redis SET NX
→ 기존 requestId SELECT
→ notifications INSERT
→ notification_outbox INSERT
→ transaction commit
```

## 8. 결과에 대한 결론

### 확인한 것

- 200 RPS, 30초에서는 6,000건을 실패와 dropped 없이 처리했습니다.
- 200 RPS 후속 실행에서 초기 실행보다 평균과 p95가 감소했습니다.
- 1,000 RPS의 direct-update 실험은 전체 구성 기준보다 처리량, dropped, p95가 모두 개선돼 현재 코드에 반영했습니다.
- 1,000 RPS 탐색에서는 direct-update와 API-only 구성이 상대적으로 나았습니다.
- Worker 자원 경쟁뿐 아니라 등록 트랜잭션 자체도 다음 병목 후보입니다.

### 확정하지 않는 것

- 1,000 RPS를 안정적으로 처리한다고 보장하지 않습니다.
- 30초 테스트만으로 장시간 운영 안정성을 보장하지 않습니다.
- CPU, 메모리, GC, Hikari 대기, MySQL slow query, Kafka lag를 수집하지 않아 병목 원인을 확정하지 않습니다.

## 9. 관측 환경이 있었다면 이렇게 검증했을 것

현재 테스트에서는 k6의 처리량과 응답시간, 코드 경로를 함께 보고 병목을 추정했습니다. CPU, GC, 커넥션 대기, SQL 실행시간과 Kafka lag를 같은 시간축으로 수집하지 못했으므로 특정 자원이 병목이었다고 확정하지 않았습니다. 운영 수준의 관측 환경을 사용할 수 있었다면 다음과 같이 구성했을 것입니다.

```text
Spring Boot Actuator + Micrometer ─┐
MySQL / Kafka Exporter ────────────┼→ Prometheus → Grafana
k6 테스트 지표 ────────────────────┘
```

각 부하 테스트에는 `testRunId`, Git commit, Worker 활성화 여부, RPS, VU, Outbox batch와 Consumer concurrency를 함께 기록합니다. 동일한 인프라에서 워밍업 후 같은 시나리오를 최소 3회 실행하고, 변경 전후의 중앙값과 편차를 비교해 일회성 결과를 개선 근거로 사용하지 않습니다.

| 영역 | 수집할 주요 지표 | 지표로 판단할 내용 |
|---|---|---|
| API | 요청 RPS, 실패율, p95·p99, active request | 등록 API 자체가 목표 SLO를 만족하는지 확인 |
| HikariCP | active/max, idle, pending, acquire time, timeout | 커넥션 풀 포화 또는 긴 트랜잭션 여부 확인 |
| JVM·호스트 | CPU, heap, allocation rate, GC pause, thread 수, disk I/O | CPU 포화, GC 정지, 로그·디스크 경쟁 여부 확인 |
| MySQL | QPS, 쿼리 p95, slow query, lock wait, active transaction | 쿼리 왕복, 인덱스, 잠금 경합이 병목인지 확인 |
| Kafka | Producer latency·error, Consumer lag, 처리율 | 발행 지연 또는 Consumer 처리량 부족 여부 확인 |
| Outbox | 상태별 건수, 가장 오래된 미발행 이벤트의 나이, 배치 처리시간 | API 접수 이후 Kafka 발행이 밀리는지 확인 |
| 외부 발송 | 호출 p95·p99, 상태 코드별 실패율, retry·DEAD·DELIVERY_UNKNOWN 증가율 | 외부 API가 종단 처리량과 재시도 폭주에 미치는 영향 확인 |

이번에 세운 병목 가설은 다음 지표로 검증했을 것입니다.

| 가설 | 확인 방법 | 가설이 맞다면 기대할 변화 |
|---|---|---|
| Outbox 건별 DB 왕복이 병목 | 등록 1건당 SQL 수, MySQL QPS, Hikari pending을 변경 전후 비교 | 벌크 처리 후 SQL 수와 커넥션 대기가 감소 |
| 발송 성공 전 SELECT가 불필요 | 성공 1건당 SELECT 수와 Consumer 처리시간 비교 | 직접 UPDATE 후 SELECT 수와 처리시간 감소 |
| 성공 INFO 로그가 I/O를 경쟁 | 로그 출력량, 프로세스 CPU, disk I/O와 p99의 상관관계 확인 | DEBUG 조정 후 I/O와 긴 지연 요청 감소 |
| Worker가 등록 API와 자원을 경쟁 | Worker on/off에서 API p95, Hikari pending, CPU, Kafka lag 비교 | Worker off에서 API는 개선되고 Worker on에서 자원 포화가 관찰됨 |
| Consumer 동시성이 부족 | 파티션별 lag와 외부 발송 처리율 확인 | concurrency 조정 후 lag 증가세가 멈추고 처리율 증가 |

예를 들어 API p95 상승과 동시에 Hikari pending·acquire time이 증가하면 풀 크기만 바로 늘리지 않고 긴 트랜잭션과 SQL 시간을 먼저 확인합니다. Hikari는 여유가 있지만 MySQL query p95와 lock wait가 높다면 인덱스와 트랜잭션 경합을 점검합니다. API는 정상인데 Outbox의 oldest age나 Kafka lag만 계속 증가한다면 등록 API가 아니라 Worker 또는 외부 발송 경로의 병목으로 판단합니다. CPU와 GC pause가 p99 상승 시점과 겹친다면 객체 할당과 JVM 설정을 우선 분석합니다.

개선 후에는 k6 p95만 비교하지 않고 `실패율 < 1%`, `dropped iteration = 0`, Hikari pending의 지속 증가 없음, Kafka lag와 Outbox oldest age가 테스트 종료 후 정상적으로 수렴하는지까지 확인했을 것입니다. 이 과정을 거쳐야 Outbox 벌크 처리, 직접 UPDATE, 풀·동시성 조정 중 어떤 변경이 실제 개선에 기여했는지 객관적으로 설명할 수 있습니다.

## 10. 재현 방법

### 인프라와 애플리케이션

```bash
docker compose up -d
node performance/mock-server/server.mjs
SPRING_PROFILES_ACTIVE=mysql ./gradlew :api:bootRun
```

### 200 RPS 등록 테스트

```bash
RATE=200 \
DURATION=30s \
PRE_ALLOCATED_VUS=20 \
MAX_VUS=100 \
P95_MS=500 \
./performance/k6/run.sh unique-registration
```

로컬에 k6가 없으면 `run.sh`가 Docker의 `grafana/k6` 이미지를 사용합니다. JSON summary는 `performance/k6/results`에 생성되며 `.gitignore` 대상입니다.

### 멱등성 및 종단 테스트

```bash
VUS=50 ITERATIONS_PER_VU=1 \
  ./performance/k6/run.sh idempotency

VUS=10 ITERATIONS=100 MAX_WAIT_SECONDS=30 P95_MS=5000 \
  ./performance/k6/run.sh delivery
```

## 11. 결과 리포트

- [20 RPS 확인](../performance/k6/results/unique-registration-report.html)
- [200 RPS 초기 측정](../performance/k6/results/unique-registration-200rps-report.html)
- [200 RPS 후속 측정](../performance/k6/results/unique-registration-200rps-final-report.html)
- [1,000 RPS 전체 구성](../performance/k6/results/unique-registration-1000rps-final-report.html)
- [1,000 RPS insert-first 실험](../performance/k6/results/unique-registration-1000rps-insert-first-report.html)
- [1,000 RPS direct-update 실험](../performance/k6/results/unique-registration-1000rps-direct-update-report.html)
- [1,000 RPS split-worker 실험](../performance/k6/results/unique-registration-1000rps-split-worker-report.html)
- [1,000 RPS API-only 실험](../performance/k6/results/unique-registration-1000rps-api-only-report.html)

## 12. 다음 단계

우선순위는 단순히 스레드나 커넥션 수를 더 늘리는 것이 아니라 다음 데이터를 함께 수집하는 것입니다.

1. Micrometer를 통한 API p95·p99, Hikari active/pending, JVM heap·GC 지표
2. MySQL slow query와 트랜잭션·lock 대기 시간
3. Kafka Producer latency와 Consumer lag
4. 200 RPS 10~30분 soak test 및 동일 조건 3회 반복
5. `delivery.js`를 이용한 등록부터 `SENT`까지의 종단 p95
6. 외부 API 지연·429·5xx·timeout 상황의 재시도 폭주 여부
7. 다중 Outbox Worker를 위한 `SELECT ... FOR UPDATE SKIP LOCKED` 검토
8. 등록 경로의 native upsert 또는 트랜잭션 구조 개선 실험

이 데이터를 기준으로 코드·DB·설정을 먼저 조정하고, 단일 인스턴스의 안전한 처리 한계를 확인한 뒤 수평 확장을 검토합니다.
