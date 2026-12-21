# LangGraph 실패 분석 Agent 성능 측정

## 측정 조건

- 측정일: 2026-12-21
- 장비: Apple M2 8코어, 메모리 16GB
- 구성: Java 애플리케이션 1개, Python Agent 1개, MySQL 8.4.13, Kafka 4.1.2, Redis 7
- 외부 발송: Mock HTTP API가 50ms 뒤 `504 Gateway Timeout` 반환
- Agent 모드: `OPENAI_API_KEY` 없이 규칙 분류와 로컬 Runbook 검색을 사용하는 `FALLBACK`
- 워밍업: Agent 직접 호출 20~24건 수행 후 결과에서 제외

직접 호출은 FastAPI `POST /analyses` 응답시간을 측정했습니다. 종단 측정은 알림 등록 직전부터 Mock API 실패, Java 트랜잭션 커밋, Kafka 분석 요청, LangGraph 실행, 결과 이벤트, MySQL 저장을 거쳐 분석 조회 API가 `200`을 반환할 때까지 측정했습니다. 조회는 20ms 간격으로 수행했으므로 종단 지연에는 최대 약 20ms의 관측 오차와 폴링 부하가 포함됩니다.

## 측정 결과

| 경로 | 요청·동시성 | 성공률 | p50 | p95 | p99 | 처리량 |
|---|---:|---:|---:|---:|---:|---:|
| Agent 직접 호출 기준선 | 300건, 동시성 1 | 100% | `4.02ms` | `6.25ms` | `8.48ms` | `237.51건/초` |
| Agent 직접 호출 부하 | 600건, 동시성 25 | 100% | `45.01ms` | `106.79ms` | `109.98ms` | `450.47건/초` |
| 등록부터 분석 저장까지 종단 | 300건, 동시성 30 | 100% | `1.469초` | `2.117초` | `2.261초` | `20.26건/초` |

종단 측정에서 등록 API 자체의 지연은 p50 `47.77ms`, p95 `79.60ms`, p99 `106.32ms`였습니다. 300건 모두 `DELIVERY_UNCERTAIN`으로 분류되고 Runbook 참조 목록이 `delivery-uncertain.md` 한 건으로 정확히 제한됐으며 분석 결과 유실은 없었습니다.

분류 계약 검증은 6개 유형(`RATE_LIMIT`, `DELIVERY_UNCERTAIN`, `AUTHENTICATION`, `PROVIDER_UNAVAILABLE`, `CLIENT_ERROR`, `UNKNOWN`)별로 100건씩 총 600개의 통제된 입력을 사용했습니다. 기대 유형과 정확한 단일 Runbook 참조 목록의 일치율은 모두 100%였고, `DELIVERY_UNCERTAIN` 권고 100건 모두 자동 재발송 금지 문구를 포함했습니다. 이는 사전에 정의한 규칙 입력에 대한 계약 일치율이며, 실제 장애 데이터 일반화 정확도나 LLM 정확도를 뜻하지 않습니다.

## 해석과 한계

- Agent 자체 fallback 처리는 무부하 p95 `6.25ms`로 짧지만, 종단 지연에는 Mock API 50ms, Outbox polling, 두 Kafka 토픽, 단일 Agent consumer의 동기 flush, 결과 저장과 조회 polling이 포함됩니다.
- 부하 조건의 종단 p95는 `2.117초`, 성공률은 100%였습니다. 이번 측정은 로컬 단일 장비 결과이므로 운영 SLA로 사용하지 않습니다.
- API 키가 없어 LLM의 응답시간, 비용, 분류 정확도와 Runbook 근거 충실도는 측정하지 못했습니다. 실제 장애 로그로 만든 별도 평가셋과 API 키가 준비되면 fallback과 LLM 결과를 같은 입력으로 비교해야 합니다.

측정 전 실경로 검증에서 `LocalDateTime` Kafka 직렬화 실패를 발견했습니다. 이벤트 경계의 발생 시각을 ISO-8601 문자열로 고정하고 해당 JSON 계약 회귀 테스트를 추가한 뒤 전체 Java 테스트와 종단 측정을 통과시켰습니다.
