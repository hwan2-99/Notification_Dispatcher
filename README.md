# 6st_taehwan

과제전형 트레이닝 6기 - 김태환

## 모듈 구조

- `modules/core`: 알림 도메인, 유스케이스, 입출력 Port
- `modules/infra`: JPA, Kafka, Redis와 Port 구현체
- `modules/api`: REST API, 공통 응답, 예외 처리, 애플리케이션 실행

의존 방향은 `api -> core`, `infra -> core`로 제한합니다. `core`는 `api`와 `infra`를 참조하지 않습니다.

## 실행

```bash
docker compose up -d
./gradlew :api:bootRun
```

## 테스트

```bash
./gradlew test
```
