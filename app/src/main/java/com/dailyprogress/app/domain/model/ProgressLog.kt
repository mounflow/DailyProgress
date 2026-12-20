package com.dailyprogress.app.domain.model

import java.time.Instant
import java.time.LocalDate

data class ProgressLog(
    val planId: Long,
    val date: LocalDate,
    val value: Double?,
    val updatedAt: Instant,
)
