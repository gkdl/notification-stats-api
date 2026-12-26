-- 6단계 대량 데이터 생성 (MySQL 8.4, MariaDB 둘 다 실행 가능)
--
-- 조건 (문제 제기 문서 6단계)
--   기간: 한국 날짜 2026-06-01 ~ 2026-11-30 (183일), 총 1,400,000건 (날짜마다 7,650~7,651건으로 같다)
--   채널: TEAMS 60%, EMAIL 25%, SMS 10%, PUSH 5%
--   실패율: 1% (실패 사유 4종에 나눠 넣는다. 비율은 같지 않다)
--   시각: 80%는 한국 시간 09~18시, 20%는 하루 전체
--
-- 재현성: RAND()를 쓰지 않고 행 번호 n의 CRC32 값으로 모든 값을 정한다.
--         몇 번을 다시 돌려도 같은 데이터가 만들어진다. 시작 날짜도 고정이다.
-- 알림 ID는 gen-0000000 ~ gen-1399999 이다. 기존 데이터와 겹치지 않는다.
--
-- 실행 예
--   MariaDB(로컬):  mysql -h <호스트> -u <사용자> -p notification_stats < scripts/generate-stage6-data.sql
--   MySQL 8.4(docker-compose): docker exec -i notification-stats-mysql mysql -uapp -papp notification_stats < scripts/generate-stage6-data.sql

-- 다시 만들 때: 이전에 만든 데이터를 먼저 지운다 (오래 걸릴 수 있다)
DELETE FROM notification_delivery_result WHERE notification_id LIKE 'gen-%';

-- 1. 행 번호 0 ~ 1,399,999 만들기
DROP TABLE IF EXISTS gen_digit;
DROP TABLE IF EXISTS gen_seq;
CREATE TABLE gen_digit (d INT NOT NULL PRIMARY KEY);
INSERT INTO gen_digit VALUES (0),(1),(2),(3),(4),(5),(6),(7),(8),(9);

CREATE TABLE gen_seq (n INT NOT NULL PRIMARY KEY);
INSERT INTO gen_seq (n)
SELECT d1.d + d2.d * 10 + d3.d * 100 + d4.d * 1000 + d5.d * 10000 + d6.d * 100000 + d7.d * 1000000
FROM gen_digit d1, gen_digit d2, gen_digit d3, gen_digit d4, gen_digit d5, gen_digit d6, gen_digit d7
WHERE d7.d IN (0, 1)
  AND d1.d + d2.d * 10 + d3.d * 100 + d4.d * 1000 + d5.d * 10000 + d6.d * 100000 + d7.d * 1000000 < 1400000;

-- 2. 결과 생성. 트랜잭션이 너무 커지지 않게 20만 건씩 7번 넣는다.
--    한국 2026-06-01 00:00 = UTC 2026-05-31 15:00
SET @lo = 0, @hi = 199999;
INSERT INTO notification_delivery_result (notification_id, channel, status, failure_reason, completed_at)
SELECT CONCAT('gen-', LPAD(n, 7, '0')),
       CASE WHEN c < 60 THEN 'TEAMS' WHEN c < 85 THEN 'EMAIL' WHEN c < 95 THEN 'SMS' ELSE 'PUSH' END,
       CASE WHEN f < 10 THEN 'FAILED' ELSE 'SUCCESS' END,
       CASE WHEN f < 10 THEN ELT(r + 1, 'RECIPIENT_REJECTED', 'RECIPIENT_NOT_FOUND', 'RATE_LIMITED', 'UNKNOWN') END,
       TIMESTAMP('2026-05-31 15:00:00')
         + INTERVAL d DAY
         + INTERVAL (CASE WHEN w < 80 THEN 9 + h % 9 ELSE h % 24 END) HOUR
         + INTERVAL s SECOND
         + INTERVAL ms * 1000 MICROSECOND
