package com.example.notificationstats.stats.domain

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.LocalDate

interface NotificationDeliveryResultRepository : JpaRepository<NotificationDeliveryResult, Long> {
    fun findByNotificationId(notificationId: String): NotificationDeliveryResult?

    /**
     * 결과 1건을 넣거나, 이미 있으면 더 늦게 끝난 결과일 때만 바꾼다.
     * 비교와 갱신이 쿼리 한 번에 일어나므로 동시에 들어와도 옛 결과가 새 결과를 덮어쓰지 않는다.
     *
     * - 대입은 왼쪽부터 실행되므로 completed_at은 반드시 마지막에 바꾼다.
     * - VALUES(col)은 MySQL 8에서 deprecated지만 로컬 MariaDB와 같이 쓰려고 이 문법을 쓴다.
     *
     * @return 영향받은 행 수 (JDBC URL에 useAffectedRows=true 필요).
     *         1 = 새로 저장, 2 = 더 새로운 결과로 갱신, 0 = 같은 결과이거나 늦게 도착한 옛 결과
     */
    // 네이티브 쿼리는 영속성 컨텍스트를 거치지 않으므로, 실행 뒤 비워서 이미 읽어 둔 엔티티의 옛 값을 쓰지 않게 한다.
    @Modifying(clearAutomatically = true)
    @Transactional
    @Query(
        nativeQuery = true,
        value = """
            INSERT INTO notification_delivery_result
                (notification_id, channel, status, failure_reason, completed_at)
            VALUES (:notificationId, :channel, :status, :failureReason, :completedAt)
            ON DUPLICATE KEY UPDATE
                status         = IF(VALUES(completed_at) > completed_at, VALUES(status), status),
                failure_reason = IF(VALUES(completed_at) > completed_at, VALUES(failure_reason), failure_reason),
                completed_at   = GREATEST(VALUES(completed_at), completed_at)
        """,
    )
    fun upsertIfNewer(
        @Param("notificationId") notificationId: String,
        @Param("channel") channel: String,
        @Param("status") status: String,
        @Param("failureReason") failureReason: String?,
        @Param("completedAt") completedAt: Instant,
    ): Int

    /**
     * 날짜별 전체·성공·실패 건수. 결과가 없는 날짜는 행이 나오지 않는다.
     * 가장 단순한 형태의 집계다. (날짜 기준·성능은 문제 제기 문서 4·6단계에서 다룬다)
     */
    @Query(
        nativeQuery = true,
        value = """
            SELECT DATE_FORMAT(DATE(completed_at + INTERVAL 9 HOUR), '%Y-%m-%d')            AS day,
                   COUNT(*)                                         AS total,
                   CAST(SUM(status = 'SUCCESS') AS SIGNED)          AS success,
                   CAST(SUM(status = 'FAILED') AS SIGNED)           AS failed
            FROM notification_delivery_result
            WHERE completed_at >= TIMESTAMP(:from) - INTERVAL 9 HOUR
              AND completed_at <  TIMESTAMP(:to) + INTERVAL 1 DAY - INTERVAL 9 HOUR
              AND (:channel IS NULL OR channel = :channel)
            GROUP BY DATE_FORMAT(DATE(completed_at + INTERVAL 9 HOUR), '%Y-%m-%d')
            ORDER BY day
        """,
    )
    fun countDaily(@Param("from") from: LocalDate, @Param("to") to: LocalDate, @Param("channel") channel: String?): List<DailyCountRow>
}

/** countDaily 결과 한 행. 컬럼 별칭(day, total, success, failed)과 이름이 같아야 한다. */
interface DailyCountRow {
    val day: String
    val total: Long
    val success: Long
    val failed: Long
}
