package com.example.notificationstats

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.transaction.annotation.Transactional
import kotlin.test.assertEquals

/**
 * 4단계: 저장은 UTC, 조회·집계는 한국 날짜.
 * 한국 2026-01-16 00:00:00.000 = UTC 2026-01-15T15:00:00.000Z
 */
@IntegrationTest
@AutoConfigureMockMvc
@Transactional
class KstDateBoundaryTest {

    @Autowired lateinit var mockMvc: MockMvc
    @Autowired lateinit var jdbcClient: JdbcClient

    private fun save(id: String, completedAt: String) {
        mockMvc.post("/api/v1/delivery-results") {
            contentType = MediaType.APPLICATION_JSON
            content = """{"notificationId":"$id","channel":"TEAMS","status":"SUCCESS","completedAt":"$completedAt"}"""
        }.andExpect { status { isCreated() } }
    }

    /** 하루만 조회해 그날의 total을 돌려준다. */
    private fun totalOf(day: String): Int {
        val body = mockMvc.get("/api/v1/notification-stats/daily") {
            param("from", day)
            param("to", day)
        }.andExpect { status { isOk() } }.andReturn().response.contentAsString
        return Regex("\"total\":(\\d+)").find(body)!!.groupValues[1].toInt()
    }

    @Test
    fun `23시 59분과 00시 01분 결과가 각각 맞는 날짜에 집계된다`() {
        save("kst-2359", "2026-01-15T14:59:00Z") // 한국 1/15 23:59
        save("kst-0001", "2026-01-15T15:01:00Z") // 한국 1/16 00:01

        mockMvc.get("/api/v1/notification-stats/daily") {
            param("from", "2026-01-15")
            param("to", "2026-01-16")
        }.andExpect {
            status { isOk() }
            jsonPath("$[0].date") { value("2026-01-15") }
            jsonPath("$[0].total") { value(1) }
            jsonPath("$[1].date") { value("2026-01-16") }
            jsonPath("$[1].total") { value(1) }
        }
    }

    @Test
    fun `자정 직전은 전날, 정각과 직후는 다음 날로 집계된다`() {
        save("mid-before", "2026-01-15T14:59:59.999Z") // 한국 1/15 23:59:59.999
        save("mid-exact", "2026-01-15T15:00:00.000Z")  // 한국 1/16 00:00:00.000
        save("mid-after", "2026-01-15T15:00:00.001Z")  // 한국 1/16 00:00:00.001

        mockMvc.get("/api/v1/notification-stats/daily") {
            param("from", "2026-01-15")
            param("to", "2026-01-16")
        }.andExpect {
            status { isOk() }
            jsonPath("$[0].total") { value(1) }
            jsonPath("$[1].total") { value(2) }
        }
    }

    @Test
    fun `하루씩 따로 조회해도 자정 정각은 한 날짜에만 들어간다`() {
        save("mid-before", "2026-01-15T14:59:59.999Z")
        save("mid-exact", "2026-01-15T15:00:00.000Z")
        save("mid-after", "2026-01-15T15:00:00.001Z")

        val day15 = totalOf("2026-01-15")
        val day16 = totalOf("2026-01-16")

        assertEquals(1, day15)
        assertEquals(2, day16)
        assertEquals(3, day15 + day16, "자정 정각이 두 날짜에 겹치면 합이 4가 된다")
    }

    @Test
    fun `한국 새벽 결과는 UTC 날짜가 아니라 한국 날짜로 조회된다`() {
        save("kst-dawn", "2026-01-15T16:00:00Z") // 한국 1/16 01:00, UTC 날짜는 1/15

        assertEquals(0, totalOf("2026-01-15"))
        assertEquals(1, totalOf("2026-01-16"))
    }

    @Test
    fun `completed_at은 요청한 UTC 시각 그대로 밀리초까지 저장된다`() {
        save("raw-1", "2026-01-15T15:00:00.123Z")

        val stored = jdbcClient.sql(
            "SELECT DATE_FORMAT(completed_at, '%Y-%m-%d %H:%i:%s.%f') FROM notification_delivery_result WHERE notification_id = 'raw-1'",
        ).query(String::class.java).single()

        // JVM이나 DB 시간대로 바뀌었다면 시각이 몇 시간 어긋난다
        assertEquals("2026-01-15 15:00:00.123000", stored)
    }
}