FROM (
  SELECT n,
         n % 183                         AS d,   -- 날짜 (0 = 6/1)
         CRC32(CONCAT('c', n)) % 100     AS c,   -- 채널
         CRC32(CONCAT('f', n)) % 1000    AS f,   -- 실패 여부 (10/1000 = 1%)
         CRC32(CONCAT('r', n)) % 4       AS r,   -- 실패 사유
         CRC32(CONCAT('w', n)) % 100     AS w,   -- 업무 시간 여부 (80%)
         CRC32(CONCAT('h', n))           AS h,   -- 시
         CRC32(CONCAT('s', n)) % 3600    AS s,   -- 분·초
         CRC32(CONCAT('m', n)) % 1000    AS ms   -- 밀리초
  FROM gen_seq
  WHERE n BETWEEN @lo AND @hi
) t;

SET @lo = 200000, @hi = 399999;
INSERT INTO notification_delivery_result (notification_id, channel, status, failure_reason, completed_at)
SELECT CONCAT('gen-', LPAD(n, 7, '0')),
       CASE WHEN c < 60 THEN 'TEAMS' WHEN c < 85 THEN 'EMAIL' WHEN c < 95 THEN 'SMS' ELSE 'PUSH' END,
       CASE WHEN f < 10 THEN 'FAILED' ELSE 'SUCCESS' END,
       CASE WHEN f < 10 THEN ELT(r + 1, 'RECIPIENT_REJECTED', 'RECIPIENT_NOT_FOUND', 'RATE_LIMITED', 'UNKNOWN') END,
       TIMESTAMP('2026-05-31 15:00:00')
         + INTERVAL d DAY
         + INTERVAL (CASE WHEN w < 80 THEN 9 + h % 9 ELSE h % 24 END) HOUR
         + INTERVAL s SECOND
         + INTERVAL ms * 1000 MICROSECOND
FROM (
  SELECT n,
         n % 183                         AS d,   -- 날짜 (0 = 6/1)
         CRC32(CONCAT('c', n)) % 100     AS c,   -- 채널
         CRC32(CONCAT('f', n)) % 1000    AS f,   -- 실패 여부 (10/1000 = 1%)
         CRC32(CONCAT('r', n)) % 4       AS r,   -- 실패 사유
         CRC32(CONCAT('w', n)) % 100     AS w,   -- 업무 시간 여부 (80%)
         CRC32(CONCAT('h', n))           AS h,   -- 시
         CRC32(CONCAT('s', n)) % 3600    AS s,   -- 분·초
         CRC32(CONCAT('m', n)) % 1000    AS ms   -- 밀리초
  FROM gen_seq
  WHERE n BETWEEN @lo AND @hi
) t;

SET @lo = 400000, @hi = 599999;
INSERT INTO notification_delivery_result (notification_id, channel, status, failure_reason, completed_at)
SELECT CONCAT('gen-', LPAD(n, 7, '0')),
       CASE WHEN c < 60 THEN 'TEAMS' WHEN c < 85 THEN 'EMAIL' WHEN c < 95 THEN 'SMS' ELSE 'PUSH' END,
       CASE WHEN f < 10 THEN 'FAILED' ELSE 'SUCCESS' END,
       CASE WHEN f < 10 THEN ELT(r + 1, 'RECIPIENT_REJECTED', 'RECIPIENT_NOT_FOUND', 'RATE_LIMITED', 'UNKNOWN') END,
       TIMESTAMP('2026-05-31 15:00:00')
         + INTERVAL d DAY
         + INTERVAL (CASE WHEN w < 80 THEN 9 + h % 9 ELSE h % 24 END) HOUR
         + INTERVAL s SECOND
         + INTERVAL ms * 1000 MICROSECOND
FROM (
  SELECT n,
         n % 183                         AS d,   -- 날짜 (0 = 6/1)
         CRC32(CONCAT('c', n)) % 100     AS c,   -- 채널
         CRC32(CONCAT('f', n)) % 1000    AS f,   -- 실패 여부 (10/1000 = 1%)
         CRC32(CONCAT('r', n)) % 4       AS r,   -- 실패 사유
         CRC32(CONCAT('w', n)) % 100     AS w,   -- 업무 시간 여부 (80%)
         CRC32(CONCAT('h', n))           AS h,   -- 시
         CRC32(CONCAT('s', n)) % 3600    AS s,   -- 분·초
         CRC32(CONCAT('m', n)) % 1000    AS ms   -- 밀리초
  FROM gen_seq
  WHERE n BETWEEN @lo AND @hi
) t;

