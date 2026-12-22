package com.dailyprogress.app.ui

import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performClick
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.dailyprogress.app.DailyProgressApp
import com.dailyprogress.app.domain.model.PlanInput
import com.dailyprogress.app.domain.model.ScheduleType
import com.dailyprogress.app.domain.model.ValueType
import kotlinx.coroutines.runBlocking
import com.dailyprogress.app.MainActivity
import com.dailyprogress.app.ui.theme.LightAppColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class AppShellTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun `the four tabs switch pages`() {
        compose.onNodeWithTag("page-today").assertIsDisplayed()
        compose.onNodeWithTag("tab-plans").performClick()
        compose.onNodeWithTag("page-plans").assertIsDisplayed()
        compose.onNodeWithTag("tab-workspace").performClick()
        compose.onNodeWithTag("page-workspace").assertIsDisplayed()
        compose.onNodeWithTag("tab-stats").performClick()
        compose.onNodeWithTag("page-stats").assertIsDisplayed()
        compose.onNodeWithTag("tab-today").performClick()
        compose.onNodeWithTag("page-today").assertIsDisplayed()
    }

    @Test fun `an artifact row opens the artifact`() {
        val container = (compose.activity.application as DailyProgressApp).container
        val now = Instant.now()
        val entryId = runBlocking {
            val id = container.workspaceRepository.save(com.dailyprogress.app.domain.model.WorkspaceEntry(title = "C语言笔记", content = "malloc", createdAt = now, updatedAt = now))
            container.artifactRepository.save(
                com.dailyprogress.app.domain.model.Artifact(title = "输入框的取舍", content = "# 正文", type = com.dailyprogress.app.domain.model.ArtifactType.TECH_NOTE, sourceEntryIds = listOf(id), createdAt = now, updatedAt = now),
            )
            id
        }
        compose.onNodeWithTag("tab-workspace").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("entry-row-$entryId").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("workspace-tab-artifacts").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("artifact-row-1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("artifact-row-1").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("artifact-source-$entryId").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("page-artifact").assertIsDisplayed()
        compose.onNodeWithText("输入框的取舍").assertIsDisplayed()
        compose.onNodeWithText("来源：1 条记录").assertIsDisplayed()
        compose.onNodeWithTag("artifact-source-$entryId").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("detail-name").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("C语言笔记").assertIsDisplayed()
    }

    @Test fun `settings leads to data and about and back`() {
        compose.onNodeWithContentDescription("设置").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("settings-data").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("还没有配置").assertIsDisplayed()
        compose.onNodeWithTag("settings-data").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("data-trash").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("page-data").assertIsDisplayed()
        compose.onNodeWithTag("data-trash").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("回收站是空的").fetchSemanticsNodes().isNotEmpty() }   // 回收站读完才说话
        compose.onNodeWithTag("page-trash").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithTag("page-data").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithTag("settings-about").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("page-about").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("日拱一卒").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithTag("page-settings").assertIsDisplayed()
        compose.onNodeWithTag("tab-today").assertDoesNotExist()
    }

    @Test fun `settings leads to ai services and back`() {
        compose.onNodeWithContentDescription("设置").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("settings-ai").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("settings-ai").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("page-ai-settings").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("AI 服务").assertIsDisplayed()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("还没有配置 AI 服务").fetchSemanticsNodes().isNotEmpty() }   // 读完才说话
        compose.onNodeWithTag("ai-keyword-toggle").assertIsOn()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithTag("page-settings").assertIsDisplayed()
    }

    @Test fun `the ai services page leads to a new provider form and back`() {
        compose.onNodeWithContentDescription("设置").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("settings-ai").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("settings-ai").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("ai-add-provider").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("ai-add-provider").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("page-provider-editor").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("编辑服务商").assertIsDisplayed()
        compose.onNodeWithTag("provider-save").assertIsNotEnabled()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithTag("page-ai-settings").assertIsDisplayed()
    }

    @Test fun `the settings icon opens the settings page without the tabs`() {
        compose.onNodeWithContentDescription("设置").performClick()
        compose.onNodeWithTag("page-settings").assertIsDisplayed()
        compose.onNodeWithTag("tab-today").assertDoesNotExist()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithTag("page-today").assertIsDisplayed()
    }

    @Test fun `the app draws its own background behind the system bars`() {
        // 不再是框架主题的灰条：页面内容画到状态栏和导航栏后面，由各页面的顶栏和底部标签栏自己留出位置。
        // Robolectric 的窗口里栏位颜色一开始就是透明的，能盯住的是系统不再自作主张往状态栏后面垫遮罩。
        // 真机上的样子另外用截图核对过。导航栏的对比度保护保留：三键导航时系统要保证按键看得清。
        val window = compose.activity.window
        @Suppress("DEPRECATION")
        assertEquals(Color.TRANSPARENT, window.statusBarColor)
        @Suppress("DEPRECATION")
        assertEquals(Color.TRANSPARENT, window.navigationBarColor)
        assertFalse(window.isStatusBarContrastEnforced)
    }

    @Test fun `a page is not padded twice above the tabs when the system bars are drawn behind the app`() {
        val decor = compose.activity.window.decorView
        val top = with(compose.density) { 24.dp.roundToPx() }
        val bottom = with(compose.density) { 48.dp.roundToPx() }
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, top, 0, 0))
            .setVisible(WindowInsetsCompat.Type.statusBars(), true)
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, bottom))
            .setVisible(WindowInsetsCompat.Type.navigationBars(), true)
            .build()
        compose.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(decor, insets) }
        compose.waitForIdle()

        val page = compose.onNodeWithTag("page-today").getBoundsInRoot()
        val tabs = compose.onNodeWithTag("tab-today").getBoundsInRoot()
        assertEquals("页面贴着底部标签栏", tabs.top, page.bottom)
        assertEquals("页面内部不再多留一条导航栏的高度", page.bottom, compose.onNodeWithTag("today-body").getBoundsInRoot().bottom)
    }
    @Test fun `a goal card opens the stage goal page, from the today page and from the plan detail`() {
        val container = (compose.activity.application as DailyProgressApp).container
        val today = LocalDate.now()
        val id = runBlocking {
            container.planRepository.create(
                PlanInput("Pushup", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "pcs", targetValue = 30.0, endDate = today.plusYears(1), totalTarget = 10000.0), today,
            )
        }
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("stage-card").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("stage-card").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("goal-grid").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("page-stage-goal").assertIsDisplayed()
        compose.onNodeWithTag("tab-plans").assertDoesNotExist()              // 这一页没有底部标签栏，和计划详情页一样
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithTag("page-today").assertIsDisplayed()

        compose.onNodeWithTag("tab-plans").performClick()
        // 列表和详情都是从数据库流出来的：切过去以后先等这一行、这张卡片出现再点（整套测试一起跑时曾偶发找不到行）
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("plan-row-$id").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("plan-row-$id").performClick()
        compose.onNodeWithTag("page-plan-detail").assertIsDisplayed()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("stage-card").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("stage-card").performClick()
        compose.onNodeWithTag("page-stage-goal").assertIsDisplayed()
    }

    @Test fun `the workspace tab opens the new entry page and back returns to the workspace`() {
        compose.onNodeWithTag("tab-workspace").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("workspace-new").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("workspace-new").performClick()
        compose.onNodeWithTag("page-entry-editor").assertIsDisplayed()
        compose.onNodeWithTag("tab-workspace").assertDoesNotExist()
        compose.onNodeWithContentDescription("返回").performClick()
        // 离开新建页前会把草稿写进设置文件：那是真正的磁盘读写，要等一下
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("page-workspace").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("page-workspace").assertIsDisplayed()
    }

    @Test fun `a workspace row opens its entry`() {
        val container = (compose.activity.application as DailyProgressApp).container
        val id = runBlocking {
            container.workspaceRepository.save(com.dailyprogress.app.domain.model.WorkspaceEntry(title = "一条记录", content = "正文", createdAt = Instant.now(), updatedAt = Instant.now()))
        }
        compose.onNodeWithTag("tab-workspace").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("entry-row-$id").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("entry-row-$id").performClick()
        compose.onNodeWithTag("page-entry-detail").assertIsDisplayed()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("detail-edit").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("tab-workspace").assertDoesNotExist()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithTag("page-workspace").assertIsDisplayed()
    }

    @Test fun `the detail page leads to find related and on to another entry`() {
        val container = (compose.activity.application as DailyProgressApp).container
        val repo = container.workspaceRepository
        val (first, second, other) = runBlocking {
            Triple(
                repo.save(com.dailyprogress.app.domain.model.WorkspaceEntry(title = "C语言笔记", content = "malloc 和 free", tags = listOf("C语言"), createdAt = Instant.now(), updatedAt = Instant.now())),
                repo.save(com.dailyprogress.app.domain.model.WorkspaceEntry(title = "内存泄漏", content = "free 之后别再用", tags = listOf("C语言"), createdAt = Instant.now(), updatedAt = Instant.now())),
                repo.save(com.dailyprogress.app.domain.model.WorkspaceEntry(title = "周末爬山", content = "天气很好", createdAt = Instant.now(), updatedAt = Instant.now())),
            )
        }
        compose.onNodeWithTag("tab-workspace").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("entry-row-$first").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("entry-row-$first").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("detail-related").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("detail-related").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("related-candidate-$second").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("找到 1 条相关记录 · 最多一起讨论 4 条").assertIsDisplayed()
        compose.onNodeWithTag("related-candidate-$other").assertDoesNotExist()
        compose.onNodeWithTag("related-candidate-$second").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("detail-name").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("内存泄漏").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithTag("page-related").assertIsDisplayed()
    }

    @Test fun `a conversation of an entry opens the chat page`() {
        val container = (compose.activity.application as DailyProgressApp).container
        val now = Instant.now()
        val entryId = runBlocking {
            val id = container.workspaceRepository.save(com.dailyprogress.app.domain.model.WorkspaceEntry(title = "C语言笔记", content = "malloc", createdAt = now, updatedAt = now))
            val talk = container.conversationRepository.create(
                com.dailyprogress.app.domain.model.Conversation(kind = com.dailyprogress.app.domain.model.ConversationKind.ENTRY_DISCUSSION, title = "C语言笔记", entryId = id, createdAt = now, updatedAt = now),
            )
            container.conversationRepository.append(
                com.dailyprogress.app.domain.model.ChatMessage(conversationId = talk, role = com.dailyprogress.app.domain.model.MessageRole.USER, content = "请和我讨论这条记录。", createdAt = now),
            )
            id
        }
        compose.onNodeWithTag("tab-workspace").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("entry-row-$entryId").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("entry-row-$entryId").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("detail-conversation-1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("detail-conversation-1").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("请和我讨论这条记录。").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("page-chat").assertIsDisplayed()
        compose.onNodeWithText("讨论：C语言笔记").assertIsDisplayed()
        compose.onNodeWithTag("tab-today").assertDoesNotExist()
        // 没有配置 AI：页面说一声，能去设置
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("chat-settings").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithTag("page-entry-detail").assertIsDisplayed()
    }

    @Test fun `the selected tab has a tinted pill behind its icon and the others do not`() {
        compose.onNodeWithTag("page-today").assertIsDisplayed()
        compose.onNodeWithTag("tab-today").assertIsSelected()
        compose.onNodeWithTag("tab-plans").assertIsNotSelected()
        // 标签高 64dp，胶囊贴着上面：胶囊中心离标签中心向上 9dp；向右 22dp 出了图标、还在胶囊里
        assertColour(LightAppColors.tint, compose.px(compose.onNodeWithTag("tab-today"), dx = 22.dp, dy = -9.dp), "选中的标签")
        assertColour(LightAppColors.card, compose.px(compose.onNodeWithTag("tab-plans"), dx = 22.dp, dy = -9.dp), "没选中的标签")
        assertColour(LightAppColors.onTint, textColorOf(compose.onNodeWithText("今日", useUnmergedTree = true)), "选中的标签的字")
    }

    @Test fun `the tab bar is white, has rounded top corners, and leaves room for the system navigation bar`() {
        val tab = compose.onNodeWithTag("tab-today")
        val b = tab.getBoundsInRoot()
        assertColour(LightAppColors.card, compose.px(tab, dx = 2.dp, dy = 30.dp), "标签栏")
        assertFalse("左上角还是方的", Px.same(LightAppColors.card, compose.px(tab, dx = -((b.right - b.left) / 2 - 0.5.dp), dy = -((b.bottom - b.top) / 2 - 0.5.dp))))
        val decor = compose.activity.window.decorView
        val bottom = with(compose.density) { 48.dp.roundToPx() }
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, bottom))
            .setVisible(WindowInsetsCompat.Type.navigationBars(), true)
            .build()
        compose.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(decor, insets) }
        compose.waitForIdle()
        val rootHeight = with(compose.density) { compose.onRoot().fetchSemanticsNode().size.height.toDp() }
        assertEquals((rootHeight - 48.dp).value, compose.onNodeWithTag("tab-today").getBoundsInRoot().bottom.value, 0.01f)
    }

    @Test fun `the chat page leads to its history and back`() {
        val container = (compose.activity.application as DailyProgressApp).container
        val now = Instant.now()
        val entryId = runBlocking {
            val id = container.workspaceRepository.save(com.dailyprogress.app.domain.model.WorkspaceEntry(title = "C语言笔记", content = "malloc", createdAt = now, updatedAt = now))
            val talk = container.conversationRepository.create(
                com.dailyprogress.app.domain.model.Conversation(kind = com.dailyprogress.app.domain.model.ConversationKind.ENTRY_DISCUSSION, title = "C语言笔记", entryId = id, createdAt = now, updatedAt = now),
            )
            container.conversationRepository.append(
                com.dailyprogress.app.domain.model.ChatMessage(conversationId = talk, role = com.dailyprogress.app.domain.model.MessageRole.USER, content = "请和我讨论这条记录。", createdAt = now),
            )
            id
        }
        compose.onNodeWithTag("tab-workspace").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("entry-row-$entryId").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("entry-row-$entryId").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("detail-conversation-1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("detail-conversation-1").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("page-chat").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("chat-history").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("conversation-1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("page-conversations").assertIsDisplayed()
        compose.onNodeWithText("讨论：C语言笔记").assertIsDisplayed()
        // 从历史点进对话：回到对话页；再返回又回到历史
        compose.onNodeWithTag("conversation-1").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("page-chat").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("请和我讨论这条记录。").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("page-conversations").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("page-chat").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("讨论：C语言笔记").assertIsDisplayed()
    }

    @Test fun `an artifact can be edited and shows the new text`() {
        val container = (compose.activity.application as DailyProgressApp).container
        val now = Instant.now()
        runBlocking {
            val id = container.workspaceRepository.save(com.dailyprogress.app.domain.model.WorkspaceEntry(title = "C语言笔记", content = "malloc", createdAt = now, updatedAt = now))
            container.artifactRepository.save(
                com.dailyprogress.app.domain.model.Artifact(title = "输入框的取舍", content = "# 旧正文", type = com.dailyprogress.app.domain.model.ArtifactType.TECH_NOTE, sourceEntryIds = listOf(id), createdAt = now, updatedAt = now),
            )
        }
        compose.onNodeWithTag("tab-workspace").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("workspace-tab-artifacts").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("workspace-tab-artifacts").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("artifact-row-1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("artifact-row-1").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("artifact-edit").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("artifact-edit").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("artifact-editor-content").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("page-artifact-editor").assertIsDisplayed()
        compose.onNodeWithTag("artifact-editor-title").assertTextEquals("输入框的取舍")
        compose.onNodeWithTag("artifact-editor-content").assertTextEquals("# 旧正文")
        compose.onNodeWithTag("artifact-editor-title").performTextReplacement("输入框的取舍（改）")
        compose.onNodeWithTag("artifact-editor-content").performTextReplacement("# 新正文\n\n**加粗**的结论")
        compose.onNodeWithTag("artifact-editor-save").performClick()
        // 存好了回到成果页：新的标题和按 Markdown 排版的正文
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("page-artifact").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("输入框的取舍（改）").assertIsDisplayed()
        compose.onNodeWithTag("markdown-0").assertTextEquals("新正文")
        compose.onNodeWithTag("markdown-1").assertTextEquals("加粗的结论")
        compose.onNodeWithText("# 旧正文").assertDoesNotExist()
    }
}
