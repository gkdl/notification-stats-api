package com.example.notificationstats

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataAccessException
import org.springframework.jdbc.core.simple.JdbcClient
import kotlin.test.assertEquals

@IntegrationTest
class MigrationTest(
    @Autowired private val jdbcClient: JdbcClient,
) {

    @AfterEach
    fun cleanUp() {
        jdbcClient.sql("DELETE FROM notification_delivery_result").update()
    }

    @Test
    fun `V1 마이그레이션으로 테이블이 만들어진다`() {
        val count = jdbcClient.sql(
            """
            SELECT COUNT(*) FROM information_schema.tables
            WHERE table_schema = DATABASE() AND table_name = 'notification_delivery_result'
            """.trimIndent(),
        ).query(Int::class.java).single()

        assertEquals(1, count)
    }

    @Test
    fun `같은 notification_id는 두 번 넣을 수 없다`() {
        insert("n-1", "SUCCESS", null)

        assertThrows<DataAccessException> {
            insert("n-1", "SUCCESS", null)
        }
    }

    @Test
    fun `정해지지 않은 상태값은 CHECK 제약에 걸린다`() {
        assertThrows<DataAccessException> {
            insert("n-2", "PENDING", null)
        }
    }

    @Test
    fun `실패인데 실패 사유가 없으면 CHECK 제약에 걸린다`() {
        assertThrows<DataAccessException> {
            insert("n-3", "FAILED", null)
        }
    }

    @Test
    fun `성공인데 실패 사유가 있으면 CHECK 제약에 걸린다`() {
        assertThrows<DataAccessException> {
            insert("n-4", "SUCCESS", "UNKNOWN")
        }
    }

    private fun insert(notificationId: String, status: String, failureReason: String?) {
        jdbcClient.sql(
            """
            INSERT INTO notification_delivery_result
              (notification_id, channel, status, failure_reason, completed_at)
            VALUES (:id, 'TEAMS', :status, :reason, UTC_TIMESTAMP(3))
            """.trimIndent(),
        )
            .param("id", notificationId)
            .param("status", status)
            .param("reason", failureReason)
            .update()
    }
}
