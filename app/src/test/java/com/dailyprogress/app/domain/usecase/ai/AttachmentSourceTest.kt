package com.dailyprogress.app.domain.usecase.ai

import com.dailyprogress.app.ai.model.ContextItem
import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.PlanInput
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.workspace.EntryMatcher
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class AttachmentSourceTest {
    // 周一凌晨两点（北京时间）：按别的时区算还是前一天，创建日期要按设备的时区算
    private val clock = MutableClock(Instant.parse("2026-12-20T18:00:00Z"), ZoneId.of("Asia/Shanghai"))
    private val today = d("2026-12-21")
    private lateinit var container: AppContainer

    @Before fun setUp() { container = createTestContainer(clock) }
    @After fun tearDown() { container.close() }

    private fun source() = AttachmentSource(container.workspaceRepository, container.planRepository, container.taskRepository, clock, Dispatchers.Unconfined)

    private suspend fun entry(title: String, content: String): Long {
        val now = clock.instant()
        return container.workspaceRepository.save(WorkspaceEntry(title = title, content = content, createdAt = now, updatedAt = now))
    }

    private suspend fun plan(title: String, start: LocalDate, type: ValueType = ValueType.NONE, unit: String? = null, target: Double? = null): Long =
        container.planRepository.create(PlanInput(title, ScheduleType.DAILY, valueType = type, unit = unit, targetValue = target), start)

    private suspend fun previousRate(from: LocalDate, to: LocalDate): Int? = source().periodStats(from, to).previousRate

    @Test fun `entries are searched the way the workspace searches`() = runTest {
        val b = entry("别的", "讲 malloc 的排查")
        entry("无关", "内容")
        val gone = entry("回收站里的 malloc", "四")
        container.workspaceRepository.moveToTrash(gone)
        val expected = EntryMatcher.search(container.workspaceRepository.observeEntries().first(), "malloc 排查", zone = clock.zone)
        assertEquals(listOf(b), expected.map { it.id })
        assertEquals(expected.map { it.id }, source().search("malloc 排查").first().map { it.id })
        // 新添一条，搜索结果跟着变
        val c = entry("malloc 排查记录", "五")
        assertEquals(listOf(c, b), source().search("malloc 排查").first().map { it.id })
    }

    @Test fun `a missing entry is null`() = runTest {
        assertNull(source().entry(99))
        val id = entry("标题", "正文")
        val item = source().entry(id)
        assertEquals(ContextItem.Entry(id, "标题", today, "正文"), item)
        // 在回收站里的也还给：去不去掉由调用的一方决定
        container.workspaceRepository.moveToTrash(id)
        assertEquals(item, source().entry(id))
    }

    @Test fun `period stats carry the previous period's rate only when it had due items`() = runTest {
        val words = plan("背单词", d("2026-12-01"), ValueType.COUNT, "个", 50.0)
        for (date in listOf("14", "15", "16", "18")) container.progressRepository.save(words, d("2026-12-$date"), 50.0)
        for (date in listOf("08", "11")) container.progressRepository.save(words, d("2026-12-$date"), 50.0)
        // 这家上周才开始：再前一周没有应做项
        plan("读书", d("2026-12-14"))
        container.taskRepository.add("取快递", d("2026-12-15"), done = true)
        val week = source().periodStats(d("2026-12-14"), d("2026-12-20"))
        assertEquals(
            listOf(
                "整体：应做 15，已完成 5，完成率 33%",
                "背单词（每天 · 50 个）：应做 7，完成 4，累计 200 个",
                "读书（每天）：应做 7，完成 0",
                "临时任务：应做 1，完成 1",
            ),
            week.lines,
        )
        assertEquals(d("2026-12-14"), week.from)
        assertEquals(d("2026-12-20"), week.to)
        // 紧挨在前面、同样长的 12-07 到 12-13：应做 7，完成 2
        assertEquals(29, week.previousRate)
        // 12-07 到 12-13 的前一段（11-30 到 12-06）有应做项，一次都没完成：是 0，不是没有
        assertEquals(0, previousRate(d("2026-12-07"), d("2026-12-13")))
        // 计划开始以前的那一段：没有应做项
        assertNull(previousRate(d("2026-11-23"), d("2026-11-29")))
        assertEquals(listOf("本期没有应做项"), source().periodStats(d("2026-11-23"), d("2026-11-29")).lines)
    }

    @Test fun `stats are recomputed when reloaded`() = runTest {
        val pushups = plan("俯卧撑", d("2026-12-01"))
        val entry = entry("今天的记录", "原来的内容")
        val attached = listOf(source().entry(entry)!!, source().dayStats(today), source().periodStats(d("2026-12-14"), d("2026-12-20")))
        assertEquals(listOf("应做 1，已完成 0", "俯卧撑：未完成，没有记录"), (attached[1] as ContextItem.DayStats).lines)
        assertEquals(listOf("整体：应做 7，已完成 0，完成率 0%", "俯卧撑（每天）：应做 7，完成 0"), (attached[2] as ContextItem.PeriodStats).lines)
        // 附带以后：记录改了、今天的进度记了、上周补记了一天、添了一个临时任务
        container.workspaceRepository.save(container.workspaceRepository.get(entry)!!.copy(content = "改过的内容"))
        container.progressRepository.save(pushups, today, null)
        container.progressRepository.save(pushups, d("2026-12-15"), null)
        container.taskRepository.add("取快递", today, done = true)
        val reloaded = source().reload(attached)
        assertEquals(3, reloaded.size)
        assertEquals("改过的内容", (reloaded[0] as ContextItem.Entry).content)
        assertEquals(today, (reloaded[0] as ContextItem.Entry).createdAt)
        assertEquals(today, (reloaded[1] as ContextItem.DayStats).date)
        assertEquals(listOf("应做 2，已完成 2", "俯卧撑：已完成", "临时任务「取快递」：已完成"), (reloaded[1] as ContextItem.DayStats).lines)
        assertEquals(listOf("整体：应做 7，已完成 1，完成率 14%", "俯卧撑（每天）：应做 7，完成 1"), (reloaded[2] as ContextItem.PeriodStats).lines)
    }

    @Test fun `a trashed entry is dropped on reload`() = runTest {
        val kept = entry("留下", "一")
        val trashed = entry("回收站", "二")
        val destroyed = entry("删掉", "三")
        val attached = listOf(kept, trashed, destroyed).map { source().entry(it)!! }
        container.workspaceRepository.moveToTrash(trashed)
        container.workspaceRepository.destroy(destroyed)
        assertEquals(listOf("留下"), source().reload(attached).map { (it as ContextItem.Entry).title })
    }
}
