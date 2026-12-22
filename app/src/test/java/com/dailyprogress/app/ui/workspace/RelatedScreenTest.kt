package com.dailyprogress.app.ui.workspace

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.usecase.workspace.RelatedResult
import com.dailyprogress.app.domain.workspace.EntryHits
import com.dailyprogress.app.domain.workspace.RelatedEntry
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.Px
import com.dailyprogress.app.ui.midY
import com.dailyprogress.app.ui.px
import com.dailyprogress.app.ui.pxAt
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class RelatedScreenTest {
    @get:Rule val compose = createComposeRule()

    private fun entry(id: Long, title: String?, content: String = "正文") = WorkspaceEntry(id = id, title = title, content = content, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)
    private fun candidate(id: Long, title: String?, hits: EntryHits = EntryHits()) = RelatedEntry(entry(id, title), 5, hits)
    private fun state(
        candidates: List<RelatedEntry>, checked: Set<Long> = emptySet(), loading: Boolean = false,
        aiLoading: Boolean = false, aiKeywords: List<String> = emptyList(), aiFailed: Boolean = false,
        askConsent: Boolean = false, aiConfigured: Boolean = false,
    ) = RelatedUiState(
        result = RelatedResult(entry(1, "当前这条", "当前正文"), candidates), checked = checked, loading = loading,
        aiLoading = aiLoading, aiKeywords = aiKeywords, aiFailed = aiFailed, askConsent = askConsent, aiConfigured = aiConfigured,
    )

    private class Recorder {
        var back = 0
        var configureAi = 0
        var consent = 0
        var decline = 0
        val toggled = mutableListOf<Long>()
        val opened = mutableListOf<Long>()
        val discussTogether = mutableListOf<List<Long>>()
        fun actions() = RelatedActions(
            onBack = { back++ }, onToggle = { toggled += it }, onOpenEntry = { opened += it },
            onDiscussTogether = { discussTogether += it }, onConfigureAi = { configureAi++ },
            onConsent = { consent++ }, onDeclineConsent = { decline++ },
        )
    }

    private fun show(s: RelatedUiState, r: Recorder = Recorder(), fontScale: Float = 1f) {
        val density = compose.density.density
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = fontScale)) {
                DailyProgressTheme { RelatedContent(s, r.actions()) }
            }
        }
    }

    private val six = (2L..7L).map { candidate(it, "相关的记录 $it", EntryHits(tags = listOf("C语言"), terms = listOf("malloc"))) }
    private val full = six.take(4).map { it.entry.id }.toSet()

    /** 勾选框在能点的行里，要用未合并的树找 */
    private fun box(id: Long) = compose.onNodeWithTag("related-check-$id", useUnmergedTree = true)
    private fun title(id: Long) = compose.onNodeWithTag("related-title-$id", useUnmergedTree = true)

    @Test fun `candidates show their title and why they match`() {
        show(
            state(
                listOf(
                    candidate(8, "输入框的取舍", EntryHits(tags = listOf("Compose"), category = "技术", terms = listOf("malloc", "free"), keywords = listOf("泄漏"))),
                    candidate(3, "指针和链表", EntryHits(terms = listOf("链表"))),
                ),
            ),
        )
        compose.onNodeWithTag("page-related").assertExists()
        compose.onNodeWithText("找相关记录").assertIsDisplayed()
        compose.onNodeWithTag("related-candidate-8").assertIsDisplayed()
        compose.onNodeWithTag("related-candidate-3").assertIsDisplayed()
        compose.onNodeWithText("输入框的取舍").assertIsDisplayed()
        compose.onNodeWithText("指针和链表").assertIsDisplayed()
        compose.onNodeWithText("标签 · Compose").assertIsDisplayed()
        compose.onNodeWithText("分类 · 技术").assertIsDisplayed()
        compose.onNodeWithText("词 · malloc").assertIsDisplayed()
        compose.onNodeWithText("词 · free").assertIsDisplayed()
        compose.onNodeWithText("词 · 链表").assertIsDisplayed()
        compose.onNodeWithText("AI · 泄漏").assertIsDisplayed()
        compose.onNodeWithText("当前这条").assertDoesNotExist()       // 当前这条不在候选里
    }

    @Test fun `tapping a candidate opens it`() {
        val r = Recorder()
        show(state(six), r)
        title(5).performClick()
        compose.onNodeWithTag("related-candidate-7").performClick()
        assertEquals(listOf(5L, 7L), r.opened)
        assertTrue("点行不算勾选", r.toggled.isEmpty())
        compose.onNodeWithContentDescription("返回").performClick()
        assertEquals(1, r.back)
    }

    @Test fun `tapping the box ticks it without opening the entry`() {
        val r = Recorder()
        show(state(six), r)
        box(5).assertIsOff().assertIsEnabled().performClick()
        assertEquals(listOf(5L), r.toggled)
        assertTrue(r.opened.isEmpty())
        compose.onNodeWithText("找到 6 条相关记录 · 最多一起讨论 4 条").assertIsDisplayed()
    }

    @Test fun `a checked box is filled and an unchecked one is only outlined`() {
        show(state(six, checked = setOf(5L)))
        box(5).assertIsOn()
        // 勾上的：主色底（取离角一点的地方，避开中间的对勾）
        assertColour(LightColors.primary, compose.px(box(5), dx = -14.dp, dy = -14.dp), "勾上的勾选框的底")
        // 中间有一个白色的对勾：中心附近 16dp 见方里总有它的笔画
        val marks = (-8..8 step 2).flatMap { dx -> (-8..8 step 2).mapNotNull { dy -> compose.px(box(5), dx = dx.dp, dy = dy.dp).takeIf { Px.same(it, LightColors.onPrimary) } } }
        assertTrue("勾上的勾选框里要有对勾", marks.isNotEmpty())
        assertTrue("对勾只是一笔，不是一整块", marks.size < 81)
        // 没勾的：透明底、一圈细边
        val b = box(6).getBoundsInRoot()
        assertColour(LightAppColors.outlineSoft, compose.pxAt(b.left + 0.5.dp, b.midY), "没勾的勾选框的边")
        assertColour(LightAppColors.card, compose.px(box(6)), "没勾的勾选框的里面")
        box(6).assertIsOff().assertIsEnabled()
    }

    @Test fun `a full selection greys out the unchecked boxes`() {
        show(state(six, checked = full))
        for (id in full) box(id).assertIsOn().assertIsEnabled()
        for (id in listOf(6L, 7L)) {
            box(id).assertIsNotEnabled()
            // 置灰：整块（连边）四成不透明，边色往卡片的底色上靠
            val b = box(id).getBoundsInRoot()
            assertColour(lerp(LightAppColors.outlineSoft, LightAppColors.card, 0.6f), compose.pxAt(b.left + 0.5.dp, b.midY), "置灰的勾选框的边")
        }
        compose.onNodeWithText("找到 6 条相关记录 · 最多一起讨论 4 条").assertIsDisplayed()
    }

    @Test fun `a greyed out candidate can still be opened`() {
        val r = Recorder()
        show(state(six, checked = full), r)
        compose.onNodeWithTag("related-candidate-7").performClick()
        assertEquals(listOf(7L), r.opened)
        assertTrue(r.toggled.isEmpty())
    }

    @Test fun `the header counts the candidates`() {
        show(state(six.take(3)))
        compose.onNodeWithTag("related-header").assertIsDisplayed()
        compose.onNodeWithText("找到 3 条相关记录 · 最多一起讨论 4 条").assertIsDisplayed()
    }

    @Test fun `no candidates says so`() {
        show(state(emptyList()))
        compose.onNodeWithText("没有在本机找到相关的记录").assertIsDisplayed()
        compose.onNodeWithText("没有找到相关的记录").assertIsDisplayed()
        compose.onNodeWithText("最多一起讨论 4 条").assertDoesNotExist()
        compose.onNodeWithContentDescription("返回").assertIsDisplayed()
    }

    @Test fun `nothing is said while it is still looking`() {
        show(RelatedUiState(loading = true))
        compose.onNodeWithText("没有在本机找到相关的记录").assertDoesNotExist()
        compose.onNodeWithText("没有找到相关的记录").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w360dp-h891dp-xxhdpi")
    fun `with large text a long title stays on one line and the box stays whole`() {
        show(state(listOf(candidate(8, "一个很长很长很长很长很长很长的标题，放不下就省略"))), fontScale = 1.3f)
        assertEquals(1, textLayoutOf(title(8)).lineCount)
        assertTrue(textLayoutOf(title(8)).isLineEllipsized(0))
        val b = box(8).getBoundsInRoot()
        assertEquals(40.dp, b.right - b.left)
        assertEquals(40.dp, b.bottom - b.top)
    }

    @Test fun `candidates show ai keywords`() {
        show(state(listOf(candidate(8, "输入框的取舍", EntryHits(tags = listOf("Compose"), keywords = listOf("泄漏")))), aiKeywords = listOf("泄漏"), aiConfigured = true))
        compose.onNodeWithText("AI · 泄漏").assertIsDisplayed()
        compose.onNodeWithText("找到 1 条相关记录 · 用了 AI 提取的关键词 · 最多一起讨论 4 条").assertIsDisplayed()
    }

    @Test fun `the consent notice comes first`() {
        val r = Recorder()
        show(state(six, askConsent = true, aiConfigured = true), r)
        compose.onNodeWithText("会把这条记录的前 2000 字发给 AI 提取关键词，不会发送其他记录。").assertIsDisplayed()
        compose.onNodeWithTag("related-consent-cancel").performClick()
        compose.runOnIdle { assertEquals(1, r.decline) }
        assertEquals(0, r.consent)
        compose.onNodeWithTag("related-consent-continue").performClick()
        compose.runOnIdle { assertEquals(1, r.consent) }
    }

    @Test fun `discuss together needs one checked entry`() {
        val r = Recorder()
        show(state(six, aiConfigured = true), r)
        compose.onNodeWithTag("related-configure-ai").assertDoesNotExist()
        compose.onNodeWithTag("related-discuss").assertIsDisplayed().assertTextEquals("一起讨论").assertIsNotEnabled()
        compose.onNodeWithTag("related-discuss").performClick()
        assertEquals(emptyList<List<Long>>(), r.discussTogether)
        // 在候选下面
        val list = compose.onNodeWithTag("related-candidate-7").getBoundsInRoot().bottom
        assertTrue(list < compose.onNodeWithTag("related-discuss").getBoundsInRoot().top)
    }

    @Test fun `discuss together sends the checked entries in candidate order`() {
        val r = Recorder()
        show(state(six, checked = setOf(7L, 3L), aiConfigured = true), r)
        compose.onNodeWithTag("related-discuss").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf(listOf(3L, 7L)), r.discussTogether) }
    }

    @Test fun `without ai the bottom button configures`() {
        val r = Recorder()
        show(state(six), r)
        compose.onNodeWithTag("related-discuss").assertDoesNotExist()
        compose.onNodeWithTag("related-configure-ai").assertIsDisplayed().assertTextEquals("配置 AI").performClick()
        assertEquals(1, r.configureAi)
    }

    @Test fun `a failed extraction says so`() {
        show(state(six, aiFailed = true, aiConfigured = true))
        compose.onNodeWithTag("related-ai-note").assertIsDisplayed().assertTextEquals("AI 关键词没有提取出来")
        compose.onNodeWithTag("related-candidate-2").assertIsDisplayed()      // 本机的候选照旧
        compose.onNodeWithText("用了 AI 提取的关键词", substring = true).assertDoesNotExist()
    }

    @Test fun `an extraction in progress says so`() {
        show(state(six, aiLoading = true, aiConfigured = true))
        compose.onNodeWithTag("related-ai-note").assertIsDisplayed().assertTextEquals("正在用 AI 提取关键词…")
        compose.onNodeWithTag("related-ai-note").assertIsDisplayed()
    }
}
