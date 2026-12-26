# notification-stats-api

알림 발송 결과를 저장하고, 한국 날짜 기준으로 일별 성공·실패 건수를 조회하는 API입니다.

```text
발송 결과 수신 → 알림별 최신 결과 저장 → 한국 날짜(KST) 기준 일별 집계
```

한미 사내 Teams 알림 시스템에서 월 약 23만 건의 발송을 운영했습니다. 이 프로젝트에서는 발송 결과의 저장과 일별 집계를 구현합니다. 중복 수신, 결과 순서 역전, 날짜 경계 같은 문제를 단계별로 다루고, 고른 방법과 검증 결과를 기록합니다. 지금은 12단계 중 1~6단계를 마쳤습니다.

## 지금까지 해결한 문제

| 단계 | 문제 | 고른 방법 | 확인한 결과 |
| --- | --- | --- | --- |
| 1 | 결과가 없는 날짜가 응답에서 빠짐 | SQL은 있는 날짜만 집계하고, 서비스가 빈 날짜를 0으로 채움 | 빈 날짜 0 반환, 92일 200·93일 400 |
| 1 | 클라이언트 입력 오류가 500으로 기록됨 | 형식은 DTO, 기간 상한은 서비스, 불변식은 엔티티, DB CHECK로 한 번 더 | 잘못된 입력 400, 거절된 요청은 DB에 남지 않음 |
| 2 | 같은 결과 재전송이 UNIQUE 위반 500으로 나감 | 같은 ID는 저장하지 않고 409 (3단계에서 완료 시각이 더 늦으면 갱신하도록 바뀜) | 동시 10건 요청 시 저장 1건, 201 1개, 409 9개 |
| 3 | 재시도 전의 실패 결과가 늦게 도착해 성공을 덮어쓸 수 있음 | 완료 시각이 더 늦을 때만 갱신하는 조건부 업서트 | 늦게 온 옛 결과·같은 완료 시각은 기존 값 유지 |
| 4 | 한국 새벽 결과가 전날로 집계됨 | 저장은 UTC 그대로, 집계 기준만 한국 날짜로 | 자정 직전·정각·직후, DB·JVM 시간대를 바꿔도 같은 결과 |
| 5 | 오늘·어제 숫자가 아직 바뀌는데 확정처럼 보임 | 날짜별 `final` 추가, 한국 날짜 D+2 00:00부터 확정(대기 일수는 설정값). 오늘 이후 날짜는 400 | `Clock`을 고정해 D+2 직전·정각, UTC와 한국 날짜가 다른 시각, 오늘·내일 조회 경계 확인 |
| 6 | 140만 건에서 인덱스를 추가해도 조회가 빨라지지 않음 | 컬럼에 함수를 씌운 WHERE를 UTC 시각 범위 조건으로 바꾸고 `(completed_at, channel)` 인덱스 추가 | 2일 조회 376ms → 53ms (전체 스캔 → 범위 검색). 측정한 한 달·92일 조회는 전체 스캔을 유지 (92일 1,059 → 981ms) |

