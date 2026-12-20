package com.dailyprogress.app.domain.model

import java.time.Instant
import java.time.LocalDate

data class Task(
    val id: Long,
    val title: String,
    val date: LocalDate,
    val doneAt: Instant?,
    val createdAt: Instant,
    val position: Int,
)
