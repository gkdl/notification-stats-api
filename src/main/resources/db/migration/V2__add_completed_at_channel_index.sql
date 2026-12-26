-- 6단계: 일별 집계의 기간 조건(completed_at 범위)에 쓰는 인덱스
-- 집계 쿼리는 completed_at을 함수 없이 UTC 범위로 비교해야 이 인덱스를 쓴다.
-- 긴 기간(한 달 이상)은 status를 읽으러 원본 행을 찾아가는 비용 때문에 옵티마이저가 전체 스캔을 고를 수 있다.
CREATE INDEX idx_notification_date ON notification_delivery_result (completed_at, channel);
