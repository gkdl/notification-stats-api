CREATE TABLE notification_delivery_result (
  id              BIGINT       NOT NULL AUTO_INCREMENT,
  notification_id VARCHAR(64)  NOT NULL,              -- 알림 고유 ID (멱등 키)
  channel         VARCHAR(20)  NOT NULL,              -- TEAMS, EMAIL, SMS, PUSH
  status          VARCHAR(10)  NOT NULL,              -- SUCCESS, FAILED
  failure_reason  VARCHAR(40)  NULL,                  -- FAILED일 때만 값이 있다
  completed_at    DATETIME(3)  NOT NULL,              -- 최종 완료 시각 (UTC)
  created_at      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at      DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_notification_id (notification_id),
  CONSTRAINT chk_status  CHECK (status IN ('SUCCESS', 'FAILED')),
  CONSTRAINT chk_reason  CHECK ((status = 'FAILED') = (failure_reason IS NOT NULL))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
