package com.example.notificationstats

import com.example.notificationstats.stats.domain.Channel
import com.example.notificationstats.stats.domain.DeliveryStatus
import com.example.notificationstats.stats.domain.FailureReason
import com.example.notificationstats.stats.domain.NotificationDeliveryResultRepository
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.transaction.annotation.Transactional

/** 기초 흐름: 결과를 저장하고 날짜별 건수로 조회한다. */
@IntegrationTest
@AutoConfigureMockMvc
@Transactional
class NotificationStatsApiTest {

    @Autowired lateinit var mockMvc: MockMvc
    @Autowired lateinit var repository: NotificationDeliveryResultRepository

    private fun postResult(json: String) {
        post(json).andExpect { status { isCreated() } }
    }

    private fun post(json: String): ResultActionsDsl =
        mockMvc.post("/api/v1/delivery-results") {
            contentType = MediaType.APPLICATION_JSON
            content = json
        }

    @Test
    fun `저장한 결과를 날짜별 건수로 조회된다`() {
        postResult("""{"notificationId":"api-1","channel":"TEAMS","status":"SUCCESS","completedAt":"2026-11-07T05:30:00Z"}""")
        postResult("""{"notificationId":"api-2","channel":"EMAIL","status":"FAILED","failureReason":"RATE_LIMITED","completedAt":"2026-11-07T06:00:00Z"}""")
        postResult("""{"notificationId":"api-3","channel":"SMS","status":"SUCCESS","completedAt":"2026-11-08T01:00:00Z"}""")

        mockMvc.get("/api/v1/notification-stats/daily") {
            param("from", "2026-11-07")
            param("to", "2026-11-08")
        }.andExpect {
            status { isOk() }
            jsonPath("$.length()") { value(2) }
            jsonPath("$[0].date") { value("2026-11-07") }
            jsonPath("$[0].total") { value(2) }
            jsonPath("$[0].success") { value(1) }
            jsonPath("$[0].failed") { value(1) }
            jsonPath("$[1].date") { value("2026-11-08") }
            jsonPath("$[1].total") { value(1) }
        }
    }
    
    @Test
    fun `저장한 결과를 채널별로 조회된다`() {
        postResult("""{"notificationId":"api-1","channel":"TEAMS","status":"SUCCESS","completedAt":"2026-11-07T05:30:00Z"}""")
        postResult("""{"notificationId":"api-2","channel":"EMAIL","status":"FAILED","failureReason":"RATE_LIMITED","completedAt":"2026-11-07T06:00:00Z"}""")
        postResult("""{"notificationId":"api-3","channel":"SMS","status":"SUCCESS","completedAt":"2026-11-08T01:00:00Z"}""")

        mockMvc.get("/api/v1/notification-stats/daily") {
            param("from", "2026-11-07")
            param("to", "2026-11-08")
            param("channel", "TEAMS")
        }.andExpect {
            status { isOk() }
            jsonPath("$.length()") { value(2) }
            jsonPath("$[0].date") { value("2026-11-07") }
            jsonPath("$[0].total") { value(1) }
            jsonPath("$[0].success") { value(1) }
            jsonPath("$[0].failed") { value(0) }
            jsonPath("$[1].date") { value("2026-11-08") }
            jsonPath("$[1].total") { value(0) }
        }
    }

    @Test
    fun `결과가 없는 날도 응답에 들어간다`() {
        postResult("""{"notificationId":"api-1","channel":"TEAMS","status":"SUCCESS","completedAt":"2026-11-07T05:30:00Z"}""")
        postResult("""{"notificationId":"api-2","channel":"EMAIL","status":"FAILED","failureReason":"RATE_LIMITED","completedAt":"2026-11-07T06:00:00Z"}""")
        postResult("""{"notificationId":"api-3","channel":"SMS","status":"SUCCESS","completedAt":"2026-11-08T01:00:00Z"}""")

        mockMvc.get("/api/v1/notification-stats/daily") {
            param("from", "2026-11-05")
            param("to", "2026-11-08")
            param("channel", "TEAMS")
        }.andExpect {
            status { isOk() }
            jsonPath("$.length()") { value(4) }
            jsonPath("$[0].date") { value("2026-11-05") }
            jsonPath("$[0].total") { value(0) }
            jsonPath("$[1].date") { value("2026-11-06") }
            jsonPath("$[1].total") { value(0) }
            jsonPath("$[2].date") { value("2026-11-07") }
            jsonPath("$[2].total") { value(1) }
            jsonPath("$[2].success") { value(1) }
            jsonPath("$[2].failed") { value(0) }
            jsonPath("$[3].date") { value("2026-11-08") }
            jsonPath("$[3].total") { value(0) }
        }
    }

