package com.dailyprogress.app.domain.stats

import com.dailyprogress.app.domain.model.PlanHistory
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.testutil.Fixtures.config
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.Fixtures.history
import com.dailyprogress.app.testutil.Fixtures.logs
import com.dailyprogress.app.testutil.Fixtures.task
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class StatsTextTest {
    private val day = d("2026-12-17")      // 周四

    private val histories: List<PlanHistory> = listOf(
        history(d("2026-12-01") to config(valueType = ValueType.COUNT, unit = "个", targetValue = 50.0), planId = 1, title = "背单词", logs = logs(1, day to 50.0)),
        history(d("2026-12-01") to config(valueType = ValueType.COUNT, unit = "页"), planId = 2, title = "读书", logs = logs(2, day to 30.0)),
        history(d("2026-12-01") to config(), planId = 3, title = "冥想", logs = logs(3, day to null)),
        history(d("2026-12-01") to config(valueType = ValueType.DURATION, targetValue = 90.0), planId = 4, title = "跑步", logs = logs(4, day to 45.0)),
        history(d("2026-12-01") to config(), planId = 5, title = "背古诗"),
        history(d("2026-12-01") to config(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3), planId = 6, title = "健身", logs = logs(6, d("2026-12-15") to null)),
    )

    @Test fun `a day lists the totals and every item with its value and target`() {
        val tasks = listOf(task(1, "还书", day), task(2, "取快递", day, done = true))
        assertEquals(
            listOf(
                "应做 7，已完成 4",
                "背单词：已完成，记录 50/50 个",
                "读书：已完成，记录 30 页",
                "冥想：已完成",
                "跑步：部分完成，记录 45/90 分钟",
                "背古诗：未完成，没有记录",
                "临时任务「还书」：未完成",
                "临时任务「取快递」：已完成",
                "健身（每周 3 次）：本周已做 1/3",
            ),
            StatsText.day(StatsCalculator.dayStats(day, day, histories, tasks)),
        )
    }

    @Test fun `a period lists the overall rate, every plan and the tasks`() {
        val stats = PeriodStats(
            from = d("2026-12-14"), to = d("2026-12-20"), due = 10, done = 7,
            plans = listOf(
                PlanStats(1, "背单词", ScheduleType.DAILY, ValueType.COUNT, "个", 50.0, 6, 3, 1, 160.0, null, schedule = "每天 · 50 个"),
                PlanStats(2, "健身", ScheduleType.WEEKLY_TIMES, ValueType.NONE, null, null, 3, 2, 0, null, null, schedule = "每周 3 次"),
                PlanStats(3, "拉伸", ScheduleType.DAILY, ValueType.DURATION, null, 30.0, 4, 3, 0, 95.0, null, schedule = "每天 · 30 分钟"),
            ),
            tasksDue = 2, tasksDone = 1, totals = emptyList(),
        )
        assertEquals(
            listOf(
                "整体：应做 10，已完成 7，完成率 70%",
                "背单词（每天 · 50 个）：应做 6，完成 3，累计 160 个",
                "健身（每周 3 次）：应做 3，完成 2",
                "拉伸（每天 · 30 分钟）：应做 4，完成 3，累计 1 小时 35 分钟",
                "临时任务：应做 2，完成 1",
            ),
            StatsText.period(stats),
        )
    }

    @Test fun `empty numbers do not invent lines`() {
        assertEquals(listOf("这一天没有应做项"), StatsText.day(DayStats(day, 0, 0, emptyList(), emptyList(), emptyList())))
        assertEquals(listOf("本期没有应做项"), StatsText.period(PeriodStats(day, day, 0, 0, emptyList(), 0, 0, emptyList())))
    }
}
