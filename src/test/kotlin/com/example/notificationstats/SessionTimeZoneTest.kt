package com.example.notificationstats

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.simple.JdbcClient
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * T13. 애플리케이션 커넥션의 MySQL 세션 시간대가 UTC인지 확인한다.
 */
@IntegrationTest
class SessionTimeZoneTest(
    @Autowired private val jdbcClient: JdbcClient,
) {

    @AfterEach
    fun cleanUp() {
        jdbcClient.sql("DELETE FROM notification_delivery_result").update()
    }

    @Test
    fun `세션 시간대는 +00 00이다`() {
        val sessionTimeZone = jdbcClient.sql("SELECT @@session.time_zone")
            .query(String::class.java)
            .single()

        assertEquals("+00:00", sessionTimeZone)
    }

    @Test
    fun `NOW와 UTC_TIMESTAMP의 차이가 0이다`() {
        val diffSeconds = jdbcClient.sql("SELECT TIMESTAMPDIFF(SECOND, UTC_TIMESTAMP(3), NOW(3))")
            .query(Long::class.java)
            .single()

        assertEquals(0L, diffSeconds)
    }

    @Test
    fun `created_at 기본값이 UTC로 저장된다`() {
        jdbcClient.sql(
            """
            INSERT INTO notification_delivery_result
              (notification_id, channel, status, failure_reason, completed_at)
            VALUES ('tz-1', 'TEAMS', 'SUCCESS', NULL, UTC_TIMESTAMP(3))
            """.trimIndent(),
        ).update()

        val diffSeconds = jdbcClient.sql(
            """
            SELECT TIMESTAMPDIFF(SECOND, created_at, UTC_TIMESTAMP(3))
            FROM notification_delivery_result
            WHERE notification_id = 'tz-1'
            """.trimIndent(),
        ).query(Long::class.java).single()

        // 세션 시간대가 KST였다면 차이가 약 -32400초(9시간)로 나온다.
        assertTrue(abs(diffSeconds) <= 5, "created_at과 UTC 현재 시각 차이: ${diffSeconds}초")
    }
}