    @Test
    fun `92일은 조회된다`() {
        mockMvc.get("/api/v1/notification-stats/daily") {
            param("from", "2026-08-09")
            param("to", "2026-11-08")
        }.andExpect {
            status { isOk() }
            jsonPath("$.length()") { value(92) }
        }
    }

    @Test
    fun `93일부터 400(PERIOD_TOO_LONG)`() {
        mockMvc.get("/api/v1/notification-stats/daily") {
            param("from", "2026-08-08")
            param("to", "2026-11-08")
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("PERIOD_TOO_LONG") }
        }
    }

    @Test
    fun `from이 to보다 늦으면 400`() {
        postResult("""{"notificationId":"api-1","channel":"TEAMS","status":"SUCCESS","completedAt":"2026-11-07T05:30:00Z"}""")
        postResult("""{"notificationId":"api-2","channel":"EMAIL","status":"FAILED","failureReason":"RATE_LIMITED","completedAt":"2026-11-07T06:00:00Z"}""")
        postResult("""{"notificationId":"api-3","channel":"SMS","status":"SUCCESS","completedAt":"2026-11-08T01:00:00Z"}""")

        mockMvc.get("/api/v1/notification-stats/daily") {
            param("from", "2026-11-09")
            param("to", "2026-11-07")
        }.andExpect {
            status { isBadRequest() }
        }
    }

    @ParameterizedTest(name = "from={0}, to={1} → 400")
    @CsvSource(
        ",2026-11-07",          // from 없음
        "2026-11-09,",          // to 없음
        ",",                    // 둘 다 없음
    )
    fun `from이나 to가 없을 때`(from: String?, to: String?) {
        postResult("""{"notificationId":"api-1","channel":"TEAMS","status":"SUCCESS","completedAt":"2026-11-07T05:30:00Z"}""")
        postResult("""{"notificationId":"api-2","channel":"EMAIL","status":"FAILED","failureReason":"RATE_LIMITED","completedAt":"2026-11-07T06:00:00Z"}""")
        postResult("""{"notificationId":"api-3","channel":"SMS","status":"SUCCESS","completedAt":"2026-11-08T01:00:00Z"}""")

        mockMvc.get("/api/v1/notification-stats/daily") {
            from?.let { param("from", it) }
            to?.let { param("to", it) }
        }.andExpect {
            status { isBadRequest() }
        }
    }

    @Test
    fun `날짜 형식이 틀렸을 때`() {
        postResult("""{"notificationId":"api-1","channel":"TEAMS","status":"SUCCESS","completedAt":"2026-11-07T05:30:00Z"}""")
        postResult("""{"notificationId":"api-2","channel":"EMAIL","status":"FAILED","failureReason":"RATE_LIMITED","completedAt":"2026-11-07T06:00:00Z"}""")
        postResult("""{"notificationId":"api-3","channel":"SMS","status":"SUCCESS","completedAt":"2026-11-08T01:00:00Z"}""")

        mockMvc.get("/api/v1/notification-stats/daily") {
            param("from", "2026-211-09")
            param("to", "2026-11-07")
        }.andExpect {
            status { isBadRequest() }
        }
    }

    @Test
    fun `보낸 결과가 그대로 저장된다`() {
        postResult("""{"notificationId":"save-1","channel":"EMAIL","status":"FAILED","failureReason":"RATE_LIMITED","completedAt":"2026-11-07T06:00:00Z"}""")

        val saved = assertNotNull(repository.findByNotificationId("save-1"))
        assertEquals(Channel.EMAIL, saved.channel)
        assertEquals(DeliveryStatus.FAILED, saved.status)
        assertEquals(FailureReason.RATE_LIMITED, saved.failureReason)
        assertEquals(Instant.parse("2026-11-07T06:00:00Z"), saved.completedAt)
    }

    @Test
    fun `notificationId가 비면 400이고 저장되지 않는다`() {
        mockMvc.post("/api/v1/delivery-results") {
            contentType = MediaType.APPLICATION_JSON
            content = """{"notificationId":"","channel":"EMAIL","status":"SUCCESS","completedAt":"2026-11-07T06:00:00Z"}"""
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("INVALID_REQUEST") }
            jsonPath("$.errors.notificationId") { value("알림 ID는 필수입니다.") }
        }

        assertEquals(0, repository.count())
    }

    @Test
    fun `SUCCESS인데 failureReason이 있다`() {
        mockMvc.post("/api/v1/delivery-results") {
            contentType = MediaType.APPLICATION_JSON
            content = """{"notificationId":"save-1","channel":"EMAIL","status":"SUCCESS","completedAt":"2026-11-07T06:00:00Z","failureReason":"RATE_LIMITED"}"""
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("INVALID_REQUEST") }
            jsonPath("$.detail") { value("실패(FAILED)일 때만 실패 사유를 보낼 수 있습니다.") }
            jsonPath("$.errors") { doesNotExist() }
        }

        assertEquals(0, repository.count())
    }

    // ── 2·3단계: 같은 notificationId가 다시 올 때 ──

    @Test
    fun `같은 결과를 다시 보내면 409이고 1건만 남는다`() {
        val json = """{"notificationId":"dup-1","channel":"EMAIL","status":"SUCCESS","completedAt":"2026-11-07T06:00:00Z"}"""
        postResult(json)

        post(json).andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("DUPLICATE_ENTRY") }
        }
        assertEquals(1, repository.count())
    }

    @Test
    fun `실패 후 성공 순서로 오면 성공으로 갱신된다`() {
        postResult("""{"notificationId":"order-1","channel":"EMAIL","status":"FAILED","failureReason":"RATE_LIMITED","completedAt":"2026-11-07T06:00:00Z"}""")
        postResult("""{"notificationId":"order-1","channel":"EMAIL","status":"SUCCESS","completedAt":"2026-11-07T06:05:00Z"}""")

        val saved = assertNotNull(repository.findByNotificationId("order-1"))
        assertEquals(DeliveryStatus.SUCCESS, saved.status)
        assertNull(saved.failureReason)
        assertEquals(Instant.parse("2026-11-07T06:05:00Z"), saved.completedAt)
    }

    @Test
    fun `늦게 도착한 옛 실패 결과는 409이고 성공 상태가 그대로다`() {
        postResult("""{"notificationId":"order-2","channel":"EMAIL","status":"SUCCESS","completedAt":"2026-11-07T06:05:00Z"}""")

        post("""{"notificationId":"order-2","channel":"EMAIL","status":"FAILED","failureReason":"RATE_LIMITED","completedAt":"2026-11-07T06:00:00Z"}""")
            .andExpect { status { isConflict() } }

        val saved = assertNotNull(repository.findByNotificationId("order-2"))
        assertEquals(DeliveryStatus.SUCCESS, saved.status)
        assertNull(saved.failureReason)
        assertEquals(Instant.parse("2026-11-07T06:05:00Z"), saved.completedAt)
    }

    @Test
    fun `완료 시각이 같은데 상태가 다르면 409이고 처음 결과가 그대로다`() {
        postResult("""{"notificationId":"tie-1","channel":"EMAIL","status":"FAILED","failureReason":"RATE_LIMITED","completedAt":"2026-11-07T06:00:00Z"}""")

        // 같은 시각에 다른 상태는 생기지 않는다고 보고, 더 늦은 결과만 반영하는 규칙대로 기존 값을 유지한다
        post("""{"notificationId":"tie-1","channel":"EMAIL","status":"SUCCESS","completedAt":"2026-11-07T06:00:00Z"}""")
            .andExpect {
                status { isConflict() }
                jsonPath("$.code") { value("DUPLICATE_ENTRY") }
            }

        val saved = assertNotNull(repository.findByNotificationId("tie-1"))
        assertEquals(DeliveryStatus.FAILED, saved.status)
        assertEquals(FailureReason.RATE_LIMITED, saved.failureReason)
        assertEquals(Instant.parse("2026-11-07T06:00:00Z"), saved.completedAt)
    }

    @Test
    fun `결과가 바뀌어도 전체 건수는 그대로다`() {
        postResult("""{"notificationId":"order-3","channel":"EMAIL","status":"FAILED","failureReason":"RATE_LIMITED","completedAt":"2026-11-07T06:00:00Z"}""")
        postResult("""{"notificationId":"order-3","channel":"EMAIL","status":"SUCCESS","completedAt":"2026-11-07T06:05:00Z"}""")

        mockMvc.get("/api/v1/notification-stats/daily") {
            param("from", "2026-11-07")
            param("to", "2026-11-07")
        }.andExpect {
            status { isOk() }
            jsonPath("$[0].total") { value(1) }
            jsonPath("$[0].success") { value(1) }
            jsonPath("$[0].failed") { value(0) }
        }
    }
}
