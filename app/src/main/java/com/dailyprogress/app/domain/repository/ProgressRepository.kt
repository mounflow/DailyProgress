package com.dailyprogress.app.domain.repository

import com.dailyprogress.app.domain.model.ProgressLog
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface ProgressRepository {
    fun observeLogs(): Flow<List<ProgressLog>>                        // 按日期升序
    suspend fun save(planId: Long, date: LocalDate, value: Double?)  // 同一天已有记录就覆盖；value 为 null 表示仅打卡
    suspend fun get(planId: Long, date: LocalDate): ProgressLog?     // 没有记录时是 null
    suspend fun delete(planId: Long, date: LocalDate)
}
