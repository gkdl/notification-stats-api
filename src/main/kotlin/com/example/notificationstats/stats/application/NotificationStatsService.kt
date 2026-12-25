package com.example.notificationstats.stats.application

import com.example.notificationstats.common.ApiException
import com.example.notificationstats.common.ErrorCode
import com.example.notificationstats.stats.api.DailyStatResponse
import com.example.notificationstats.stats.api.DeliveryResultRequest
import com.example.notificationstats.stats.domain.NotificationDeliveryResult
import com.example.notificationstats.stats.domain.NotificationDeliveryResultRepository
import org.hibernate.exception.ConstraintViolationException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Service
class NotificationStatsService(
    private val notificationDeliveryResultRepository: NotificationDeliveryResultRepository,
) {
    // 완료,
    @Transactional
    fun saveResult(request: DeliveryResultRequest) {
        val result = NotificationDeliveryResult(
            notificationId = request.notificationId,
            channel = request.channel,
            status = request.status,
            failureReason = request.failureReason,
            completedAt = request.completedAt,
        )

        notificationDeliveryResultRepository.findByNotificationId(request.notificationId)?.let { notificationDeliveryResult ->
            val count = notificationDeliveryResultRepository.upsertIfNewer(
                notificationId = request.notificationId,
                channel = request.channel.name,
                status = request.status.name,
                failureReason = request.failureReason?.name,
                completedAt = request.completedAt,
            )
            if(count == 0) {
                throw ApiException(ErrorCode.DUPLICATE_ENTRY, "이미 저장된 notificationId입니다: ${request.notificationId}")
            }
        }?: run {
            val count = notificationDeliveryResultRepository.upsertIfNewer(
                notificationId = request.notificationId,
                channel = request.channel.name,
                status = request.status.name,
                failureReason = request.failureReason?.name,
                completedAt = request.completedAt,
            )

            if(count == 0) {
                throw ApiException(ErrorCode.DUPLICATE_ENTRY, "이미 저장된 notificationId입니다: ${request.notificationId}")
            }
        }
    }

    @Transactional(readOnly = true)
    fun getDailyStats(from: LocalDate, to: LocalDate, channel: String?): List<DailyStatResponse>  {
        if (ChronoUnit.DAYS.between(from, to) + 1 > 92)
            throw ApiException(ErrorCode.PERIOD_TOO_LONG)

        val counts = notificationDeliveryResultRepository.countDaily(from, to, channel).associateBy { LocalDate.parse(it.day) }

        return from.datesUntil(to.plusDays(1)).map { date ->
            counts[date]?.let { DailyStatResponse(date, it.total, it.success, it.failed) }
                ?: DailyStatResponse(date, 0, 0, 0)
        }.toList()
    }

    companion object {
        /** V1 마이그레이션의 UNIQUE KEY 이름 */
        private const val NOTIFICATION_ID_UNIQUE = "uk_notification_id"
    }
}

/**
 * 원인 체인에서 Hibernate 제약 위반 예외를 찾아 제약 이름을 확인한다.
 * MySQL 8은 이름을 "테이블명.제약명"으로 줄 수 있어 마지막 부분으로 비교한다.
 */
private fun DataIntegrityViolationException.isViolationOf(constraint: String): Boolean =
    generateSequence<Throwable>(this) { it.cause }
        .filterIsInstance<ConstraintViolationException>()
        .firstOrNull()
        ?.constraintName
        ?.substringAfterLast('.')
        .equals(constraint, ignoreCase = true)
