package com.dailyprogress.app.data.db.entity

import androidx.room.ColumnInfo

// plan 和 plan_revision 共用的配置列
data class PlanConfigColumns(
    @ColumnInfo(name = "schedule_type") val scheduleType: String,        // ScheduleType.name
    @ColumnInfo(name = "week_days") val weekDays: Int,                   // WeekDayBits，其他排期为 0
    @ColumnInfo(name = "times_per_week") val timesPerWeek: Int?,
    @ColumnInfo(name = "value_type") val valueType: String,              // ValueType.name
    @ColumnInfo(name = "unit") val unit: String?,
    @ColumnInfo(name = "target_value") val targetValue: Double?,
    @ColumnInfo(name = "end_date") val endDate: Long?,                   // epoch day
    @ColumnInfo(name = "total_target") val totalTarget: Double?,
    @ColumnInfo(name = "status") val status: String,                     // PlanStatus.name
)
