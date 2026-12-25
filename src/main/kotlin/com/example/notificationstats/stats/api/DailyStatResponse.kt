package com.example.notificationstats.stats.api

import java.time.LocalDate

data class DailyStatResponse(
    val date: LocalDate,
    val total: Long,
    val success: Long,
    val failed: Long,
    val final: Boolean,
)
