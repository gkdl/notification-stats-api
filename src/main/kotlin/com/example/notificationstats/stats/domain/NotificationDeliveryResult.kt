package com.example.notificationstats.stats.domain

import com.example.notificationstats.common.ApiException
import com.example.notificationstats.common.ErrorCode
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant

/**
 * 알림 1건의 최종 발송 결과 (V1 notification_delivery_result 테이블).
 *
 * 결과 수신(upsert)과 기간별 집계는 설계 문서대로 JdbcClient의 SQL로 처리한다.
 * 이 엔티티는 단건 조회와 테스트 데이터 준비에 쓴다.
 */
@Entity
@Table(name = "notification_delivery_result")
class NotificationDeliveryResult(
    @Column(name = "notification_id", nullable = false, updatable = false, length = 64)
    val notificationId: String,

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false, updatable = false, length = 20)
    var channel: Channel,

    status: DeliveryStatus,
    failureReason: FailureReason?,
    completedAt: Instant,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long? = null

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    var status: DeliveryStatus = status
        protected set

    @Enumerated(EnumType.STRING)
    @Column(name = "failure_reason", length = 40)
    var failureReason: FailureReason? = failureReason
        protected set

    /** 최종 완료 시각 (UTC) */
    @Column(name = "completed_at", nullable = false)
    var completedAt: Instant = completedAt
        protected set

    /** DB 기본값(CURRENT_TIMESTAMP)으로 채워지므로 JPA는 쓰지 않는다. */
    @Column(name = "created_at", insertable = false, updatable = false)
    val createdAt: Instant? = null

    @Column(name = "updated_at", insertable = false, updatable = false)
    val updatedAt: Instant? = null

    init {
        if ((status == DeliveryStatus.FAILED) != (failureReason != null)) {
            throw ApiException(ErrorCode.INVALID_REQUEST, "실패(FAILED)일 때만 실패 사유를 보낼 수 있습니다.")
        }
    }

    fun applyResult(status: DeliveryStatus, failureReason: FailureReason?, completedAt: Instant) {
        validate(status, failureReason)
        this.status = status
        this.failureReason = failureReason
        this.completedAt = completedAt
    }

    private fun validate(status: DeliveryStatus, failureReason: FailureReason?) {
        if ((status == DeliveryStatus.FAILED) != (failureReason != null)) {
            throw ApiException(ErrorCode.INVALID_REQUEST, "실패(FAILED)일 때만 실패 사유를 보낼 수 있습니다.")
        }
    }
}
