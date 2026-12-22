package com.dailyprogress.app.ui.ai

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.dailyprogress.app.ai.model.ContextItem
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.usecase.ai.ChatUseCases
import com.dailyprogress.app.model.Attachment
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class AttachSheetTest {
    @get:Rule val compose = createComposeRule()

    private val today = LocalDate.parse("2026-12-22")
    private val got = ArrayList<String>()

    private fun entry(id: Long, title: String) = WorkspaceEntry(id = id, title = title, content = "正文", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)
    private fun day(date: LocalDate) = ContextItem.DayStats(date, emptyList())
    private fun period(from: LocalDate) = ContextItem.PeriodStats(from, today, emptyList())

    private fun actions() = AttachActions(
        onClose = { got += "close" }, onToggleStats = { got += "stats ${ChatUseCases.itemKey(it)}" }, onSearch = { got += "search $it" },
        onToggleEntry = { got += "entry $it" }, onDone = { got += "done" },
    )

    /** 点弹层外面的遮罩关掉。点遮罩的左上角：内容高的时候遮罩的正中可能压在弹层自己身上 */
    private fun closeSheet() = compose.onNodeWithContentDescription("Close sheet").performTouchInput { click(Offset(4f, 4f)) }

    private fun sheet(state: AttachState) = compose.setContent {
        DailyProgressTheme { AttachSheet(state, actions(), today) }
    }

    @Test fun `stats and search results are offered`() {
        sheet(
            AttachState(
                options = listOf(
                    StatsOption(day(today), "今天的执行统计", picked = false, attached = false),
                    StatsOption(period(LocalDate.of(2026, 12, 21)), "本周的执行统计", picked = true, attached = false),
                    StatsOption(period(LocalDate.of(2026, 12, 1)), "本月的执行统计", picked = false, attached = false),
                ),
                query = "指", results = listOf(entry(3, "指针"), entry(4, "二级指针"), entry(5, "")), pending = listOf(period(LocalDate.of(2026, 12, 21))),
            ),
        )
        compose.onNodeWithTag("sheet-title").assertTextEquals("附带资料")
        compose.onNodeWithText("执行统计").assertIsDisplayed()
        // 三样各一行，小字写着管的是哪一天、哪一段
        listOf("今天的执行统计" to "今天", "本周的执行统计" to "12月21日–12月22日", "本月的执行统计" to "12月1日–12月22日").forEach { (title, span) ->
            compose.onNodeWithText(title).assertIsDisplayed()
            compose.onNodeWithText(span).assertIsDisplayed()
        }
        // 勾上的那行，圆是实心的（前面三个圆是三样统计，后面三个是搜出来的记录）
        val circles = compose.onAllNodes(isToggleable())
        assertEquals(6, circles.fetchSemanticsNodes().size)
        circles[0].assertIsOff()
        circles[1].assertIsOn()
        circles[2].assertIsOff()
        compose.onNodeWithTag("attach-stats-day").performClick()
        compose.runOnIdle { assertEquals(listOf("stats 一天2026-12-22"), got) }
        compose.onNodeWithTag("attach-stats-month").performClick()
        compose.runOnIdle { assertEquals("stats 一段2026-12-01/2026-12-22", got.last()) }
        // 搜记录
        compose.onNodeWithTag("attach-search").assertTextEquals("指")
        compose.onNodeWithTag("attach-search").performTextReplacement("指针")
        compose.runOnIdle { assertEquals("search 指针", got.last()) }
        compose.onNodeWithText("指针").assertIsDisplayed()
        compose.onNodeWithText("二级指针").assertIsDisplayed()
        // 没有标题的写正文第一行
        compose.onNodeWithText("正文").assertIsDisplayed()
        compose.onNodeWithTag("attach-entry-4").performClick()
        compose.runOnIdle { assertEquals("entry 4", got.last()) }
        compose.onNodeWithText("最多附带 5 条记录").assertDoesNotExist()
        compose.onNodeWithTag("attach-done").performClick()
        compose.runOnIdle { assertEquals("done", got.last()) }
        closeSheet()
        compose.runOnIdle { assertEquals("close", got.last()) }
    }

    @Test fun `an empty search says so`() {
        sheet(AttachState(query = "", results = emptyList()))
        compose.onNodeWithText("还没有记录").assertIsDisplayed()
    }

    @Test fun `attached entries are marked and cannot be picked again`() {
        sheet(
            AttachState(
                options = listOf(StatsOption(day(today), "今天的执行统计", picked = false, attached = true)),
                results = listOf(entry(3, "指针"), entry(4, "二级指针")), attachedEntries = setOf(3),
            ),
        )
        compose.onNodeWithText("已附带").assertIsDisplayed()
        compose.onNodeWithTag("attach-entry-3").assertIsNotEnabled()
        compose.onNodeWithTag("attach-entry-3").performClick()
        compose.onNodeWithTag("attach-stats-day").assertIsNotEnabled()
        compose.onNodeWithTag("attach-stats-day").performClick()
        // 已经附带过的那行动的圆也淡下去、点不了
        compose.onAllNodes(isToggleable())[0].assertIsNotEnabled()
        compose.runOnIdle { assertTrue(got.isEmpty()) }
        // 别的还能勾
        compose.onNodeWithTag("attach-entry-4").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf("entry 4"), got) }
    }

    @Test fun `a full list refuses more entries`() {
        sheet(AttachState(results = listOf(entry(3, "指针"), entry(4, "二级指针")), pending = listOf(ContextItem.Entry(3, "指针", today, "正文")), attachedEntries = setOf(1, 2), full = true))
        compose.onNodeWithTag("attach-full").assertTextEquals("最多附带 5 条记录")
        // 没勾上的不能再勾；已经勾上的还能取消
        compose.onNodeWithTag("attach-entry-4").assertIsNotEnabled().performClick()
        compose.onNodeWithTag("attach-entry-3").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf("entry 3"), got) }
    }

    @Test fun `the manifest lists entries and stats and says when empty`() {
        // 用跑测试的这一天：今天的统计在清单里也不写“今天”
        val realToday = LocalDate.now()
        var manifest by mutableStateOf(
            listOf(
                Attachment("entry", id = 1, title = "C语言笔记", chars = 3000, truncated = true, note = "已截断，共 4200 字"),
                Attachment("entry", id = 2, title = "C语言笔记", chars = 12, note = "已删除，未发送"),
                Attachment("dayStats", date = "2026-12-21"),
                Attachment("dayStats", date = realToday.toString()),
                Attachment("periodStats", from = "2026-12-14", to = "2026-12-20"),
            ),
        )
        val closed = ArrayList<Int>()
        compose.setContent {
            DailyProgressTheme { ManifestSheet(manifest, onDismiss = { closed += 1 }) }
        }
        compose.onNodeWithTag("sheet-manifest").assertTextEquals("附带清单")
        compose.onNodeWithTag("manifest-0").assert(hasAnyDescendant(hasText("记录 · C语言笔记")))
        compose.onNodeWithTag("manifest-0").assert(hasAnyDescendant(hasText("3000 字 · 已截断，共 4200 字")))
        compose.onNodeWithTag("manifest-1").assert(hasAnyDescendant(hasText("12 字 · 已删除，未发送")))
        // 清单里一天、一段都带上日期，不写“今天”
        compose.onNodeWithTag("manifest-2").assert(hasAnyDescendant(hasText("执行统计 · 12月21日")))
        compose.onNodeWithTag("manifest-3").assert(hasAnyDescendant(hasText("执行统计 · ${realToday.monthValue}月${realToday.dayOfMonth}日")))
        compose.onNodeWithTag("manifest-4").assert(hasAnyDescendant(hasText("执行统计 · 12月14日–12月20日")))
        compose.onNodeWithText("这次对话没有附带资料").assertDoesNotExist()
        closeSheet()
        compose.runOnIdle { assertEquals(listOf(1), closed) }
        // 一样都没有
        manifest = emptyList()
        compose.waitForIdle()
        compose.onNodeWithTag("manifest-empty").assertTextEquals("这次对话没有附带资料")
        compose.onNodeWithTag("manifest-0").assertDoesNotExist()
    }
}
