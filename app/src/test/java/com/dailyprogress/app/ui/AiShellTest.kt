package com.dailyprogress.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.dailyprogress.app.domain.model.PlanInput
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import java.time.LocalDate
import androidx.compose.ui.test.performClick
import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.testutil.FakeAiService
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createAiContainer
import com.dailyprogress.app.ui.navigation.AppShell
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

/** 配好了 AI 的整套应用（服务商是假的）：从各入口点进去，页面接得上 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class AiShellTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val clock = MutableClock(Instant.parse("2026-12-22T08:00:00Z"))
    private val ai = FakeAiService()
    private lateinit var container: AppContainer

    @After fun tearDown() { if (::container.isInitialized) container.close() }

    private suspend fun start(withProvider: Boolean = true): AppContainer {
        container = createAiContainer(clock, ai, withProvider)
        return container
    }

    private suspend fun entry(title: String, content: String = "正文", category: String? = null, tags: List<String> = emptyList()): Long {
        val now = clock.instant()
        return container.workspaceRepository.save(WorkspaceEntry(title = title, content = content, category = category, tags = tags, createdAt = now, updatedAt = now))
    }

    private fun show() {
        compose.setContent { DailyProgressTheme { AppShell(container) } }
    }

    private fun waitTag(tag: String) = compose.waitUntil(5_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    private fun waitText(text: String) = compose.waitUntil(5_000) { compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }

    @Test fun `discussing an entry opens the chat and starts it`() {
        runBlocking { start(); entry("C语言笔记", "malloc 和 free 的用法", tags = listOf("C语言")) }
        ai.text("好的，我们聊聊。")
        show()
        compose.onNodeWithTag("tab-workspace").performClick()
        waitTag("entry-row-1")
        compose.onNodeWithTag("entry-row-1").performClick()
        waitTag("detail-discuss")
        compose.onNodeWithTag("detail-discuss").performClick()
        waitTag("page-chat")
        compose.onNodeWithTag("chat-title").assertTextEquals("讨论：C语言笔记")
        waitText("请和我讨论这条记录。")
        waitText("好的，我们聊聊。")
        waitText("附带 1 条记录")
    }

    @Test fun `organizing an entry opens the chat with the picked type`() {
        runBlocking { start(); entry("C语言笔记", "malloc 和 free 的用法", tags = listOf("C语言")) }
        ai.text("整理好了。")
        show()
        compose.onNodeWithTag("tab-workspace").performClick()
        waitTag("entry-row-1")
        compose.onNodeWithTag("entry-row-1").performClick()
        waitTag("detail-organize")
        compose.onNodeWithTag("detail-organize").performClick()
        waitTag("organize-type-LEARNING_SUMMARY")
        compose.onNodeWithTag("organize-type-LEARNING_SUMMARY").performClick()
        compose.onNodeWithTag("organize-start").performClick()
        waitTag("page-chat")
        compose.onNodeWithTag("chat-title").assertTextEquals("整理：C语言笔记")
        waitText("请把这条记录整理成“学习总结”。")
        waitText("附带 1 条记录")
    }

    @Test fun `finding related records can lead to a discussion of several entries`() {
        runBlocking {
            start()
            container.aiConfigRepository.agreeKeywordExtraction()
            entry("C语言笔记", "malloc 和 free 的用法", category = "技术", tags = listOf("C语言"))
            entry("内存泄漏", "free 之后别再用", category = "技术", tags = listOf("C语言"))
        }
        // 假服务商的剧本按顺序来：先进找相关记录时提取关键词，再是对话里的回复
        ai.text("""{"keywords": ["内存"]}""")
        ai.text("好的。")
        show()
        compose.onNodeWithTag("tab-workspace").performClick()
        waitTag("entry-row-1")
        compose.onNodeWithTag("entry-row-1").performClick()
        waitTag("detail-related")
        compose.onNodeWithTag("detail-related").performClick()
        waitTag("related-check-2")
        compose.onNodeWithTag("related-check-2", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("related-discuss").performClick()
        waitTag("page-chat")
        compose.onNodeWithTag("chat-title").assertIsDisplayed()
        waitText("请分析这几条记录之间的联系。")
        waitText("好的。")
        waitText("附带 2 条记录")
    }

    @Test fun `without ai the detail and related pages offer to configure it`() {
        runBlocking { start(withProvider = false); entry("C语言笔记", "malloc 和 free 的用法", tags = listOf("C语言")) }
        show()
        compose.onNodeWithTag("tab-workspace").performClick()
        waitTag("entry-row-1")
        compose.onNodeWithTag("entry-row-1").performClick()
        waitTag("detail-configure-ai")
        compose.onNodeWithTag("detail-discuss").assertDoesNotExist()
        compose.onNodeWithTag("detail-configure-ai").performClick()
        waitTag("page-ai-settings")
        compose.onNodeWithContentDescription("返回").performClick()
        waitTag("detail-related")
        compose.onNodeWithTag("detail-related").performClick()
        waitTag("related-configure-ai")
        compose.onNodeWithTag("related-configure-ai").performClick()
        waitTag("page-ai-settings")
    }

    @Test fun `today leads to the coach`() {
        runBlocking { start() }
        show()
        waitTag("today-coach")
        compose.onNodeWithTag("today-coach").performScrollTo().performClick()
        waitTag("page-chat")
        compose.onNodeWithTag("chat-title").assertTextEquals("教练")
    }

    @Test fun `a daily review starts by itself`() {
        runBlocking {
            start()
            container.planRepository.create(
                PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0),
                LocalDate.now(clock),
            )
        }
        ai.text("今天做得不错。")
        show()
        waitTag("today-review")
        compose.onNodeWithTag("today-review").performScrollTo().performClick()
        waitTag("page-chat")
        compose.onNodeWithTag("chat-title").assertTextEquals("12月22日 复盘")
        waitText("请根据今天的执行情况生成每日复盘。")
        waitText("今天做得不错。")
    }

    @Test fun `the plan editor leads to the assistant and back with the plan filled`() {
        runBlocking { start() }
        ai.text("""{"title":"背单词","scheduleType":"DAILY","valueType":"COUNT","unit":"个","targetValue":20,"rationale":"从小处开始"}""")
        show()
        compose.onNodeWithTag("tab-plans").performClick()
        waitTag("plan-new")
        compose.onNodeWithTag("plan-new").performClick()
        waitTag("plan-editor-assist")
        compose.onNodeWithTag("plan-editor-assist").performScrollTo().performClick()
        waitTag("assist-input")
        compose.onNodeWithTag("assist-input").performTextInput("想养成背单词的习惯")
        compose.onNodeWithTag("assist-send").performClick()
        waitTag("assist-use")
        compose.onNodeWithTag("assist-rationale").assertTextEquals("理由：从小处开始")
        compose.onNodeWithTag("assist-use").performScrollTo().performClick()
        waitTag("page-plan-editor")
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("editor-title").fetchSemanticsNodes().isNotEmpty() &&
                runCatching { compose.onNodeWithTag("editor-title").assertTextEquals("背单词") }.isSuccess
        }
        compose.onNodeWithTag("editor-target").performScrollTo().assertTextContains("20")
        compose.onNodeWithTag("assist-advice").assertDoesNotExist()
    }
}
