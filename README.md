# notification-stats-api

알림 발송 결과를 저장하고, 한국 날짜 기준으로 일별 성공·실패 건수를 조회하는 API입니다. 조회할 때 채널로 거를 수 있습니다.

공개된 운영 사례에서 반복해서 나온 문제를 12단계로 나눠 재현하고 해결합니다. 단계마다 무엇이 문제였고, 어떤 방법을 검토해 무엇을 골랐는지 함께 남깁니다.

## 진행 상황

| 단계 | 문제 | 상태 |
| --- | --- | --- |
| 1 | 결과 저장과 일별 조회 | 완료 |
| 2 | 같은 결과 재전송(중복) | 완료 |
| 3 | 순서가 뒤바뀐 결과 | 완료 |
| 4 | 날짜 경계(한국 날짜) | 완료 |
| 5 | 확정 여부 표시 | 예정 |
| 6 | 대용량·인덱스 비교 | 예정 |
| 7 | 사전 집계 | 예정 |
| 8 | Redis 캐시 | 예정 |
| 9 | Kafka 수집 | 예정 |
| 10 | 결과 누락 감지 | 예정 |
| 11 | 데이터 보관 | 예정 |
| 12 | 단건 이력 추적 | 예정 |

1~4단계는 저장소를 공개하기 전에 구현했습니다. 5단계부터는 작업 단위로 커밋합니다.

## 단계별 기록

각 단계의 문제와 결정 과정은 아래 글에 정리했습니다.

- [1단계 · 결과 저장과 일별 조회](docs/01-결과-저장과-일별-조회.md)
- [2단계 · 같은 결과 재전송](docs/02-같은-결과-재전송.md)
- [3단계 · 순서가 뒤바뀐 결과](docs/03-순서가-뒤바뀐-결과.md)
- [4단계 · 날짜 경계](docs/04-날짜-경계.md)

## 기술

Kotlin 2.2, Java 21, Spring Boot 3.5.7, Spring Data JPA, Flyway, MySQL 8.4, JUnit 5, Testcontainers

## API

### 결과 저장 `POST /api/v1/delivery-results`

```json
{
  "notificationId": "n-1",
  "channel": "TEAMS",
  "status": "FAILED",
  "failureReason": "RATE_LIMITED",
  "completedAt": "2026-11-07T06:00:00Z"
}
```

| 응답 | 경우 |
| --- | --- |
| 201 | 새로 저장했거나, 완료 시각이 더 늦은 결과로 갱신함 |
| 409 | 반영하지 않음 (같은 결과의 재전송, 늦게 도착한 옛 결과, 같은 완료 시각) |
| 400 | 형식이 잘못됐거나, 성공 결과에 실패 사유가 있는 등 규칙에 맞지 않음 |

409를 받으면 그 요청은 다시 보내지 않아도 됩니다.

### 일별 건수 조회 `GET /api/v1/notification-stats/daily?from=2026-11-07&to=2026-11-08&channel=TEAMS`

- 한국 날짜(KST)로 묶어 날짜마다 성공·실패·전체 건수를 돌려줍니다. `channel`을 생략하면 모든 채널을 합칩니다.
- 결과가 없는 날짜도 0건으로 채웁니다.
- 조회 기간은 최대 92일입니다.

오류 응답은 ProblemDetail(RFC 9457) 형식이고, 직접 처리하는 오류에는 `code`가 붙습니다.

## 실행

```bash
docker compose up -d     # 로컬 MySQL 8.4 (UTC)
./gradlew bootRun        # Flyway가 테이블을 만든다
```

DB 접속 정보는 환경변수 `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`로 받습니다. 값이 없으면 `docker-compose.yml`의 로컬 MySQL에 접속합니다. 프로젝트 루트에 `.env` 파일을 두면 그 값을 읽으며, `.env`는 Git에 올리지 않습니다.

요청 예시는 `http/notification-stats.http`에 있습니다.

## 테스트

```bash
./gradlew test     # Testcontainers가 MySQL 8.4를 띄운다 (Docker 필요)
./gradlew check    # test + JVM 시간대를 America/New_York으로 바꾼 시간대 테스트
```

## 시간대

- 저장은 UTC로 합니다. JVM, JDBC 세션, Hibernate 모두 UTC로 맞췄습니다.
- 일별 집계만 SQL에서 `DATE(completed_at + INTERVAL 9 HOUR)`로 한국 날짜를 구합니다.
- 이 조건으로는 `completed_at`에 인덱스를 두어도 범위 검색을 쓰지 못합니다. UTC 범위 조건과의 성능 비교는 6단계에서 합니다.

## 패키지 구조

```text
com.example.notificationstats
├─ common/              ApiException, ErrorCode
├─ config/              ClockConfig, ErrorHandler
└─ stats/
   ├─ api/              컨트롤러, 요청·응답 DTO
   ├─ application/      NotificationStatsService
   └─ domain/           엔티티, 리포지토리, enum
```
