package com.dailyprogress.app.ui.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.usecase.workspace.TrashState
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.fitsOnOneLine
import com.dailyprogress.app.ui.textColorOf
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import com.dailyprogress.app.ui.theme.LightColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class TrashScreenTest {
    @get:Rule val compose = createComposeRule()

    private val now = Instant.parse("2026-12-21T08:00:00Z")
    private fun entry(id: Long, title: String?, deletedDaysAgo: Long) = WorkspaceEntry(
        id = id, title = title, content = "正文", createdAt = now.minus(Duration.ofDays(40)), updatedAt = now.minus(Duration.ofDays(40)), deletedAt = now.minus(Duration.ofDays(deletedDaysAgo)),
    )
    private fun artifact(id: Long, title: String, deletedDaysAgo: Long) = Artifact(
        id = id, title = title, content = "正文", type = ArtifactType.TECH_NOTE, createdAt = now.minus(Duration.ofDays(40)), updatedAt = now.minus(Duration.ofDays(40)), deletedAt = now.minus(Duration.ofDays(deletedDaysAgo)),
    )

    private fun state(entries: List<WorkspaceEntry> = emptyList(), artifacts: List<Artifact> = emptyList(), confirm: TrashTarget? = null, loaded: Boolean = true) =
        TrashUiState(state = TrashState(entries, artifacts, now), loaded = loaded, confirm = confirm)

    private class Recorder {
        var back = 0
        val restoredEntries = mutableListOf<Long>()
        val restoredArtifacts = mutableListOf<Long>()
        val asked = mutableListOf<TrashTarget>()
        var confirmed = 0
        var cancelled = 0
        fun actions() = TrashActions(
            onBack = { back++ },
            onRestoreEntry = { restoredEntries += it }, onRestoreArtifact = { restoredArtifacts += it },
            onDestroyEntry = { asked += TrashTarget.Entry(it) }, onDestroyArtifact = { asked += TrashTarget.Artifact(it) },
            onClear = { asked += TrashTarget.Clear },
            onConfirm = { confirmed++ }, onCancel = { cancelled++ },
        )
    }

    private fun show(s: TrashUiState, r: Recorder = Recorder(), fontScale: Float = 1f) {
        val density = compose.density.density
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = fontScale)) {
                DailyProgressTheme { TrashContent(s, r.actions()) }
            }
        }
    }

    /** 行里的按钮在能点的行里，要用未合并的树找 */
    private fun u(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)
    private fun ut(text: String) = compose.onNodeWithText(text, useUnmergedTree = true)

    @Test fun `entries and artifacts are grouped with days left`() {
        show(state(entries = listOf(entry(4, "换回 String 版的输入框", 18), entry(2, null, 29)), artifacts = listOf(artifact(4, "每周复盘", 0))))
        compose.onNodeWithTag("page-trash").assertExists()
        compose.onNodeWithText("回收站").assertIsDisplayed()
        compose.onNodeWithText("记录 2").assertIsDisplayed()
        compose.onNodeWithText("成果 1").assertIsDisplayed()
        compose.onNodeWithTag("trash-entry-4").assertIsDisplayed()
        compose.onNodeWithTag("trash-entry-2").assertIsDisplayed()
        compose.onNodeWithTag("trash-artifact-4").assertIsDisplayed()
        ut("换回 String 版的输入框").assertIsDisplayed()
        ut("还有 12 天清除").assertIsDisplayed()
        ut("还有 1 天清除").assertIsDisplayed()                 // 没有标题的记录用正文的第一行当名字
        ut("正文").assertIsDisplayed()
        ut("还有 30 天清除").assertIsDisplayed()
        for (tag in listOf("trash-entry-restore-4", "trash-entry-destroy-4", "trash-artifact-restore-4", "trash-artifact-destroy-4")) u(tag).assertIsDisplayed()
        compose.onNodeWithTag("trash-clear").assertIsDisplayed().assertTextEquals("清空")
    }

    @Test fun `something past thirty days says it goes at the next start`() {
        // 清理只在启动时做：删了超过 30 天、还没清掉的不写“还有 0 天”
        show(state(artifacts = listOf(artifact(9, "很久以前删的", 40))))
        ut("下次启动时清除").assertIsDisplayed()
        compose.onNodeWithText("还有 0 天清除", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun `restore calls back for the right thing`() {
        val r = Recorder()
        show(state(entries = listOf(entry(4, "记录", 1)), artifacts = listOf(artifact(4, "成果", 1))), r)
        u("trash-entry-restore-4").performClick()
        u("trash-artifact-restore-4").performClick()
        assertEquals(listOf(4L), r.restoredEntries)
        assertEquals(listOf(4L), r.restoredArtifacts)
        assertTrue("恢复不用问", r.asked.isEmpty())
        assertEquals(0, r.confirmed)
    }

    @Test fun `destroy asks first`() {
        val r = Recorder()
        show(state(entries = listOf(entry(4, "记录", 1), entry(7, "另一条", 1)), artifacts = listOf(artifact(9, "成果", 1))), r)
        u("trash-entry-destroy-7").performClick()
        assertEquals(listOf(TrashTarget.Entry(7)), r.asked)
        u("trash-artifact-destroy-9").performClick()
        assertEquals(listOf(TrashTarget.Entry(7), TrashTarget.Artifact(9)), r.asked)
        assertEquals(0, r.confirmed)
        compose.onNodeWithTag("confirm-dialog").assertDoesNotExist()       // 问话由页面外面（ViewModel）决定开不开
    }

    @Test fun `confirming a destroy calls back once and cancelling does nothing`() {
        val r = Recorder()
        show(state(artifacts = listOf(artifact(9, "成果", 1)), confirm = TrashTarget.Artifact(9)), r)
        compose.onNodeWithText("彻底删除？").assertIsDisplayed()
        compose.onNodeWithText("删除后不能恢复。").assertIsDisplayed()
        compose.onNodeWithTag("confirm-cancel").performClick()
        assertEquals(1, r.cancelled)
        assertEquals(0, r.confirmed)
        compose.onNodeWithTag("confirm-ok").assertTextEquals("删除").performClick()
        assertEquals(1, r.confirmed)
        compose.onNodeWithContentDescription("返回").performClick()
        assertEquals(1, r.back)
    }

    @Test fun `clear asks first`() {
        val r = Recorder()
        val s = state(entries = listOf(entry(4, "记录", 1)))
        show(s, r)
        compose.onNodeWithTag("trash-clear").performClick()
        assertEquals(listOf(TrashTarget.Clear), r.asked)
        assertEquals(0, r.confirmed)
    }

    @Test fun `confirming a clear calls back once`() {
        val r = Recorder()
        show(state(confirm = TrashTarget.Clear), r)
        compose.onNodeWithText("清空回收站？").assertIsDisplayed()
        compose.onNodeWithText("清空后不能恢复。").assertIsDisplayed()
        compose.onNodeWithTag("confirm-ok").assertTextEquals("清空").performClick()
        assertEquals(1, r.confirmed)
    }

    @Test fun `an empty trash says so`() {
        show(state())
        compose.onNodeWithText("回收站是空的").assertIsDisplayed()
        compose.onNodeWithText("记录 0").assertDoesNotExist()
        compose.onNodeWithText("成果 0").assertDoesNotExist()
        compose.onNodeWithTag("trash-clear").assertDoesNotExist()       // 空的就没有“清空”
        compose.onNodeWithContentDescription("返回").assertIsDisplayed()
    }

    @Test fun `nothing is said while the trash is still loading`() {
        show(state(loaded = false))
        compose.onNodeWithText("回收站是空的").assertDoesNotExist()
        compose.onNodeWithTag("trash-clear").assertDoesNotExist()
    }

    @Test fun `destroy is red and restore is green`() {
        show(state(entries = listOf(entry(4, "记录", 1))))
        assertColour(LightColors.error, textColorOf(ut("彻底删除")), "彻底删除的字")
        assertColour(LightColors.primary, textColorOf(ut("恢复")), "恢复的字")
        assertColour(LightColors.error, textColorOf(ut("清空")), "清空的字")
    }

    @Test
    @Config(qualifiers = "w360dp-h891dp-xxhdpi")
    fun `with large text the buttons stay whole and a long title gives way`() {
        show(state(entries = listOf(entry(4, "一个很长很长很长很长很长很长的标题", 1))), fontScale = 1.3f)
        for (label in listOf("恢复", "彻底删除", "清空")) assertTrue(label, fitsOnOneLine(ut(label)))
        val title = compose.onNodeWithText("一个很长很长很长很长很长很长的标题", useUnmergedTree = true)
        val t = title.getUnclippedBoundsInRoot()
        val restore = u("trash-entry-restore-4").getBoundsInRoot()
        assertTrue("标题没有压到按钮上", t.right <= restore.left + 0.5.dp)
    }
}