SET @lo = 600000, @hi = 799999;
INSERT INTO notification_delivery_result (notification_id, channel, status, failure_reason, completed_at)
SELECT CONCAT('gen-', LPAD(n, 7, '0')),
       CASE WHEN c < 60 THEN 'TEAMS' WHEN c < 85 THEN 'EMAIL' WHEN c < 95 THEN 'SMS' ELSE 'PUSH' END,
       CASE WHEN f < 10 THEN 'FAILED' ELSE 'SUCCESS' END,
       CASE WHEN f < 10 THEN ELT(r + 1, 'RECIPIENT_REJECTED', 'RECIPIENT_NOT_FOUND', 'RATE_LIMITED', 'UNKNOWN') END,
       TIMESTAMP('2026-05-31 15:00:00')
         + INTERVAL d DAY
         + INTERVAL (CASE WHEN w < 80 THEN 9 + h % 9 ELSE h % 24 END) HOUR
         + INTERVAL s SECOND
         + INTERVAL ms * 1000 MICROSECOND
FROM (
  SELECT n,
         n % 183                         AS d,   -- 날짜 (0 = 6/1)
         CRC32(CONCAT('c', n)) % 100     AS c,   -- 채널
         CRC32(CONCAT('f', n)) % 1000    AS f,   -- 실패 여부 (10/1000 = 1%)
         CRC32(CONCAT('r', n)) % 4       AS r,   -- 실패 사유
         CRC32(CONCAT('w', n)) % 100     AS w,   -- 업무 시간 여부 (80%)
         CRC32(CONCAT('h', n))           AS h,   -- 시
         CRC32(CONCAT('s', n)) % 3600    AS s,   -- 분·초
         CRC32(CONCAT('m', n)) % 1000    AS ms   -- 밀리초
  FROM gen_seq
  WHERE n BETWEEN @lo AND @hi
) t;

SET @lo = 800000, @hi = 999999;
INSERT INTO notification_delivery_result (notification_id, channel, status, failure_reason, completed_at)
SELECT CONCAT('gen-', LPAD(n, 7, '0')),
       CASE WHEN c < 60 THEN 'TEAMS' WHEN c < 85 THEN 'EMAIL' WHEN c < 95 THEN 'SMS' ELSE 'PUSH' END,
       CASE WHEN f < 10 THEN 'FAILED' ELSE 'SUCCESS' END,
       CASE WHEN f < 10 THEN ELT(r + 1, 'RECIPIENT_REJECTED', 'RECIPIENT_NOT_FOUND', 'RATE_LIMITED', 'UNKNOWN') END,
       TIMESTAMP('2026-05-31 15:00:00')
         + INTERVAL d DAY
         + INTERVAL (CASE WHEN w < 80 THEN 9 + h % 9 ELSE h % 24 END) HOUR
         + INTERVAL s SECOND
         + INTERVAL ms * 1000 MICROSECOND
FROM (
  SELECT n,
         n % 183                         AS d,   -- 날짜 (0 = 6/1)
         CRC32(CONCAT('c', n)) % 100     AS c,   -- 채널
         CRC32(CONCAT('f', n)) % 1000    AS f,   -- 실패 여부 (10/1000 = 1%)
         CRC32(CONCAT('r', n)) % 4       AS r,   -- 실패 사유
         CRC32(CONCAT('w', n)) % 100     AS w,   -- 업무 시간 여부 (80%)
         CRC32(CONCAT('h', n))           AS h,   -- 시
         CRC32(CONCAT('s', n)) % 3600    AS s,   -- 분·초
         CRC32(CONCAT('m', n)) % 1000    AS ms   -- 밀리초
  FROM gen_seq
  WHERE n BETWEEN @lo AND @hi
) t;

SET @lo = 1000000, @hi = 1199999;
INSERT INTO notification_delivery_result (notification_id, channel, status, failure_reason, completed_at)
SELECT CONCAT('gen-', LPAD(n, 7, '0')),
       CASE WHEN c < 60 THEN 'TEAMS' WHEN c < 85 THEN 'EMAIL' WHEN c < 95 THEN 'SMS' ELSE 'PUSH' END,
       CASE WHEN f < 10 THEN 'FAILED' ELSE 'SUCCESS' END,
       CASE WHEN f < 10 THEN ELT(r + 1, 'RECIPIENT_REJECTED', 'RECIPIENT_NOT_FOUND', 'RATE_LIMITED', 'UNKNOWN') END,
       TIMESTAMP('2026-05-31 15:00:00')
         + INTERVAL d DAY
         + INTERVAL (CASE WHEN w < 80 THEN 9 + h % 9 ELSE h % 24 END) HOUR
         + INTERVAL s SECOND
         + INTERVAL ms * 1000 MICROSECOND
