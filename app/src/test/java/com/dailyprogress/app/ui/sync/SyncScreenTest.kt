package com.dailyprogress.app.ui.sync

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.dailyprogress.app.domain.sync.SyncProblem
import com.dailyprogress.app.domain.sync.SyncSummary
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class SyncScreenTest {
    @get:Rule val compose = createComposeRule()

    private class Recorder {
        var back = 0; var host = 0; var join = 0; var address = ""; var code = ""; var submit = 0; var confirmJoin = 0; var cancelJoin = 0
        fun actions() = SyncActions(
            onBack = { back++ }, onStartHost = { host++ }, onChooseJoin = { join++ },
            onAddressChange = { address = it }, onCodeInputChange = { code = it }, onStartJoin = { submit++ },
            onConfirmJoin = { confirmJoin++ }, onCancelJoin = { cancelJoin++ },
        )
    }

    private fun show(state: SyncUiState, recorder: Recorder = Recorder()) {
        compose.setContent { DailyProgressTheme { SyncContent(state, recorder.actions()) } }
    }

    @Test fun `pick state explains and starts either side`() {
        val r = Recorder()
        compose.setContent { DailyProgressTheme { SyncContent(SyncUiState(), r.actions()) } }
        compose.onNodeWithTag("page-sync").assertExists()
        compose.onNodeWithText("手机间同步").assertIsDisplayed()
        compose.onNodeWithText("这台手机作为数据来源，用这台的数据覆盖另一台").assertIsDisplayed()
        compose.onNodeWithText("用另一台手机的数据覆盖这台（会先确认）").assertIsDisplayed()
        compose.onNodeWithTag("sync-host-start").performClick()
        compose.onNodeWithTag("sync-join-start").performClick()
        assertEquals(1, r.host)
        assertEquals(1, r.join)
    }

    @Test fun `host shows the address, code and status`() {
        val r = Recorder()
        show(SyncUiState(role = SyncRole.HOST, phase = SyncPhase.WAITING, code = "K7M2P9QX", hosts = listOf("192.168.1.5"), port = 18765), r)
        compose.onNodeWithTag("sync-host-address").assertIsDisplayed()
        compose.onNodeWithText("192.168.1.5:18765").assertIsDisplayed()
        compose.onNodeWithText("K7M2P9QX").assertIsDisplayed()
        compose.onNodeWithTag("sync-cancel").performClick()
        assertEquals(1, r.back)
    }

    @Test fun `host without wifi asks to connect wifi`() {
        show(SyncUiState(role = SyncRole.HOST, phase = SyncPhase.WAITING, code = "K7M2P9QX", hosts = emptyList(), port = 18765))
        compose.onNodeWithTag("sync-no-wifi").assertIsDisplayed()
        compose.onNodeWithTag("sync-host-address").assertDoesNotExist()
    }

    @Test fun `done shows the summary and can finish`() {
        val r = Recorder()
        show(SyncUiState(role = SyncRole.JOIN, phase = SyncPhase.DONE, summary = SyncSummary(3, 2, 1)), r)
        compose.onNodeWithText("同步完成，这台手机已用对方的数据覆盖").assertIsDisplayed()
        compose.onNodeWithText("计划 3 个 · 记录 2 条 · 对话 1 个").assertIsDisplayed()
        compose.onNodeWithTag("sync-done").performClick()
        assertEquals(1, r.back)
    }

    @Test fun `host done says the other phone was overwritten`() {
        show(SyncUiState(role = SyncRole.HOST, phase = SyncPhase.DONE, summary = SyncSummary(3, 2, 1)))
        compose.onNodeWithText("同步完成，对方手机已用这台手机的数据覆盖").assertIsDisplayed()
    }

    @Test fun `confirming overwrite dialog`() {
        val r = Recorder()
        show(SyncUiState(role = SyncRole.JOIN, phase = SyncPhase.IDLE, address = "192.168.1.5:18765", codeInput = "K7M2P9QX", confirmJoin = true), r)
        compose.onNodeWithText("用对方的数据覆盖这台手机？").assertIsDisplayed()
        compose.onNodeWithText("覆盖").performClick()
        assertEquals(1, r.confirmJoin)
        compose.onNodeWithText("取消").assertExists()
    }

    @Test fun `join needs address and code and shows problems`() {
        val r = Recorder()
        show(SyncUiState(role = SyncRole.JOIN, phase = SyncPhase.IDLE), r)
        compose.onNodeWithTag("sync-address-input").assertIsDisplayed()
        compose.onNodeWithTag("sync-code-input").assertIsDisplayed()
        compose.onNodeWithTag("sync-join-submit").assertIsNotEnabled()
        compose.onNodeWithTag("sync-code-input").performTextInput("abcd2345")
        assertEquals("abcd2345", r.code)
    }

    @Test fun `join failure explains why and can retry`() {
        val r = Recorder()
        show(SyncUiState(role = SyncRole.JOIN, phase = SyncPhase.FAILED, problem = SyncProblem.BAD_CODE, address = "192.168.1.5:18765", codeInput = "K7M2P9QX"), r)
        compose.onNodeWithTag("sync-problem").assertIsDisplayed()
        compose.onNodeWithText(syncProblemText(SyncProblem.BAD_CODE)).assertIsDisplayed()
        compose.onNodeWithTag("sync-join-submit").assertIsEnabled().performClick()
        assertEquals(1, r.submit)
    }

    @Test fun `syncing shows progress and locks the inputs`() {
        show(SyncUiState(role = SyncRole.JOIN, phase = SyncPhase.SYNCING, address = "192.168.1.5:18765", codeInput = "K7M2P9QX"))
        compose.onNodeWithTag("sync-join-status").assertIsDisplayed()
        compose.onNodeWithTag("sync-join-submit").assertDoesNotExist()
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onNodeWithTag(tag: String) = onNodeWithTag(tag, useUnmergedTree = true)
}
