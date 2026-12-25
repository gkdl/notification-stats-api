package com.example.notificationstats

import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * 5단계: 날짜별 확정 여부(final)와 미래 날짜 거절.
 * 확정 규칙은 한국 날짜 D+2 00:00부터 확정(finalize-after-days = 2).
 * "지금"을 테스트마다 정할 수 있도록 Clock을 MutableClock으로 바꿔 끼운다.
 *
 * 한국 2026-12-26 00:00 = UTC 2026-12-25T15:00:00Z
 */
@IntegrationTest
@AutoConfigureMockMvc
@Transactional
class DailyStatFinalTest {

    @Autowired lateinit var mockMvc: MockMvc
    @Autowired lateinit var clock: MutableClock

    @BeforeEach
    fun resetClock() {
        clock.instant = Instant.parse("2026-12-26T00:00:00Z") // 한국 12/26 09:00
    }

    @Test
    fun `D+2부터 확정이고 어제와 오늘은 아직 확정이 아니다`() {
        mockMvc.get("/api/v1/notification-stats/daily") {
            param("from", "2026-12-24")
            param("to", "2026-12-26")
        }.andExpect {
            status { isOk() }
            jsonPath("$[0].date") { value("2026-12-24") }
            jsonPath("$[0].final") { value(true) }
            jsonPath("$[1].date") { value("2026-12-25") }
            jsonPath("$[1].final") { value(false) }
            jsonPath("$[2].date") { value("2026-12-26") }
            jsonPath("$[2].final") { value(false) }
        }
    }

    @Test
    fun `결과가 있는 날짜도 같은 규칙으로 확정 여부가 정해진다`() {
        save("final-1", "2026-12-24T03:00:00Z") // 한국 12/24 12:00
        save("final-2", "2026-12-25T03:00:00Z") // 한국 12/25 12:00

        mockMvc.get("/api/v1/notification-stats/daily") {
            param("from", "2026-12-24")
            param("to", "2026-12-25")
        }.andExpect {
            status { isOk() }
            jsonPath("$[0].total") { value(1) }
            jsonPath("$[0].final") { value(true) }
            jsonPath("$[1].total") { value(1) }
            jsonPath("$[1].final") { value(false) }
        }
    }

    @Test
    fun `한국 D+2 정각 직전에는 미확정, 정각부터 확정이다`() {
        clock.instant = Instant.parse("2026-12-25T14:59:59.999Z") // 한국 12/25 23:59:59.999
        assertFinal("2026-12-24", false)

        clock.instant = Instant.parse("2026-12-25T15:00:00Z") // 한국 12/26 00:00
        assertFinal("2026-12-24", true)
    }

    @Test
    fun `UTC로는 아직 D+1이어도 한국 날짜가 D+2면 확정이다`() {
        clock.instant = Instant.parse("2026-12-25T23:00:00Z") // UTC 12/25, 한국 12/26 08:00
        assertFinal("2026-12-24", true)
    }

    @Test
    fun `오늘까지는 조회되고 내일이 들어가면 400(PERIOD_FUTURE)`() {
        mockMvc.get("/api/v1/notification-stats/daily") {
            param("from", "2026-12-26")
            param("to", "2026-12-26")
        }.andExpect { status { isOk() } }

        mockMvc.get("/api/v1/notification-stats/daily") {
            param("from", "2026-12-26")
            param("to", "2026-12-27")
        }.andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("PERIOD_FUTURE") }
        }
    }

    @Test
    fun `미래 판단도 한국 날짜 기준이다`() {
        clock.instant = Instant.parse("2026-12-26T14:59:59.999Z") // 한국 12/26 23:59:59.999
        mockMvc.get("/api/v1/notification-stats/daily") {
            param("from", "2026-12-27")
            param("to", "2026-12-27")
        }.andExpect { status { isBadRequest() } }

        clock.instant = Instant.parse("2026-12-26T15:00:00Z") // 한국 12/27 00:00, UTC로는 아직 12/26
        mockMvc.get("/api/v1/notification-stats/daily") {
            param("from", "2026-12-27")
            param("to", "2026-12-27")
        }.andExpect { status { isOk() } }
    }

    private fun save(id: String, completedAt: String) {
        mockMvc.post("/api/v1/delivery-results") {
            contentType = MediaType.APPLICATION_JSON
            content = """{"notificationId":"$id","channel":"TEAMS","status":"SUCCESS","completedAt":"$completedAt"}"""
        }.andExpect { status { isCreated() } }
    }

    private fun assertFinal(day: String, expected: Boolean) {
        mockMvc.get("/api/v1/notification-stats/daily") {
            param("from", day)
            param("to", day)
        }.andExpect {
            status { isOk() }
            jsonPath("$[0].final") { value(expected) }
        }
    }

    /** 테스트에서 "지금"을 바꿔 가며 쓰는 시계. */
    class MutableClock(var instant: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = Clock.fixed(instant, zone)
        override fun instant(): Instant = instant
    }

    @TestConfiguration
    class FixedClockConfig {
        @Bean
        @Primary
        fun mutableClock(): MutableClock = MutableClock(Instant.parse("2026-12-26T00:00:00Z"))
    }
}
