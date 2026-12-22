package com.dailyprogress.app.ui.workspace

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.Conversation
import com.dailyprogress.app.domain.model.ConversationKind
import com.dailyprogress.app.domain.model.ConversationSummary
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.usecase.workspace.EntryDetailData
import com.dailyprogress.app.domain.workspace.EntryHits
import com.dailyprogress.app.domain.workspace.RelatedEntry
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.fitsOnOneLine
import com.dailyprogress.app.ui.midY
import com.dailyprogress.app.ui.px
import com.dailyprogress.app.ui.pxAt
import com.dailyprogress.app.ui.textColorOf
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import com.dailyprogress.app.ui.theme.LightAppColors
import com.dailyprogress.app.ui.theme.LightColors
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
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class EntryDetailScreenTest {
    @get:Rule val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 21)
    private fun at(day: String, hour: Int, minute: Int): Instant = LocalDate.parse(day).atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant()

    private fun entry(id: Long, title: String?, content: String, category: String? = null, tags: List<String> = emptyList(), created: Instant = at("2026-12-19", 21, 4), updated: Instant = created) = WorkspaceEntry(
        id = id, title = title, content = content, category = category, tags = tags, createdAt = created, updatedAt = updated,
    )

    private fun artifact(id: Long, title: String, type: ArtifactType = ArtifactType.TECH_NOTE, updated: Instant = at("2026-12-20", 9, 0)) = Artifact(
        id = id, title = title, content = "", type = type, createdAt = updated.minusSeconds(3600), updatedAt = updated,
    )

    private fun conversation(id: Long, title: String, messages: Int, created: Instant = at("2026-12-19", 22, 0)) = ConversationSummary(
        Conversation(id = id, kind = ConversationKind.ENTRY_DISCUSSION, title = title, entryId = 5, createdAt = created, updatedAt = created), messages,
    )

    private val body = "# 不是标题，就是正文\n\n这里有一段 **粗体** 和 `代码`，还有列表：\n- 一\n- 二\n"

    private fun loaded(
        e: WorkspaceEntry = entry(5, "C语言笔记", body, category = "技术", tags = listOf("C语言", "Linux"), updated = at("2026-12-19", 21, 30)),
        related: List<RelatedEntry> = emptyList(), artifacts: List<Artifact> = emptyList(), conversations: List<ConversationSummary> = emptyList(),
        aiConfigured: Boolean = false, organize: OrganizeState? = null,
    ) = EntryDetailUiState(data = EntryDetailData(e, related, artifacts, conversations), loading = false, today = today, aiConfigured = aiConfigured, organize = organize)

    private class Recorder {
        var back = 0
        var edit = 0
        var export = 0
        var delete = 0
        var cancelDelete = 0
        var findRelated = 0
        var discuss = 0
        var configureAi = 0
        var openOrganize = 0
        var startOrganize = 0
        var closeOrganize = 0
        val pickedTypes = mutableListOf<ArtifactType>()
        val toggledPicks = mutableListOf<Long>()
        val openedEntries = mutableListOf<Long>()
        val openedArtifacts = mutableListOf<Long>()
        val openedConversations = mutableListOf<Long>()
        fun actions() = EntryDetailActions(
            onBack = { back++ }, onEdit = { edit++ }, onExport = { export++ }, onDelete = { delete++ }, onConfirmDelete = { delete++ },
            onCancelDelete = { cancelDelete++ },
            onOpenEntry = { openedEntries += it }, onOpenArtifact = { openedArtifacts += it }, onOpenConversation = { openedConversations += it },
            onFindRelated = { findRelated++ },
            onDiscuss = { discuss++ }, onConfigureAi = { configureAi++ },
            onOpenOrganize = { openOrganize++ }, onPickType = { pickedTypes += it }, onTogglePick = { toggledPicks += it },
            onStartOrganize = { startOrganize++ }, onCloseOrganize = { closeOrganize++ },
        )
    }

    private fun show(s: EntryDetailUiState = loaded(), r: Recorder = Recorder(), fontScale: Float = 1f) {
        val density = compose.density.density
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = fontScale)) {
                DailyProgressTheme { EntryDetailContent(s, r.actions()) }
            }
        }
    }

    /** 卡片里的行能点，里面的节点被合并进去了：要查它们得用未合并的树 */
    private fun u(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)
    private fun ut(text: String) = compose.onNodeWithText(text, useUnmergedTree = true)

    @Test fun `the card shows the name, times, chips and the body as plain text`() {
        show()
        compose.onNodeWithTag("page-entry-detail").assertExists()
        compose.onNodeWithContentDescription("返回").assertIsDisplayed()
        compose.onNodeWithText("记录").assertIsDisplayed()
        u("detail-name").assertTextEquals("C语言笔记")
        u("detail-times").assertTextEquals("12月19日 21:04 创建 · 21:30 更新")
        compose.onNodeWithText("技术").assertIsDisplayed()
        compose.onNodeWithText("C语言").assertIsDisplayed()
        compose.onNodeWithText("Linux").assertIsDisplayed()
        // 正文按纯文本原样显示：井号、星号、反引号都还在，没有被当成 Markdown 画
        u("detail-body").assertTextEquals(body)
        // 分类是浅绿底的小标签，标签是灰底的小标签：取字左边的底色（小标签左右各留 7dp，节点的边界是字的边界）
        assertColour(LightAppColors.tint, underTag("技术"), "分类小标签的底")
        assertColour(LightAppColors.chip, underTag("C语言"), "标签小标签的底")
    }

    /** 这行字左边 3.5dp、同一高度的颜色：落在小标签的底色上（小标签左右各留 7dp，节点的边界是字的边界） */
    private fun underTag(text: String): Color {
        val b = compose.onNodeWithText(text).getBoundsInRoot()
        return compose.pxAt(b.left - 3.5.dp, b.midY)
    }

    @Test fun `a date from another year carries the year`() {
        show(loaded(e = entry(5, "标题", "正文", created = at("2025-12-19", 21, 4), updated = at("2025-12-19", 21, 30))))
        u("detail-times").assertTextEquals("2025年12月19日 21:04 创建 · 21:30 更新")
    }

    @Test fun `times on different days carry the date of the update`() {
        show(loaded(e = entry(5, "标题", "正文", updated = at("2026-12-21", 9, 10))))
        u("detail-times").assertTextEquals("12月19日 21:04 创建 · 12月21日 09:10 更新")
    }

    @Test fun `without a category or tags there are no chips`() {
        show(loaded(e = entry(5, "标题", "正文")))
        compose.onNodeWithText("技术").assertDoesNotExist()
        compose.onNodeWithTag("detail-chips").assertDoesNotExist()
    }

    @Test fun `possibly related entries show why they match and open on tap`() {
        val r = Recorder()
        val other = entry(8, "free 和 malloc", "正文", category = "技术", tags = listOf("C语言"))
        show(loaded(related = listOf(RelatedEntry(other, 7, EntryHits(tags = listOf("C语言"), category = "技术", terms = listOf("malloc", "free"), keywords = listOf("泄漏"))))), r)
        compose.onNodeWithText("可能相关").assertIsDisplayed()
        compose.onNodeWithText("本机匹配").assertIsDisplayed()
        compose.onNodeWithTag("related-8").assertIsDisplayed()
        compose.onNodeWithText("标签 · C语言").assertIsDisplayed()
        compose.onNodeWithText("分类 · 技术").assertIsDisplayed()
        compose.onNodeWithText("词 · malloc").assertIsDisplayed()
        compose.onNodeWithText("词 · free").assertIsDisplayed()
        compose.onNodeWithText("AI · 泄漏").assertIsDisplayed()              // AI 给的关键词（只有 AI 提取得出的）
        compose.onNodeWithTag("related-8").performClick()
        assertEquals(listOf(8L), r.openedEntries)
    }

    @Test fun `no strong match means no related section`() {
        show()
        compose.onNodeWithText("可能相关").assertDoesNotExist()
        compose.onNodeWithText("本机匹配").assertDoesNotExist()
    }

    @Test fun `artifacts and conversations are listed with counts in the section titles`() {
        val r = Recorder()
        show(
            loaded(
                artifacts = listOf(artifact(3, "输入框的取舍", ArtifactType.PROBLEM_ANALYSIS), artifact(2, "每周复盘", ArtifactType.WEEKLY_REVIEW, updated = at("2025-12-20", 9, 0))),
                conversations = listOf(conversation(11, "讨论一", 6), conversation(10, "整理", 2)),
            ),
            r,
        )
        compose.onNodeWithText("成果 2").assertIsDisplayed()
        compose.onNodeWithText("对话 2").assertIsDisplayed()
        compose.onNodeWithTag("detail-artifact-3").assertIsDisplayed()
        ut("输入框的取舍").assertIsDisplayed()
        ut("问题分析与解决方案 · 12月20日").assertIsDisplayed()
        ut("每周复盘 · 2025年12月20日").assertIsDisplayed()
        compose.onNodeWithTag("detail-artifact-3").performClick()
        assertEquals(listOf(3L), r.openedArtifacts)
        compose.onNodeWithTag("detail-conversation-11").assertIsDisplayed()
        ut("讨论一").assertIsDisplayed()
        ut("12月19日 · 6 条消息").assertIsDisplayed()
        compose.onNodeWithTag("detail-conversation-10").performClick()
        assertEquals(listOf(10L), r.openedConversations)
    }

    @Test fun `without artifacts or conversations those sections are not there`() {
        show()
        compose.onNodeWithText("成果 0").assertDoesNotExist()
        compose.onNodeWithText("对话 0").assertDoesNotExist()
    }

    @Test fun `the three actions call back`() {
        val r = Recorder()
        show(loaded(), r)
        compose.onNodeWithTag("detail-edit").assertIsDisplayed().performClick()
        compose.onNodeWithTag("detail-export").assertIsDisplayed().performClick()
        compose.onNodeWithTag("detail-delete").assertIsDisplayed().performClick()
        assertEquals(1, r.edit)
        assertEquals(1, r.export)
        assertEquals(1, r.delete)
        // 删除是红色的
        assertColour(LightColors.error, textColorOf(ut("删除")), "删除的字")
    }

    @Test fun `with ai the three actions sit in one row`() {
        val r = Recorder()
        show(loaded(aiConfigured = true, related = listOf(RelatedEntry(entry(8, "另一条", "正文"), 5, EntryHits(tags = listOf("C语言"))))), r)
        val discuss = compose.onNodeWithTag("detail-discuss").assertIsDisplayed().assertTextEquals("讨论")
        val related = compose.onNodeWithTag("detail-related").assertIsDisplayed().assertTextEquals("找相关记录")
        val organize = compose.onNodeWithTag("detail-organize").assertIsDisplayed().assertTextEquals("整理")
        compose.onNodeWithTag("detail-configure-ai").assertDoesNotExist()
        discuss.performClick()
        related.performClick()
        organize.performClick()
        assertEquals(1, r.discuss)
        assertEquals(1, r.findRelated)
        assertEquals(1, r.openOrganize)
        val card = u("detail-name").getBoundsInRoot().bottom
        val d = discuss.getBoundsInRoot()
        val rel = related.getBoundsInRoot()
        val org = organize.getBoundsInRoot()
        val list = compose.onNodeWithTag("related-8").getBoundsInRoot().top
        assertTrue("胶囊在记录卡片下面、可能相关上面", card < d.top && d.bottom < list)
        // 三个排在一行，中间各隔 8dp；“讨论”和“整理”一样宽，“找相关记录”字多、宽一些
        assertEquals(d.top.value, rel.top.value, 0.5f)
        assertEquals(d.top.value, org.top.value, 0.5f)
        assertEquals(d.right.value, rel.left.value - 8f, 0.5f)
        assertEquals(rel.right.value, org.left.value - 8f, 0.5f)
        assertEquals(d.right.value - d.left.value, org.right.value - org.left.value, 0.5f)
        assertTrue("找相关记录比另外两个宽", rel.right.value - rel.left.value > org.right.value - org.left.value + 20f)
        // “讨论”是浅绿底
        assertColour(LightAppColors.tint, compose.px(discuss, dx = -36.dp, dy = -8.dp), "讨论的底")
    }

    @Test fun `without ai find related and configure are shown`() {
        val r = Recorder()
        show(loaded(), r)
        val related = compose.onNodeWithTag("detail-related").assertIsDisplayed().assertTextEquals("找相关记录")
        val configure = compose.onNodeWithTag("detail-configure-ai").assertIsDisplayed().assertTextEquals("配置 AI")
        compose.onNodeWithTag("detail-discuss").assertDoesNotExist()
        compose.onNodeWithTag("detail-organize").assertDoesNotExist()
        related.performClick()
        configure.performClick()
        assertEquals(1, r.findRelated)
        assertEquals(1, r.configureAi)
        val rel = related.getBoundsInRoot()
        val cfg = configure.getBoundsInRoot()
        assertEquals(rel.top.value, cfg.top.value, 0.5f)
        assertEquals(rel.right.value, cfg.left.value - 8f, 0.5f)
        assertEquals(rel.right.value - rel.left.value, cfg.right.value - cfg.left.value, 0.5f)
        // 两个都是白底描边
        assertColour(LightAppColors.card, compose.px(configure, dx = -40.dp, dy = -8.dp), "配置 AI 的底")
    }

    @Test fun `the organize sheet picks a type and optional related entries`() {
        val r = Recorder()
        val other = entry(8, "free 和 malloc", "正文", category = "技术", tags = listOf("C语言"))
        val related = listOf(RelatedEntry(other, 7, EntryHits(tags = listOf("C语言"))))
        show(loaded(aiConfigured = true, related = related, organize = OrganizeState(related = related)), r)
        compose.onNodeWithText("整理成").assertIsDisplayed()
        // 六种类型一排小标签：一开始是技术笔记；复盘那两种不在这里选
        compose.onNodeWithTag("organize-type-TECH_NOTE").assertIsSelected()
        assertEquals(6, ArtifactType.organizeTypes.size)
        ArtifactType.organizeTypes.forEach { compose.onNodeWithTag("organize-type-${it.name}").assertIsDisplayed() }
        compose.onNodeWithTag("organize-type-DAILY_REVIEW").assertDoesNotExist()
        compose.onNodeWithTag("organize-type-WEEKLY_REVIEW").assertDoesNotExist()
        compose.onNodeWithTag("organize-type-LEARNING_SUMMARY").assertIsNotSelected().performClick()
        compose.runOnIdle { assertEquals(listOf(ArtifactType.LEARNING_SUMMARY), r.pickedTypes) }
        // 可能相关：一行一条，带勾选框；点行就是勾
        compose.onNodeWithTag("organize-pick-8").assertIsDisplayed().assertTextEquals("free 和 malloc").performClick()
        compose.runOnIdle { assertEquals(listOf(8L), r.toggledPicks) }
        compose.onNodeWithTag("organize-start").assertIsDisplayed().assertTextEquals("开始整理").performClick()
        compose.runOnIdle { assertEquals(1, r.startOrganize) }
        compose.onNodeWithContentDescription("Close sheet").performTouchInput { click(Offset(4f, 4f)) }
        compose.runOnIdle { assertEquals(1, r.closeOrganize) }
    }

    @Test fun `delete asks first and confirming calls back once`() {
        val r = Recorder()
        show(loaded().copy(confirmDelete = true), r)
        compose.onNodeWithText("删除这条记录？").assertIsDisplayed()
        compose.onNodeWithText("30 天内可以在回收站恢复。").assertIsDisplayed()
        compose.onNodeWithTag("confirm-cancel").performClick()
        assertEquals(1, r.cancelDelete)
        assertEquals(0, r.delete)
        compose.onNodeWithTag("confirm-ok").performClick()
        assertEquals(1, r.delete)
    }

    @Test fun `a missing entry says so and offers nothing but back`() {
        val r = Recorder()
        show(EntryDetailUiState(loading = false, today = today), r)
        compose.onNodeWithText("这条记录不在了").assertIsDisplayed()
        compose.onNodeWithTag("detail-edit").assertDoesNotExist()
        compose.onNodeWithTag("detail-delete").assertDoesNotExist()
        compose.onNodeWithContentDescription("返回").performClick()
        assertEquals(1, r.back)
    }

    @Test fun `nothing is said while the entry is still loading`() {
        show(EntryDetailUiState(today = today))
        compose.onNodeWithText("这条记录不在了").assertDoesNotExist()
        compose.onNodeWithTag("detail-edit").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w360dp-h891dp-xxhdpi")
    fun `with large text the three actions stay whole`() {
        show(loaded(aiConfigured = true), fontScale = 1.3f)
        for (label in listOf("讨论", "找相关记录", "整理", "编辑", "导出", "删除")) {
            assertTrue(label, fitsOnOneLine(ut(label)))
        }
    }
}
