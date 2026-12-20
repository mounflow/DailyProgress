package com.dailyprogress.app.testutil

import com.dailyprogress.app.data.db.AppDatabase
import com.dailyprogress.app.data.db.entity.PlanConfigColumns
import com.dailyprogress.app.data.db.entity.PlanEntity
import java.time.LocalDate

/** 插一条进行中的“每天 · 仅打卡”计划。执行记录有外键，必须指向一条存在的计划。 */
suspend fun AppDatabase.seedPlan(id: Long = 1, title: String = "计划", startDate: LocalDate = LocalDate.of(2026, 12, 1)) {
    planDao().insert(
        PlanEntity(
            id = id, title = title, startDate = startDate.toEpochDay(),
            config = PlanConfigColumns("DAILY", 0, null, "NONE", null, null, null, null, "ACTIVE"),
            createdAt = 1L, updatedAt = 1L,
        ),
    )
}