FROM (
  SELECT n,
         n % 183                         AS d,   -- 날짜 (0 = 6/1)
         CRC32(CONCAT('c', n)) % 100     AS c,   -- 채널
         CRC32(CONCAT('f', n)) % 1000    AS f,   -- 실패 여부 (10/1000 = 1%)
         CRC32(CONCAT('r', n)) % 4       AS r,   -- 실패 사유
         CRC32(CONCAT('w', n)) % 100     AS w,   -- 업무 시간 여부 (80%)
         CRC32(CONCAT('h', n))           AS h,   -- 시
         CRC32(CONCAT('s', n)) % 3600    AS s,   -- 분·초
         CRC32(CONCAT('m', n)) % 1000    AS ms   -- 밀리초
  FROM gen_seq
  WHERE n BETWEEN @lo AND @hi
) t;

SET @lo = 1200000, @hi = 1399999;
INSERT INTO notification_delivery_result (notification_id, channel, status, failure_reason, completed_at)
SELECT CONCAT('gen-', LPAD(n, 7, '0')),
       CASE WHEN c < 60 THEN 'TEAMS' WHEN c < 85 THEN 'EMAIL' WHEN c < 95 THEN 'SMS' ELSE 'PUSH' END,
       CASE WHEN f < 10 THEN 'FAILED' ELSE 'SUCCESS' END,
       CASE WHEN f < 10 THEN ELT(r + 1, 'RECIPIENT_REJECTED', 'RECIPIENT_NOT_FOUND', 'RATE_LIMITED', 'UNKNOWN') END,
       TIMESTAMP('2026-05-31 15:00:00')
         + INTERVAL d DAY
         + INTERVAL (CASE WHEN w < 80 THEN 9 + h % 9 ELSE h % 24 END) HOUR
         + INTERVAL s SECOND
         + INTERVAL ms * 1000 MICROSECOND
FROM (
  SELECT n,
         n % 183                         AS d,   -- 날짜 (0 = 6/1)
         CRC32(CONCAT('c', n)) % 100     AS c,   -- 채널
         CRC32(CONCAT('f', n)) % 1000    AS f,   -- 실패 여부 (10/1000 = 1%)
         CRC32(CONCAT('r', n)) % 4       AS r,   -- 실패 사유
         CRC32(CONCAT('w', n)) % 100     AS w,   -- 업무 시간 여부 (80%)
         CRC32(CONCAT('h', n))           AS h,   -- 시
         CRC32(CONCAT('s', n)) % 3600    AS s,   -- 분·초
         CRC32(CONCAT('m', n)) % 1000    AS ms   -- 밀리초
  FROM gen_seq
  WHERE n BETWEEN @lo AND @hi
) t;

-- 3. 정리와 통계 갱신
DROP TABLE gen_seq;
DROP TABLE gen_digit;
ANALYZE TABLE notification_delivery_result;

-- 4. 확인 (기대값: 1,400,000건, TEAMS 약 60%, 실패 약 1%, 날짜 183개)
SELECT COUNT(*) AS total,
       ROUND(AVG(status = 'FAILED') * 100, 2) AS failed_pct,
       COUNT(DISTINCT DATE(completed_at + INTERVAL 9 HOUR)) AS days
FROM notification_delivery_result WHERE notification_id LIKE 'gen-%';

SELECT channel, COUNT(*) AS cnt, ROUND(COUNT(*) / 14000, 1) AS pct
FROM notification_delivery_result WHERE notification_id LIKE 'gen-%'
GROUP BY channel ORDER BY cnt DESC;

SELECT HOUR(completed_at + INTERVAL 9 HOUR) AS kst_hour, COUNT(*) AS cnt
FROM notification_delivery_result WHERE notification_id LIKE 'gen-%'
GROUP BY kst_hour ORDER BY kst_hour;
