package com.example.notificationstats.stats.domain

enum class FailureReason {
    /** 수신 거부 */
    RECIPIENT_REJECTED,

    /** 미가입 */
    RECIPIENT_NOT_FOUND,

    /** 호출 한도 초과 */
    RATE_LIMITED,

    UNKNOWN,
}
