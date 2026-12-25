package com.example.notificationstats.common

/**
 * 비즈니스 규칙 위반을 알리는 예외. 서비스에서 던지고 ErrorHandler가 ProblemDetail로 바꾼다.
 *
 * 예: throw ApiException(ErrorCode.INVALID_DATE_RANGE)
 *     throw ApiException(ErrorCode.INVALID_REQUEST, "조회 기간은 최대 92일입니다.")
 *
 * @param detail 응답 detail에 넣을 메시지. 없으면 ErrorCode의 기본 메시지를 쓴다.
 */
class ApiException(
    val errorCode: ErrorCode,
    detail: String? = null,
    cause: Throwable? = null,
) : RuntimeException(detail ?: errorCode.message, cause)