각 단계의 자세한 과정은 [단계별 기록](#단계별-기록)에 있습니다.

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

11월 7일(한국 날짜)에 성공 1건, 실패 1건이 있고, 한국 날짜 11월 10일 이후에 조회했을 때의 응답입니다.

```json
[
  { "date": "2026-11-07", "total": 2, "success": 1, "failed": 1, "final": true },
  { "date": "2026-11-08", "total": 0, "success": 0, "failed": 0, "final": true }
]
```

- 한국 날짜로 묶어 날짜마다 성공·실패·전체 건수를 돌려줍니다. `channel`을 생략하면 모든 채널을 합칩니다.
- 결과가 없는 날짜도 0건으로 채웁니다.
- 조회 기간은 최대 92일입니다. 오늘(한국 날짜) 이후 날짜가 들어가면 400 `PERIOD_FUTURE`입니다.
- `final`은 정해 둔 대기 기간이 지났는지를 나타냅니다. 한국 날짜 D+2 00:00부터 `true`이고, 기다리는 날 수는 `notification-stats.finalize-after-days`로 바꿀 수 있습니다. 응답에 기준 시각은 넣지 않았습니다.

오류 응답은 ProblemDetail(RFC 9457) 형식입니다. Spring MVC 예외(400·405 등)는 Spring이 정한 상태 코드를 그대로 쓰고, 직접 처리하는 오류에는 `code`를, DTO 검증 실패에는 필드별 `errors`를 붙입니다. 예상하지 못한 예외만 500으로 응답합니다.

## 핵심 구현

### 늦게 온 옛 결과를 거르는 업서트 (3단계)

완료 시각 비교와 갱신을 SQL 한 문장으로 처리합니다.

```sql
INSERT INTO notification_delivery_result (notification_id, channel, status, failure_reason, completed_at)
VALUES (:notificationId, :channel, :status, :failureReason, :completedAt)
ON DUPLICATE KEY UPDATE
  status         = IF(VALUES(completed_at) > completed_at, VALUES(status), status),
  failure_reason = IF(VALUES(completed_at) > completed_at, VALUES(failure_reason), failure_reason),
  completed_at   = GREATEST(VALUES(completed_at), completed_at)
```

- `completed_at`은 앞의 두 비교가 끝난 뒤 마지막에 바꿉니다.
- 영향 행 수는 새로 저장하면 1, 갱신하면 2, 변경이 없으면 0입니다. 0이면 409로 응답합니다. 실제로 바뀐 행만 세도록 JDBC에 `useAffectedRows=true`를 켰습니다.

### 한국 날짜로 묶는 집계 (4·6단계)

```sql
SELECT DATE_FORMAT(DATE(completed_at + INTERVAL 9 HOUR), '%Y-%m-%d') AS day,
       COUNT(*)                                AS total,
       CAST(SUM(status = 'SUCCESS') AS SIGNED) AS success,
       CAST(SUM(status = 'FAILED')  AS SIGNED) AS failed
FROM notification_delivery_result
WHERE completed_at >= TIMESTAMP(:from) - INTERVAL 9 HOUR
  AND completed_at <  TIMESTAMP(:to) + INTERVAL 1 DAY - INTERVAL 9 HOUR
  AND (:channel IS NULL OR channel = :channel)
GROUP BY DATE_FORMAT(DATE(completed_at + INTERVAL 9 HOUR), '%Y-%m-%d')
ORDER BY day
```

SELECT와 GROUP BY는 한국 날짜로 묶습니다. WHERE는 조회할 한국 날짜 범위를 UTC 시각 범위로 바꿔 `completed_at`을 그대로 비교합니다. 처음에는 WHERE에도 `DATE(completed_at + INTERVAL 9 HOUR)`를 썼는데, 이 조건으로는 `completed_at` 인덱스의 범위 검색을 쓰지 못해 6단계에서 바꿨습니다. 한국은 서머타임이 없어 +9시간을 고정으로 씁니다.

## 테스트

MySQL의 업서트 동작과 영향 행 수, CHECK 제약, 세션 시간대를 확인하려고 Testcontainers로 MySQL 8.4를 띄워 테스트합니다.

| 테스트 | 확인 내용 |
| --- | --- |
| `NotificationStatsApiTest` | 저장·조회, 채널 필터, 빈 날짜 0, 기간 경계, 입력 오류 400, 재전송 409, 순서가 뒤바뀐 결과 |
| `DuplicateConcurrencyTest` | 같은 결과 10건을 동시에 보내면 1건만 저장되고 나머지는 409 |
| `KstDateBoundaryTest` | 한국 자정 직전·정각·직후 집계, 정각이 한 날짜에만 들어감, 밀리초 저장 |
| `DailyStatFinalTest` | 시계를 바꿔 가며 확정 경계(D+2 직전·정각)와 미래 날짜 거절을 한국 날짜 기준으로 확인 |
| `DbServerTimeZoneTest` | DB 서버 기본 시간대가 +09:00이어도 세션은 UTC, 집계 결과 동일 |
| `MigrationTest` | 테이블 생성, UNIQUE, CHECK 제약 |
| `JpaMappingTest`, `SessionTimeZoneTest` | 엔티티 매핑과 UTC 값, 세션 시간대 |

```bash
./gradlew test     # Docker 필요
./gradlew check    # test + JVM 시간대를 America/New_York으로 바꾼 시간대 테스트 13개
```

## 알려진 한계

- **같은 밀리초, 서버 간 시계 차이:** 완료 시각 비교만으로는 "더 늦은 결과"를 제대로 고르지 못할 수 있습니다. 같은 완료 시각이면 먼저 저장된 값을 유지합니다.
- **동시 요청 범위:** 같은 결과 10건만 동시에 보내 확인했습니다. 완료 시각이 서로 다른 결과의 동시 요청은 아직 검증하지 않았습니다.
- **채널 변경:** 같은 `notificationId`로 채널이 다른 결과가 와도, 갱신할 때 채널은 바꾸지 않습니다.
- **긴 기간 조회:** 측정한 한 달·92일 조회는 인덱스로 찾은 행마다 원본을 다시 읽어야 해서 옵티마이저가 전체 스캔을 골랐습니다. 커버링 인덱스를 검토할 예정입니다. 자세한 측정은 [6단계 기록](docs/06-대용량과-인덱스.md)에 있습니다.
- **확정 뒤 변경:** 확정으로 표시한 뒤에도 늦게 온 결과가 반영되면 숫자가 바뀔 수 있고, 바뀌었다는 표시는 아직 없습니다. 확정 기준(D+2)도 실제 지연을 재고 정한 값이 아닙니다.
- **0건과 누락:** 결과가 실제로 0건인지, 누락된 것인지 구분하지 못합니다. 10단계에서 다룹니다.
- **92일 상한:** 6단계 측정으로도 정하지 못했습니다. 긴 기간 조회를 개선한 뒤 다시 정합니다.
- **조회 채널 검증:** 없는 채널로 조회하면 400이 아니라 날짜마다 0건이 채워진 응답이 나갑니다.

## 설계

### 데이터

테이블은 [V1 마이그레이션](src/main/resources/db/migration/V1__create_notification_delivery_result.sql)에 있습니다. 알림 하나에 결과 한 행을 두고, 재시도로 결과가 바뀌면 같은 행을 갱신합니다.

- `notification_id` UNIQUE: 같은 알림의 결과가 두 행이 되지 않게 막습니다.
- `chk_reason` CHECK: 실패일 때만 실패 사유가 있도록 DB에서도 검사합니다.
- `completed_at DATETIME(3)`: 밀리초까지 UTC로 저장합니다.

### 검증을 나눈 방식

| 위치 | 검사하는 것 |
| --- | --- |
| DTO·요청 바인딩 | 필수값, 날짜 형식, 시작일 ≤ 종료일 |
| 서비스 | 조회 기간 최대 92일 |
| 엔티티 | 성공이면 실패 사유가 없어야 하고, 실패면 있어야 함 |
| DB | 위 조합을 CHECK 제약으로 한 번 더, `notification_id` UNIQUE |

### 시간대

저장은 UTC로 합니다. JVM, JDBC 세션, Hibernate 모두 UTC로 맞췄고, 날짜를 나누는 집계에서만 한국 날짜로 바꿉니다.

## 단계별 기록

- [1단계 · 결과 저장과 일별 조회](docs/01-결과-저장과-일별-조회.md)
- [2단계 · 같은 결과 재전송](docs/02-같은-결과-재전송.md)
- [3단계 · 순서가 뒤바뀐 결과](docs/03-순서가-뒤바뀐-결과.md)
- [4단계 · 날짜 경계](docs/04-날짜-경계.md)
- [5단계 · 확정 여부 표시](docs/05-확정-여부-표시.md)
- [6단계 · 대용량·인덱스 비교](docs/06-대용량과-인덱스.md)

<details>
<summary>전체 로드맵 (12단계)</summary>

| 단계 | 문제 | 상태 |
| --- | --- | --- |
| 1 | 결과 저장과 일별 조회 | 완료 |
| 2 | 같은 결과 재전송(중복) | 완료 |
| 3 | 순서가 뒤바뀐 결과 | 완료 |
| 4 | 날짜 경계(한국 날짜) | 완료 |
| 5 | 확정 여부 표시 | 완료 |
| 6 | 대용량·인덱스 비교 | 완료 |
| 7 | 사전 집계 | 예정 |
| 8 | Redis 캐시 | 예정 |
| 9 | Kafka 수집 | 예정 |
| 10 | 결과 누락 감지 | 예정 |
| 11 | 데이터 보관 | 예정 |
| 12 | 단건 이력 추적 | 예정 |

1~4단계는 저장소를 공개하기 전에 구현했습니다.

</details>

## 실행

Kotlin 2.2, Java 21, Spring Boot 3.5.7, Spring Data JPA, Flyway, MySQL 8.4, JUnit 5, Testcontainers

```bash
docker compose up -d     # 로컬 MySQL 8.4 (UTC)
./gradlew bootRun        # Flyway가 테이블을 만든다
```

DB 접속 정보는 환경변수 `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`로 받습니다. 값이 없으면 `docker-compose.yml`의 로컬 MySQL에 접속합니다. 프로젝트 루트에 `.env` 파일을 두면 그 값을 읽으며, `.env`는 Git에 올리지 않습니다. 요청 예시는 `http/notification-stats.http`에 있습니다.
