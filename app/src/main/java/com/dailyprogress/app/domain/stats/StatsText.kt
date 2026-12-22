package com.dailyprogress.app.domain.stats

/** 把执行统计写成给模型看的几行。只用 APP 算出来的数字，不推算 */
object StatsText {
    /** 一天：总数一行，每个条目一行，每周几次的计划每个一行。没有应做项时只有一句 */
    fun day(stats: DayStats): List<String> {
        if (stats.due == 0) return listOf("这一天没有应做项")
        val lines = mutableListOf("应做 ${stats.due}，已完成 ${stats.done}")
        stats.items.mapNotNullTo(lines, ::itemLine)
        for (goal in stats.weeklyGoals) lines += "${goal.title}（每周 ${goal.quota} 次）：本周已做 ${goal.doneThisWeek}/${goal.quota}"
        return lines
    }

    /** 还没到的日子条目没有状态，不写 */
    private fun itemLine(item: DayItem): String? {
        val value = item.value
        val target = item.targetValue
        val unit = item.valueType.displayUnit(item.unit)
        return when (item.kind) {
            ItemKind.TASK -> "临时任务「${item.title}」：" + if (item.state == ItemState.DONE) "已完成" else "未完成"
            ItemKind.PLAN -> when (item.state) {
                ItemState.DONE -> item.title + "：" + when {
                    value == null -> "已完成"
                    target == null -> "已完成，记录 ${Formatting.value(value, unit)}"
                    else -> "已完成，记录 ${Formatting.progress(value, target, unit)}"
                }
                ItemState.PARTIAL -> item.title + "：" + if (value != null && target != null) "部分完成，记录 ${Formatting.progress(value, target, unit)}" else "部分完成"
                ItemState.MISSED -> "${item.title}：未完成，没有记录"
                null -> null
            }
        }
    }

    /** 一段时间：整体一行，每个计划一行，有临时任务再写一行。没有应做项时只有一句 */
    fun period(stats: PeriodStats): List<String> {
        if (stats.due == 0) return listOf("本期没有应做项")
        val lines = mutableListOf<String>()
        val rate = StatsCalculator.completionRate(stats.due, stats.done)
        lines += "整体：应做 ${stats.due}，已完成 ${stats.done}" + (rate?.let { "，完成率 $it%" } ?: "")
        for (plan in stats.plans) {
            val name = if (plan.schedule.isEmpty()) plan.title else "${plan.title}（${plan.schedule}）"
            val total = plan.totalValue?.let { "，累计 ${Formatting.value(it, plan.valueType.displayUnit(plan.unit))}" } ?: ""
            lines += "$name：应做 ${plan.due}，完成 ${plan.done}$total"
        }
        if (stats.tasksDue > 0) lines += "临时任务：应做 ${stats.tasksDue}，完成 ${stats.tasksDone}"
        return lines
    }
}
