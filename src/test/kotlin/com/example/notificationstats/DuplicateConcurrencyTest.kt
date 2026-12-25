package com.example.notificationstats

import com.example.notificationstats.stats.domain.NotificationDeliveryResultRepository
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.client.TestRestTemplate
import org.springframework.context.annotation.Import
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 같은 결과가 동시에 여러 번 들어오는 상황(2단계 문제)을 재현한다.
 *
 * - 요청마다 각자 커밋돼야 하므로 @Transactional을 붙이지 않고, 데이터는 직접 지운다.
 * - MockMvc는 동시 사용을 보장하지 않아 실제 서버(RANDOM_PORT)에 HTTP로 보낸다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration::class)
class DuplicateConcurrencyTest {

    @Autowired lateinit var rest: TestRestTemplate
    @Autowired lateinit var repository: NotificationDeliveryResultRepository

    @BeforeEach
    @AfterEach
    fun cleanUp() = repository.deleteAll()

    @Test
    fun `같은 결과를 동시에 10번 보내도 1건만 저장되고 나머지는 409다`() {
        val threadCount = 10
        val body = """{"notificationId":"dup-1","channel":"EMAIL","status":"SUCCESS","completedAt":"2026-11-07T06:00:00Z"}"""
        val headers = HttpHeaders().apply { contentType = MediaType.APPLICATION_JSON }

        val pool = Executors.newFixedThreadPool(threadCount)
        val ready = CountDownLatch(threadCount)  // 모든 스레드가 대기선에 섰는지
        val start = CountDownLatch(1)            // 동시에 출발시키는 신호
        val done = CountDownLatch(threadCount)   // 모두 끝났는지
        val statuses = ConcurrentLinkedQueue<Int>()

        repeat(threadCount) {
            pool.submit {
                try {
                    ready.countDown()
                    start.await()
                    val response = rest.postForEntity("/api/v1/delivery-results", HttpEntity(body, headers), String::class.java)
                    statuses += response.statusCode.value()   // 스레드 안에서는 모으기만 한다
                } finally {
                    done.countDown()
                }
            }
        }
        ready.await()
        start.countDown()
        val finished = done.await(10, TimeUnit.SECONDS)
        pool.shutdown()

        // 검증은 메인 스레드에서 한다 (스레드 안 단언은 실패해도 테스트가 모른다)
        assertTrue(finished, "10초 안에 모든 요청이 끝나야 한다")
        assertEquals(threadCount, statuses.size)
        assertEquals(1, repository.count())
        assertTrue(statuses.none { it >= 500 }, "서버 오류 응답이 있다: $statuses")
        // 처음 반영된 1건만 201, 나머지는 같은 결과 재전송이라 409
        assertEquals(1, statuses.count { it == 201 }, "201 응답 수: $statuses")
        assertEquals(threadCount - 1, statuses.count { it == 409 }, "409 응답 수: $statuses")
    }
}
