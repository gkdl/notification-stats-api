package com.example.notificationstats.common

import org.springframework.http.HttpStatus

/**
 * 에러 응답의 code 값과 기본 상태 코드·메시지.
 * 받는 쪽은 HTTP 상태와 이 이름(code)으로 분기한다.
 */
enum class ErrorCode(
    val status: HttpStatus,
    val message: String,
) {
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "요청 형식이 올바르지 않습니다."),
    INVALID_DATE_RANGE(HttpStatus.BAD_REQUEST, "시작일은 종료일보다 늦을 수 없습니다."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 내부 오류가 발생했습니다."),
    DUPLICATE_ENTRY(HttpStatus.CONFLICT, "이미 저장된 Notification ID입니다."),

    PERIOD_TOO_LONG(HttpStatus.BAD_REQUEST, "조회 기간이 너무 깁니다."),
    PERIOD_FUTURE(HttpStatus.BAD_REQUEST, "조회 기간에 오늘(한국 날짜) 이후 날짜가 들어 있습니다.")
}
