package com.dailyprogress.app.ui.workspace

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.filter
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.usecase.workspace.ArtifactRow
import com.dailyprogress.app.domain.usecase.workspace.EntryRow
import com.dailyprogress.app.domain.workspace.EntryFilters
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.fitsOnOneLine
import com.dailyprogress.app.ui.px
import com.dailyprogress.app.ui.pxAt
import com.dailyprogress.app.ui.textColorOf
import com.dailyprogress.app.ui.textLayoutOf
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class WorkspaceScreenTest {
    @get:Rule val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 21)

    private fun row(id: Long, name: String, excerpt: String = "", category: String? = null, tags: List<String> = emptyList(), artifacts: Int = 0, created: String = "2026-12-20T08:00:00Z") = EntryRow(
        WorkspaceEntry(id = id, title = name, content = excerpt, category = category, tags = tags, createdAt = Instant.parse(created), updatedAt = Instant.parse(created)),
        name = name, excerpt = excerpt, artifactCount = artifacts,
    )

    private fun state(
        rows: List<EntryRow> = emptyList(), total: Int = rows.size, query: String = "", tab: WorkspaceTab = WorkspaceTab.ENTRIES,
        filters: EntryFilters = EntryFilters(), artifacts: List<ArtifactRow> = emptyList(), artifactTotal: Int = artifacts.size, type: ArtifactType? = null,
        categories: List<String> = emptyList(), tags: List<String> = emptyList(), filterOpen: Boolean = false,
    ) = WorkspaceUiState(
        tab = tab, query = query, filters = filters, rows = rows, total = total, today = today, loaded = true,
        artifacts = artifacts, artifactTotal = artifactTotal, type = type, categories = categories, tags = tags, filterOpen = filterOpen,
    )

    private fun artifact(id: Long, title: String, type: ArtifactType = ArtifactType.TECH_NOTE, sources: Int = 0, updated: String = "2026-12-20T08:00:00Z", created: String = updated) = ArtifactRow(
        Artifact(id = id, title = title, content = "", type = type, createdAt = Instant.parse(created), updatedAt = Instant.parse(updated)), sourceCount = sources,
    )

    private class Recorder {
        var query: String? = null
        val tabs = mutableListOf<WorkspaceTab>()
        var filterCount = 0
        var close = 0
        var filter: EntryFilters? = null
        val types = mutableListOf<ArtifactType?>()
        val openedArtifacts = mutableListOf<Long>()
        var clear = 0
        val opened = mutableListOf<Long>()
        var newEntry = 0
        var settings = 0
        /** 页面现在显示的状态。搜索框里打的字像真页面一样填回去，不然 String 传值的输入框会把内容同步回空 */
        var current by mutableStateOf(WorkspaceUiState())
        fun actions() = WorkspaceActions(
            onTabChange = { tabs += it },
            onQueryChange = { query = it; current = current.copy(query = it) },
            onOpenFilter = { filterCount++ },
            onFilterChange = { filter = it; current = current.copy(filters = it) },
            onTypeChange = { types += it },
            onOpenArtifact = { openedArtifacts += it },
            onCloseFilter = { close++ },
            onClearFilters = { clear++ },
            onOpenEntry = { opened += it },
            onNewEntry = { newEntry++ },
            onOpenSettings = { settings++ },
        )
    }

    private fun show(s: WorkspaceUiState = state(), r: Recorder = Recorder(), fontScale: Float = 1f) {
        r.current = s
        val density = compose.density.density
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = fontScale)) {
                DailyProgressTheme { WorkspaceContent(r.current, r.actions()) }
            }
        }
    }

    /** 行能点，里面的节点被合并进去了：要查它们得用未合并的树 */
    private fun u(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)
    private fun ut(text: String) = compose.onNodeWithText(text, useUnmergedTree = true)

    private val longName = "这是一个写得很长很长的记录标题，一行肯定放不下，两行也放不下"

    @Test fun `the page has its title, the gear, two tabs and the search box`() {
        show(state(rows = listOf(row(1, "一"))))
        compose.onNodeWithTag("page-workspace").assertExists()
        compose.onNodeWithText("工作区").assertIsDisplayed()
        compose.onNodeWithContentDescription("设置").assertIsDisplayed()
        compose.onNodeWithTag("workspace-tab-entries").assertIsSelected()
        compose.onNodeWithTag("workspace-tab-artifacts").assertIsNotSelected()
        compose.onNodeWithText("搜索标题、正文、标签、分类").assertIsDisplayed()
        compose.onNodeWithTag("workspace-search").assertIsDisplayed()
        compose.onNodeWithTag("workspace-filter").assertIsDisplayed()
        compose.onNodeWithTag("workspace-filter-on").assertDoesNotExist()
    }

    @Test fun `the search box, the tabs, the filter button, the gear and the record button call back`() {
        val r = Recorder()
        show(state(rows = listOf(row(1, "一"))), r)
        compose.onNodeWithTag("workspace-search").performTextInput("笔")
        compose.onNodeWithTag("workspace-search").assertTextEquals("笔")
        assertEquals("笔", r.query)
        compose.onNodeWithTag("workspace-tab-artifacts").performClick()
        compose.onNodeWithTag("workspace-tab-entries").performClick()
        assertEquals(listOf(WorkspaceTab.ARTIFACTS, WorkspaceTab.ENTRIES), r.tabs)
        compose.onNodeWithTag("workspace-filter").performClick()
        assertEquals(1, r.filterCount)
        compose.onNodeWithContentDescription("设置").performClick()
        assertEquals(1, r.settings)
        compose.onNodeWithTag("workspace-new").assertIsDisplayed().performClick()
        assertEquals(1, r.newEntry)
    }

    @Test fun `the record button is a green pill with a pencil`() {
        compose.setContent { DailyProgressTheme { WorkspaceContent(state(), WorkspaceActions()) } }
        val fab = compose.onNodeWithTag("workspace-new")
        // 分段控件上也有一份“记录”：要的是悬浮按钮里的那一个
        val label = compose.onAllNodesWithText("记录", useUnmergedTree = true).filter(hasAnyAncestor(hasTestTag("workspace-new"))).onFirst()
        label.assertIsDisplayed()
        assertColour(LightColors.primary, compose.px(fab, dy = 18.dp), "“记录”按钮")
        assertColour(LightColors.onPrimary, textColorOf(label), "“记录”按钮的字")
        val bounds = fab.getBoundsInRoot()
        assertEquals(56.dp, bounds.bottom - bounds.top)
    }

    @Test fun `a row shows the name, two lines of the body, the category, tags, date and artifact count`() {
        show(state(rows = listOf(
            row(7, "换回 String 版", "第一行\n\n第二行\n第三行", category = "技术", tags = listOf("Compose", "输入框"), artifacts = 2),
            row(8, "没有成果的", "正文", created = "2026-12-19T08:00:00Z"),
        )))
        compose.onNodeWithTag("entry-row-7").assertIsDisplayed()
        u("entry-name-7").assertTextEquals("换回 String 版")
        assertEquals(2, textLayoutOf(u("entry-excerpt-7")).lineCount)     // 空行折叠，只给两行
        ut("技术").assertIsDisplayed()
        ut("Compose").assertIsDisplayed()
        ut("输入框").assertIsDisplayed()
        ut("12月20日").assertIsDisplayed()
        ut("12月19日").assertIsDisplayed()
        u("entry-artifacts-7").assertTextEquals("成果 2")
        u("entry-artifacts-8").assertDoesNotExist()
        compose.onNodeWithText("成果 0").assertDoesNotExist()
    }

    @Test fun `a date from another year carries the year`() {
        show(state(rows = listOf(row(7, "去年记的", "正文", created = "2025-12-20T08:00:00Z"))))
        ut("2025年12月20日").assertIsDisplayed()
    }

    @Test fun `a row without a category or tags only shows the date underneath`() {
        show(state(rows = listOf(row(7, "只有正文", "正文"))))
        ut("12月20日").assertIsDisplayed()
    }

    @Test fun `the category and the artifact count are green, the tags are grey and the date is muted`() {
        show(state(rows = listOf(row(7, "标题", "正文", category = "技术", tags = listOf("Compose"), artifacts = 1))))
        assertColour(LightColors.primary, textColorOf(ut("技术")), "分类")
        assertColour(LightColors.primary, textColorOf(u("entry-artifacts-7")), "成果数")
        assertColour(LightColors.onSurfaceVariant, textColorOf(ut("12月20日")), "日期")
        assertColour(LightColors.onSurfaceVariant, textColorOf(u("entry-excerpt-7")), "摘要")
        assertColour(LightColors.onSurface, textColorOf(u("entry-name-7")), "名字")
        val tag = ut("Compose")
        val tagBounds = tag.getBoundsInRoot()
        val half = (tagBounds.right - tagBounds.left) / 2
        assertColour(LightAppColors.chip, compose.px(tag, dx = -(half - 3.dp)), "小标签的底")
        assertColour(LightColors.onSurface, textColorOf(tag), "小标签的字")
    }

    @Test fun `the date sits at the right edge of its row and nothing is drawn over it`() {
        show(state(rows = listOf(row(7, "标题", "正文", category = "技术", tags = listOf("a", "b", "c", "d", "e", "f", "g", "h")))))
        val date = ut("12月20日").getBoundsInRoot()
        val rowNode = compose.onNodeWithTag("entry-row-7").getBoundsInRoot()
        assertTrue("日期要靠右：$date / $rowNode", kotlin.math.abs((rowNode.right - date.right - 12.dp).value) < 1f)
    }

    @Test fun `a tag row that does not fit fades out at its right edge, one that fits has no fade`() {
        show(state(rows = listOf(
            row(7, "标题", "正文", category = "技术", tags = listOf("很长的小标签".repeat(8))),      // 一个比这一行还长的小标签
            row(8, "标题", "正文", tags = listOf("a")),
        )))
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("entry-tags-fade-7", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        // 淡出的是标签那一行最右边 20dp、整行那么高：列表的行高度没有上限，不能靠“占满高度”
        val strip = u("entry-tags-7").getBoundsInRoot()
        val fade = u("entry-tags-fade-7").getBoundsInRoot()
        assertEquals(strip.top, fade.top)
        assertEquals(strip.bottom, fade.bottom)
        assertEquals(20.dp, fade.right - fade.left)
        assertEquals(strip.right, fade.right)
        // 尽头几乎全是卡片底色：没有淡出的话这里最浅也只是小标签的灰底
        val end = compose.pxAt(fade.right - 0.5.dp, (fade.top + fade.bottom) / 2)
        assertTrue("淡出的尽头应该是卡片底色，实际是 $end", end.red >= 0.96f)
        u("entry-tags-fade-8").assertDoesNotExist()
    }

    @Test fun `rows are separated by a hairline inside one card`() {
        show(state(rows = listOf(row(7, "一", "正文"), row(8, "二", "正文"))))
        val first = compose.onNodeWithTag("entry-row-7").getBoundsInRoot()
        val second = compose.onNodeWithTag("entry-row-8").getBoundsInRoot()
        assertEquals(1.dp, second.top - first.bottom)
        val x = (first.left + first.right) / 2
        assertColour(LightAppColors.hairline, compose.pxAt(x, second.top - 0.5.dp), "行之间的线")
        assertColour(LightAppColors.card, compose.pxAt(x, second.top + 2.dp), "行的底色")
    }

    @Test fun `tapping a row opens the entry`() {
        val r = Recorder()
        show(state(rows = listOf(row(7, "一", "正文"))), r)
        compose.onNodeWithTag("entry-row-7").performClick()
        assertEquals(listOf(7L), r.opened)
    }

    @Test fun `an empty workspace invites a first entry`() {
        val r = Recorder()
        show(state(total = 0), r)
        compose.onNodeWithText("还没有记录。想到什么，随手记一条。").assertIsDisplayed()
        compose.onNodeWithText("记一条").assertIsDisplayed().performClick()
        assertEquals(1, r.newEntry)
    }

    @Test fun `nothing is shown before the data arrives`() {
        show(WorkspaceUiState())        // loaded = false
        compose.onNodeWithText("还没有记录。想到什么，随手记一条。").assertDoesNotExist()
        compose.onNodeWithText("没有找到匹配的记录").assertDoesNotExist()
        compose.onNodeWithTag("workspace-list").assertDoesNotExist()
        compose.onNodeWithTag("workspace-new").assertIsDisplayed()
    }

    @Test fun `no results offers to clear the filters`() {
        val r = Recorder()
        show(state(total = 2, query = "zz"), r)
        compose.onNodeWithText("没有找到匹配的记录").assertIsDisplayed()
        compose.onNodeWithText("记一条").assertDoesNotExist()
        compose.onNodeWithText("清除筛选").assertIsDisplayed().performClick()
        assertEquals(1, r.clear)
    }

    @Test fun `the filter button has no dot when there is only a search`() {
        show(state(rows = listOf(row(7, "一")), query = "一"))
        compose.onNodeWithTag("workspace-filter-on").assertDoesNotExist()
    }

    @Test fun `the filter button shows a dot while a filter is set`() {
        show(state(rows = listOf(row(7, "一")), filters = EntryFilters(category = "技术")))
        compose.onNodeWithTag("workspace-filter-on").assertIsDisplayed()
    }

    @Test fun `search hits are highlighted`() {
        show(state(query = "COMPOSE", rows = listOf(
            row(1, name = "Compose 笔记", excerpt = "讲了 compose 的用法\n第二行"),
            row(2, name = "另一篇 compose", excerpt = "内容里没有那个词"),
        )))
        val name = textLayoutOf(u("entry-name-1")).layoutInput.text.spanStyles.single()
        assertEquals(0..7, name.start..name.end)
        assertEquals(LightColors.primary, name.item.color)
        val excerpt = textLayoutOf(u("entry-excerpt-1")).layoutInput.text.spanStyles.single()
        assertEquals(3..10, excerpt.start..excerpt.end)
        assertEquals(LightColors.primary, excerpt.item.color)
        assertEquals(FontWeight.W700, excerpt.item.fontWeight)
        // 没有命中的地方是原来的样子
        assertColour(LightColors.onSurfaceVariant, textColorOf(u("entry-excerpt-2")), "没有命中的摘要")
    }

    @Test fun `on the artifacts tab the search box asks for artifacts and there is no filter button`() {
        show(state(tab = WorkspaceTab.ARTIFACTS))
        compose.onNodeWithText("搜索成果").assertIsDisplayed()
        compose.onNodeWithTag("workspace-filter").assertDoesNotExist()
        compose.onNodeWithTag("workspace-tab-artifacts").assertIsSelected()
        compose.onNodeWithTag("workspace-new").assertDoesNotExist()      // “记录”只在记录分页
    }

    @Test
    @Config(qualifiers = "w360dp-h891dp-xxhdpi")
    fun `with large text the name shrinks to an ellipsis and the date and count stay whole`() {
        val density = compose.density.density
        val s = state(rows = listOf(row(7, longName, "正文很长".repeat(30), category = "问题分析与解决方案", tags = (1..8).map { "标签$it" }, artifacts = 1)))
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1.3f)) { DailyProgressTheme { WorkspaceContent(s, WorkspaceActions()) } }
        }
        assertTrue(textLayoutOf(u("entry-name-7")).isLineEllipsized(0))
        assertEquals(1, textLayoutOf(u("entry-name-7")).lineCount)
        assertTrue(fitsOnOneLine(ut("12月20日")))
        assertTrue(fitsOnOneLine(u("entry-artifacts-7")))
        val date = ut("12月20日").getBoundsInRoot()
        // 标签多了会横向滑动：滑到日期底下也不能露出来
        assertColour(LightAppColors.card, compose.pxAt(date.left - 2.dp, (date.top + date.bottom) / 2), "日期左边的空")
    }

    // ---------- 成果分页 ----------

    @Test fun `the artifacts tab lists artifacts with type, date and source count`() {
        show(state(
            tab = WorkspaceTab.ARTIFACTS, artifactTotal = 3,
            artifacts = listOf(
                artifact(7, "Compose 输入框的取舍", sources = 2), artifact(8, "每日复盘", ArtifactType.DAILY_REVIEW),
                artifact(9, "去年的笔记", updated = "2025-12-20T08:00:00Z"), artifact(10, "后来改过的", updated = "2026-12-19T08:00:00Z", created = "2026-12-18T08:00:00Z"),
            ),
        ))
        compose.onNodeWithTag("artifact-row-7").assertIsDisplayed()
        ut("Compose 输入框的取舍").assertIsDisplayed()
        ut("技术笔记 · 12月20日").assertIsDisplayed()
        ut("来源 2 条记录").assertIsDisplayed()
        compose.onNodeWithText("来源 0 条记录", useUnmergedTree = true).assertDoesNotExist()
        ut("每日复盘 · 12月20日").assertIsDisplayed()
        ut("技术笔记 · 2025年12月20日").assertIsDisplayed()
        ut("技术笔记 · 12月19日").assertIsDisplayed()
        ut("技术笔记 · 12月18日").assertDoesNotExist()          // 写的是保存日期（最后一次改的时间），不是创建日期
    }

    @Test fun `the artifacts tab has an empty state without a button`() {
        show(state(tab = WorkspaceTab.ARTIFACTS, artifactTotal = 0))
        compose.onNodeWithText("还没有成果。和 AI 讨论或整理后的内容可以存成成果。").assertIsDisplayed()
        compose.onNodeWithText("记一条").assertDoesNotExist()
        compose.onNodeWithText("清除筛选").assertDoesNotExist()
    }

    @Test fun `no artifact left after filtering offers to clear the filters`() {
        val r = Recorder()
        show(state(tab = WorkspaceTab.ARTIFACTS, artifactTotal = 3, type = ArtifactType.DAILY_REVIEW), r)
        compose.onNodeWithText("没有找到匹配的记录").assertIsDisplayed()
        compose.onNodeWithText("清除筛选").assertIsDisplayed().performClick()
        assertEquals(1, r.clear)
    }

    @Test fun `type chips filter the artifact list`() {
        val r = Recorder()
        show(state(tab = WorkspaceTab.ARTIFACTS, artifacts = listOf(artifact(7, "甲")), artifactTotal = 3), r)
        compose.onNodeWithTag("artifact-type-ALL").assertIsSelected()
        compose.onNodeWithText("全部").assertIsDisplayed()
        compose.onNodeWithTag("artifact-type-DAILY_REVIEW").assertIsNotSelected()
        compose.onNodeWithTag("artifact-type-PROBLEM_ANALYSIS").performClick()
        assertEquals(listOf(ArtifactType.PROBLEM_ANALYSIS), r.types)
        // 这一行横着滑：最后一个在看不见的右边，滑过来才看得见
        compose.onNodeWithTag("artifact-type-WEEKLY_REVIEW").performScrollTo().assertIsDisplayed()
    }

    @Test fun `with a type chosen its chip is selected and tapping 全部 goes back to all`() {
        val r = Recorder()
        show(state(tab = WorkspaceTab.ARTIFACTS, artifactTotal = 3, type = ArtifactType.DAILY_REVIEW), r)
        compose.onNodeWithTag("artifact-type-DAILY_REVIEW").assertIsSelected()
        compose.onNodeWithTag("artifact-type-ALL").assertIsNotSelected().performClick()
        assertEquals(listOf(null), r.types)
    }

    @Test fun `tapping an artifact row opens the artifact`() {
        val r = Recorder()
        show(state(tab = WorkspaceTab.ARTIFACTS, artifacts = listOf(artifact(7, "甲", sources = 1)), artifactTotal = 1), r)
        compose.onNodeWithTag("artifact-row-7").performClick()
        assertEquals(listOf(7L), r.openedArtifacts)
    }

    @Test fun `the filter sheet says so when there are no tags yet`() {
        show(state(rows = listOf(row(7, "一")), filterOpen = true))
        compose.onNodeWithText("还没有标签。记一条的时候可以给它加标签。").assertIsDisplayed()
    }

    // ---------- 筛选弹层 ----------

    private val first = LocalDate.of(2026, 12, 1)

    @Test fun `the filter sheet shows the current filter and passes every change up`() {
        val r = Recorder()
        val chosen = EntryFilters(category = "技术", tags = setOf("a"), from = first)
        show(state(rows = listOf(row(7, "一")), categories = listOf("技术", "生活"), tags = listOf("a", "b"), filters = chosen, filterOpen = true), r)
        compose.onNodeWithTag("filter-title").assertIsDisplayed()
        compose.onNodeWithTag("filter-category-全部").assertIsNotSelected()
        compose.onNodeWithTag("filter-category-技术").assertIsSelected()
        compose.onNodeWithTag("filter-category-生活").assertIsNotSelected()
        compose.onNodeWithTag("filter-tag-a").assertIsSelected()
        compose.onNodeWithTag("filter-tag-b").assertIsNotSelected()
        compose.onNodeWithText("12月1日").assertIsDisplayed()
        compose.onNodeWithText("未设置").assertIsDisplayed()

        // 每一下都是在当时的条件上改：这里跟着记现在的条件
        var now = chosen
        compose.onNodeWithTag("filter-category-生活").performClick()
        now = now.copy(category = "生活")
        assertEquals(now, r.filter)
        compose.onNodeWithTag("filter-category-全部").performClick()
        now = now.copy(category = null)
        assertEquals(now, r.filter)
        compose.onNodeWithTag("filter-tag-b").performClick()
        now = now.copy(tags = setOf("a", "b"))
        assertEquals(now, r.filter)
        compose.onNodeWithTag("filter-tag-a").performClick()
        now = now.copy(tags = setOf("b"))
        assertEquals(now, r.filter)
        compose.onNodeWithTag("filter-from-clear").performClick()
        now = now.copy(from = null)
        assertEquals(now, r.filter)
        compose.onNodeWithTag("filter-clear").assertIsDisplayed().performClick()
        assertEquals(1, r.clear)
        compose.onNodeWithTag("filter-done").assertIsDisplayed().performClick()
        assertEquals(1, r.close)
    }

    @Test fun `the filter sheet only opens when asked`() {
        show(state(rows = listOf(row(7, "一"))))
        compose.onNodeWithTag("filter-title").assertDoesNotExist()
        compose.onNodeWithTag("filter-done").assertDoesNotExist()
    }
}
