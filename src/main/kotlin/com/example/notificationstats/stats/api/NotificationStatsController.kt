package com.example.notificationstats.stats.api

import com.example.notificationstats.stats.application.NotificationStatsService
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.ModelAttribute
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1")
class NotificationStatsController(
    private val notificationStatsService: NotificationStatsService,
) {
    /** 결과 1건 저장 */
    @PostMapping("/delivery-results")
    @ResponseStatus(HttpStatus.CREATED)
    fun saveResult(@Valid @RequestBody request: DeliveryResultRequest) {
        notificationStatsService.saveResult(request)
    }

    /** 기간 안의 날짜별 건수. 예: GET /api/v1/notification-stats/daily?from=2026-11-01&to=2026-11-07 */
    @GetMapping("/notification-stats/daily")
    fun getDailyStats(
        @Valid @ModelAttribute query: DailyStatsQuery,
    ): List<DailyStatResponse> =
        // @Valid를 통과했으므로 from, to는 null이 아니다.
        notificationStatsService.getDailyStats(query.from!!, query.to!!, query.channel)

}
