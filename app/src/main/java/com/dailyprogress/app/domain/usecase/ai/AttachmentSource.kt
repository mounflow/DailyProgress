package com.dailyprogress.app.domain.usecase.ai

import com.dailyprogress.app.ai.model.ContextItem
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.repository.PlanRepository
import com.dailyprogress.app.domain.repository.TaskRepository
import com.dailyprogress.app.domain.repository.WorkspaceRepository
import com.dailyprogress.app.domain.stats.StatsCalculator
import com.dailyprogress.app.domain.stats.StatsText
import com.dailyprogress.app.domain.workspace.EntryMatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 对话时可以附带给模型的资料从哪来：搜记录、取一条记录、算某一天或某一段的执行统计。
 * 读的都是最新的内容；统计在计算线程上算。
 */
class AttachmentSource(
    private val workspace: WorkspaceRepository,
    private val plans: PlanRepository,
    private val tasks: TaskRepository,
    private val clock: Clock,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    /** 和工作区首页是同一个匹配（EntryMatcher.search），结果跟着库变 */
    fun search(query: String): Flow<List<WorkspaceEntry>> = workspace.observeEntries()
        .map { EntryMatcher.search(it, query, zone = clock.zone) }
        .flowOn(computeDispatcher)

    /** 记录没了是 null；在回收站里的也还给，去不去掉由调用的一方决定 */
    suspend fun entry(entryId: Long): ContextItem.Entry? = withContext(computeDispatcher) {
        workspace.get(entryId)?.let { ContextItem.Entry(it.id, it.title, it.createdAt.atZone(clock.zone).toLocalDate(), it.content) }
    }

    suspend fun dayStats(date: LocalDate): ContextItem.DayStats = withContext(computeDispatcher) {
        ContextItem.DayStats(date, StatsText.day(StatsCalculator.dayStats(date, today(), plans.observeHistories().first(), tasks.observeTasks().first())))
    }

    /** [previousRate] 是紧挨在前面、同样长的那一段的总体完成率；那一段没有应做项时是 null */
    suspend fun periodStats(from: LocalDate, to: LocalDate): ContextItem.PeriodStats = withContext(computeDispatcher) {
        val histories = plans.observeHistories().first()
        val allTasks = tasks.observeTasks().first()
        val stats = StatsCalculator.periodStats(from, to, today(), histories, allTasks)
        val length = ChronoUnit.DAYS.between(from, to) + 1
        val previous = StatsCalculator.periodStats(from.minusDays(length), from.minusDays(1), today(), histories, allTasks)
        ContextItem.PeriodStats(from, to, StatsText.period(stats), StatsCalculator.completionRate(previous.due, previous.done))
    }

    /** 按现在的内容重新取一遍：记录读最新的正文，统计重新算。记录没了、进了回收站的，不再给 */
    suspend fun reload(items: List<ContextItem>): List<ContextItem> = items.mapNotNull {
        when (it) {
            is ContextItem.Entry -> workspace.get(it.id)?.takeIf { entry -> entry.deletedAt == null }?.let { entry -> entry.toItem() }
            is ContextItem.DayStats -> dayStats(it.date)
            is ContextItem.PeriodStats -> periodStats(it.from, it.to)
        }
    }

    private fun WorkspaceEntry.toItem() = ContextItem.Entry(id, title, createdAt.atZone(clock.zone).toLocalDate(), content)

    private fun today() = LocalDate.now(clock)
}
