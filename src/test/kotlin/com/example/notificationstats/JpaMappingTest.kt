package com.example.notificationstats

import com.example.notificationstats.common.ApiException
import com.example.notificationstats.stats.domain.Channel
import com.example.notificationstats.stats.domain.DeliveryStatus
import com.example.notificationstats.stats.domain.FailureReason
import com.example.notificationstats.stats.domain.NotificationDeliveryResult
import com.example.notificationstats.stats.domain.NotificationDeliveryResultRepository
import jakarta.persistence.EntityManager
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull

/** 엔티티가 V1 테이블과 맞는지 확인한다. (컨텍스트가 뜨면 ddl-auto: validate도 통과한 것) */
@IntegrationTest
@Transactional
class JpaMappingTest {

    @Autowired lateinit var repository: NotificationDeliveryResultRepository
    @Autowired lateinit var entityManager: EntityManager

    @Test
    fun `저장한 결과를 다시 읽으면 값과 UTC 시각이 그대로다`() {
        val completedAt = Instant.parse("2026-11-07T05:30:00.123Z") // DATETIME(3) 정밀도
        repository.saveAndFlush(
            NotificationDeliveryResult(
                notificationId = "jpa-test-1",
                channel = Channel.TEAMS,
                status = DeliveryStatus.FAILED,
                failureReason = FailureReason.RATE_LIMITED,
                completedAt = completedAt,
            ),
        )
        entityManager.clear() // 1차 캐시를 비워 DB에서 다시 읽는다.

        val found = assertNotNull(repository.findByNotificationId("jpa-test-1"))
        assertEquals(Channel.TEAMS, found.channel)
        assertEquals(DeliveryStatus.FAILED, found.status)
        assertEquals(FailureReason.RATE_LIMITED, found.failureReason)
        assertEquals(completedAt, found.completedAt)
        assertNotNull(found.createdAt) // DB 기본값으로 채워졌다.
    }

    @Test
    fun `성공인데 실패 사유가 있으면 만들 수 없다`() {
        assertFailsWith<ApiException> {
            NotificationDeliveryResult("jpa-test-2", Channel.EMAIL, DeliveryStatus.SUCCESS, FailureReason.UNKNOWN, Instant.now())
        }
    }
}
