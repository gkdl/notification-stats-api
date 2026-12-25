package com.example.notificationstats.stats.api

import jakarta.validation.constraints.AssertTrue
import jakarta.validation.constraints.NotNull
import org.springframework.format.annotation.DateTimeFormat
import java.time.LocalDate

/**
 * 날짜별 건수 조회 조건. 쿼리 파라미터 from, to로 받는다.
 * 예: ?from=2026-11-01&to=2026-11-07
 *
 * 값이 빠졌을 때 검증 메시지를 내려면 nullable로 받아야 한다.
 * (non-null이면 검증 전에 객체 생성 단계에서 실패한다)
 */
data class DailyStatsQuery(
    @param:DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    @field:NotNull(message = "시작일(from)은 필수입니다.")
    var from: LocalDate?,

    @param:DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    @field:NotNull(message = "종료일(to)은 필수입니다.")
    var to: LocalDate?,

    var channel: String?,
) {
    /** 시작일 ≤ 종료일. 둘 중 하나가 없으면 @NotNull이 따로 잡으므로 여기서는 통과시킨다. */
    @get:AssertTrue(message = "시작일은 종료일보다 늦을 수 없습니다.")
    val isValidRange: Boolean
        get() = from == null || to == null || !from!!.isAfter(to)
}
