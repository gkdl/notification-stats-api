package com.example.notificationstats

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.testcontainers.containers.MySQLContainer
import org.testcontainers.utility.DockerImageName

/**
 * 통합 테스트용 MySQL 8.4.
 * 로컬 docker-compose와 같은 시간대 설정을 쓴다.
 * @ServiceConnection은 컨테이너의 jdbcUrl을 쓰므로 URL 파라미터도 여기서 붙인다.
 */
@TestConfiguration(proxyBeanMethods = false)
class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    fun mysqlContainer(): MySQLContainer<*> =
        MySQLContainer(DockerImageName.parse("mysql:8.4")).apply {
            withDatabaseName("notification_stats")
            withCommand(
                "--default-time-zone=+00:00",
                "--character-set-server=utf8mb4",
                "--collation-server=utf8mb4_0900_ai_ci",
            )
            withUrlParam("connectionTimeZone", "UTC")
            withUrlParam("forceConnectionTimeZoneToSession", "true")
            // upsert의 영향받은 행 수를 "조건에 맞은 행"이 아니라 "실제로 바뀐 행"으로 받는다 (변화 없음 = 0)
            withUrlParam("useAffectedRows", "true")
        }
}
