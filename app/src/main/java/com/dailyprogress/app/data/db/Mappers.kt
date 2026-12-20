package com.dailyprogress.app.data.db

import com.dailyprogress.app.data.db.entity.PlanConfigColumns
import com.dailyprogress.app.data.db.entity.PlanEntity
import com.dailyprogress.app.data.db.entity.PlanRevisionEntity
import com.dailyprogress.app.data.db.entity.ProgressLogEntity
import com.dailyprogress.app.data.db.entity.TaskEntity
import com.dailyprogress.app.domain.model.Plan
import com.dailyprogress.app.domain.model.PlanRevision
import com.dailyprogress.app.domain.model.ProgressLog
import com.dailyprogress.app.domain.model.Task
import com.dailyprogress.app.domain.model.PlanConfig
import com.dailyprogress.app.domain.model.PlanStatus
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.model.WeekDayBits
import java.time.Instant
import java.time.LocalDate

fun PlanConfig.toColumns(): PlanConfigColumns = PlanConfigColumns(
    scheduleType = scheduleType.name,
    weekDays = WeekDayBits.encode(weekDays),
    timesPerWeek = timesPerWeek,
    valueType = valueType.name,
    unit = unit,
    targetValue = targetValue,
    endDate = endDate?.toEpochDay(),
    totalTarget = totalTarget,
    status = status.name,
)

fun PlanConfigColumns.toDomain(): PlanConfig = PlanConfig(
    scheduleType = ScheduleType.valueOf(scheduleType),
    weekDays = WeekDayBits.decode(weekDays),
    timesPerWeek = timesPerWeek,
    valueType = ValueType.valueOf(valueType),
    unit = unit,
    targetValue = targetValue,
    endDate = endDate?.let(LocalDate::ofEpochDay),
    totalTarget = totalTarget,
    status = PlanStatus.valueOf(status),
)

fun PlanEntity.toDomain(): Plan = Plan(
    id = id,
    title = title,
    startDate = LocalDate.ofEpochDay(startDate),
    config = config.toDomain(),
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
)

fun PlanRevisionEntity.toDomain(): PlanRevision = PlanRevision(
    id = id,
    planId = planId,
    effectiveFrom = LocalDate.ofEpochDay(effectiveFrom),
    config = config.toDomain(),
)

fun ProgressLogEntity.toDomain(): ProgressLog = ProgressLog(
    planId = planId,
    date = LocalDate.ofEpochDay(date),
    value = value,
    updatedAt = Instant.ofEpochMilli(updatedAt),
)

fun TaskEntity.toDomain(): Task = Task(
    id = id,
    title = title,
    date = LocalDate.ofEpochDay(date),
    doneAt = doneAt?.let(Instant::ofEpochMilli),
    createdAt = Instant.ofEpochMilli(createdAt),
    position = position,
)

fun Task.toEntity(): TaskEntity = TaskEntity(
    id = id,
    title = title,
    date = date.toEpochDay(),
    doneAt = doneAt?.toEpochMilli(),
    createdAt = createdAt.toEpochMilli(),
    position = position,
)
