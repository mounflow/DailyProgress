package com.dailyprogress.app.domain.usecase.ai

import com.dailyprogress.app.ai.model.ToolCall
import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.PlanInput
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.testutil.Fixtures.d
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createTestContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class DataEngineTest {
    @get:Rule val main = MainDispatcherRule()
    private val clock = MutableClock(Instant.parse("2026-12-23T08:00:00Z"))
    private lateinit var container: AppContainer
    private val allowed: suspend (String) -> Boolean = { true }
    private val denied: suspend (String) -> Boolean = { false }

    @Before fun setUp() { container = runBlocking { createTestContainer(clock) } }
    @After fun tearDown() { container.close() }

    private val engine get() = container.dataEngine
    private val today = d("2026-12-23")

    private suspend fun call(name: String, args: String, confirm: suspend (String) -> Boolean = denied) =
        engine.execute(ToolCall("call_1", name, args), confirm)

    private suspend fun entry(title: String, content: String, createdAt: Instant = clock.instant()): Long =
        container.workspaceRepository.save(WorkspaceEntry(title = title, content = content, createdAt = createdAt, updatedAt = createdAt))

    @Test fun `overview shows today, plans, tasks, entries and stage progress`() = runTest(main.dispatcher) {
        val plan = container.planRepository.create(
            PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0, endDate = d("2027-01-31"), totalTarget = 1000.0),
            d("2026-12-01"),
        )
        container.progressRepository.save(plan, today, 50.0)
        container.taskRepository.add("取快递", today)
        entry("C 语言笔记", "malloc 的用法")
        val text = engine.overview().joinToString("\n")
        assertTrue(text, text.contains("2026-12-23"))
        assertTrue(text, text.contains("背单词"))
        assertTrue(text, text.contains("阶段进度 50/1000"))
        assertTrue(text, text.contains("取快递"))
        assertTrue(text, text.contains("C 语言笔记"))
        assertTrue(text, text.contains("最近 7 天"))
    }

    @Test fun `read tools answer from the database without confirmation`() = runTest(main.dispatcher) {
        val plan = container.planRepository.create(
            PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0), d("2026-12-01"),
        )
        container.progressRepository.save(plan, today, 50.0)
        val id = entry("C 语言笔记", "malloc 的用法和 free")
        container.taskRepository.add("取快递", today)

        val stats = call("query_stats", """{"from":"2026-12-23","to":"2026-12-23"}""")
        assertTrue(stats, stats.contains("应做") && stats.contains("背单词"))
        val period = call("query_stats", """{"from":"2026-12-17","to":"2026-12-23"}""")
        assertTrue(period, period.contains("背单词") && period.contains("完成率"))
        val plans = call("list_plans", "{}")
        assertTrue(plans, plans.contains("背单词") && plans.contains("每天"))
        val found = call("search_entries", """{"query":"malloc"}""")
        assertTrue(found, found.contains("#$id") && found.contains("C 语言笔记"))
        assertTrue(call("search_entries", """{"query":"不存在的词"}""").contains("没有找到"))
        val read = call("read_entry", """{"id":$id}""")
        assertTrue(read, read.contains("malloc 的用法和 free"))
        val tasks = call("list_tasks", """{"from":"2026-12-23","to":"2026-12-23"}""")
        assertTrue(tasks, tasks.contains("取快递"))
    }

    @Test fun `search filters by created date and ignores trash`() = runTest(main.dispatcher) {
        val old = entry("旧记录", "很久以前的 malloc")
        clock.advance(Duration.ofDays(2))
        val recent = entry("新记录", "今天的 malloc")
        val trashed = entry("删掉的", "malloc 回收站")
        container.workspaceRepository.moveToTrash(trashed)
        val all = call("search_entries", """{"query":"malloc"}""")
        assertTrue(all, all.contains("#$recent") && all.contains("#$old") && !all.contains("#$trashed"))
        val onlyRecent = call("search_entries", """{"query":"malloc","from":"2026-12-24"}""")
        assertTrue(onlyRecent, onlyRecent.contains("#$recent") && !onlyRecent.contains("#$old"))
    }

    @Test fun `write tools need confirmation and refused writes change nothing`() = runTest(main.dispatcher) {
        val refused = call("save_entry", """{"title":"草稿","content":"买牛奶"}""", denied)
        assertTrue(refused, refused.contains("没有允许"))
        assertEquals(0, container.workspaceRepository.observeEntries().first().size)

        val asked = StringBuilder()
        val ok = engine.execute(ToolCall("c1", "save_entry", """{"title":"草稿","content":"买牛奶","tags":["生活"]}""")) { asked.append(it); true }
        assertTrue(ok, ok.contains("已新建记录"))
        assertTrue(asked.toString(), asked.toString().contains("草稿"))
        val saved = container.workspaceRepository.observeEntries().first().single()
        assertEquals(listOf("生活"), saved.tags)

        val edited = call("edit_entry", """{"id":${saved.id},"content":"买牛奶和面包"}""", denied)
        assertTrue(edited, edited.contains("没有允许"))
        assertEquals("买牛奶", container.workspaceRepository.get(saved.id)!!.content)
        assertTrue(call("edit_entry", """{"id":${saved.id},"title":"购物"}""", allowed).contains("已修改"))
        assertEquals("购物", container.workspaceRepository.get(saved.id)!!.title)
        assertTrue(call("trash_entry", """{"id":${saved.id}}""", allowed).contains("回收站"))
        assertTrue(container.workspaceRepository.observeEntries().first().isEmpty())
    }

    @Test fun `progress and task writes work after confirmation`() = runTest(main.dispatcher) {
        val plan = container.planRepository.create(
            PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0), d("2026-12-01"),
        )
        val recorded = call("record_progress", """{"planId":$plan,"value":30}""", allowed)
        assertTrue(recorded, recorded.contains("已记录"))
        assertEquals(30.0, container.progressRepository.get(plan, today)!!.value!!, 0.0)
        val cleared = call("record_progress", """{"planId":$plan,"clear":true}""", allowed)
        assertTrue(cleared, cleared.contains("已清除"))
        assertNull(container.progressRepository.get(plan, today))
        val badValue = call("record_progress", """{"planId":$plan,"value":-1}""", allowed)
        assertTrue(badValue, badValue.contains("必须大于 0"))

        val added = call("add_task", """{"title":"取快递"}""", allowed)
        assertTrue(added, added.contains("已添加"))
        val task = container.taskRepository.observeTasks().first().single()
        assertTrue(call("set_task_done", """{"taskId":${task.id},"done":true}""", allowed).contains("已更新"))
        assertTrue(container.taskRepository.observeTasks().first().single().doneAt != null)
    }

    @Test fun `writes outside the recent 7 days are refused`() = runTest(main.dispatcher) {
        val old = entry("旧记录", "旧内容")
        clock.advance(Duration.ofDays(13)) // 现在 2027-01-05，旧记录是 12-23 创建的，超过 7 天
        val plan = container.planRepository.create(PlanInput("跑步", ScheduleType.DAILY, valueType = ValueType.NONE), d("2026-12-01"))
        val edited = call("edit_entry", """{"id":$old,"content":"改一下"}""", allowed)
        assertTrue(edited, edited.contains("只能修改最近 7 天"))
        assertEquals("旧内容", container.workspaceRepository.get(old)!!.content)
        assertTrue(call("trash_entry", """{"id":$old}""", allowed).contains("只能删除最近 7 天"))
        assertTrue(call("record_progress", """{"planId":$plan,"date":"2026-12-28"}""", allowed).contains("不在范围内"))
        assertTrue(call("add_task", """{"title":"补记","date":"2026-12-28"}""", allowed).contains("不在范围内"))
        // 窗口内（今天和之前 6 天）可以
        assertTrue(call("add_task", """{"title":"补记","date":"2026-12-30"}""", allowed).contains("已添加"))
        // 新建的记录总是在今天，可以改
        val fresh = engine.execute(ToolCall("c", "save_entry", """{"content":"新记录"}"""), allowed)
        assertTrue(fresh, fresh.contains("已新建记录"))
    }

    @Test fun `unknown tool and bad args are reported as text`() = runTest(main.dispatcher) {
        assertTrue(call("drop_database", "{}").contains("没有这个工具"))
        assertTrue(call("search_entries", "not json").contains("不是合法"))
        assertTrue(call("query_stats", """{"from":"2026-13-01","to":"2026-12-23"}""").contains("格式不对"))
    }
}
