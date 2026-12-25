package com.example.notificationstats.stats.api

import com.example.notificationstats.stats.domain.Channel
import com.example.notificationstats.stats.domain.DeliveryStatus
import com.example.notificationstats.stats.domain.FailureReason
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.time.Instant

/** 발송 시스템이 보내는 결과 1건. completedAt 예: "2026-11-07T05:30:00Z" */
data class DeliveryResultRequest(
    @field:NotBlank(message = "알림 ID는 필수입니다.")
    @field:Size(max = 64, message = "알림 ID는 64자 이하여야 합니다.")
    val notificationId: String,
    val channel: Channel,
    val status: DeliveryStatus,
    val failureReason: FailureReason? = null,
    val completedAt: Instant,
) {

}
