package com.example.notificationstats

import com.example.notificationstats.stats.domain.NotificationDeliveryResultRepository
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.simple.JdbcClient
import org.testcontainers.containers.MySQLContainer
import org.testcontainers.utility.DockerImageName
import java.time.Instant
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 4단계: DB 서버의 기본 시간대가 UTC가 아니어도(+09:00) 저장값과 집계가 같은지 확인한다.
 * 애플리케이션은 JDBC URL(connectionTimeZone=UTC, forceConnectionTimeZoneToSession=true)로 세션을 UTC로 맞춘다.
 */
@SpringBootTest
@Import(DbServerTimeZoneTest.KstServerContainer::class)
class DbServerTimeZoneTest {

    @TestConfiguration(proxyBeanMethods = false)
    class KstServerContainer {
        @Bean
        @ServiceConnection
        fun mysqlKstServer(): MySQLContainer<*> =
            MySQLContainer(DockerImageName.parse("mysql:8.4")).apply {
                withDatabaseName("notification_stats")
                withCommand(
                    "--default-time-zone=+09:00", // 서버 기본 시간대를 일부러 한국으로
                    "--character-set-server=utf8mb4",
                    "--collation-server=utf8mb4_0900_ai_ci",
                )
                withUrlParam("connectionTimeZone", "UTC")
                withUrlParam("forceConnectionTimeZoneToSession", "true")
                withUrlParam("useAffectedRows", "true")
            }
    }

    @Autowired lateinit var jdbcClient: JdbcClient
    @Autowired lateinit var repository: NotificationDeliveryResultRepository

    @AfterEach
    fun cleanUp() {
        jdbcClient.sql("DELETE FROM notification_delivery_result").update()
    }

    @Test
    fun `서버 기본 시간대가 +09 00이어도 세션은 +00 00이다`() {
        val global = jdbcClient.sql("SELECT @@global.time_zone").query(String::class.java).single()
        val session = jdbcClient.sql("SELECT @@session.time_zone").query(String::class.java).single()

        assertEquals("+09:00", global)
        assertEquals("+00:00", session)
    }

    @Test
    fun `서버 기본 시간대가 달라도 completed_at과 created_at이 UTC로 저장된다`() {
        repository.upsertIfNewer("db-tz-1", "TEAMS", "SUCCESS", null, Instant.parse("2026-01-15T15:00:00Z"))

        val stored = jdbcClient.sql(
            "SELECT DATE_FORMAT(completed_at, '%Y-%m-%d %H:%i:%s') FROM notification_delivery_result WHERE notification_id = 'db-tz-1'",
        ).query(String::class.java).single()
        assertEquals("2026-01-15 15:00:00", stored)

        // created_at은 DB 기본값(CURRENT_TIMESTAMP)이라 세션 시간대를 따른다. 서버 시간대가 쓰였다면 약 9시간 어긋난다.
        val diffSeconds = jdbcClient.sql(
            "SELECT TIMESTAMPDIFF(SECOND, created_at, UTC_TIMESTAMP(3)) FROM notification_delivery_result WHERE notification_id = 'db-tz-1'",
        ).query(Long::class.java).single()
        assertTrue(abs(diffSeconds) <= 5, "created_at과 UTC 현재 시각 차이: ${diffSeconds}초")
    }

    @Test
    fun `서버 기본 시간대가 달라도 한국 날짜 집계가 같다`() {
        repository.upsertIfNewer("db-tz-2", "TEAMS", "SUCCESS", null, Instant.parse("2026-01-15T14:59:59.999Z")) // 한국 1/15
        repository.upsertIfNewer("db-tz-3", "TEAMS", "SUCCESS", null, Instant.parse("2026-01-15T15:00:00.000Z")) // 한국 1/16

        val rows = repository.countDaily(
            java.time.LocalDate.parse("2026-01-15"), java.time.LocalDate.parse("2026-01-16"), null,
        )
        assertEquals(listOf("2026-01-15" to 1L, "2026-01-16" to 1L), rows.map { it.day to it.total })
    }
}
