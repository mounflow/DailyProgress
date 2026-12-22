package com.dailyprogress.app.ui.ai

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.dailyprogress.app.domain.model.Conversation
import com.dailyprogress.app.domain.model.ConversationKind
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class ChatHistoryScreenTest {
    @get:Rule val compose = createComposeRule()

    private val now = Instant.parse("2026-12-22T08:00:00Z")
    private fun row(id: Long, kind: ConversationKind, title: String, shown: String, date: String, count: Int) =
        ConversationRow(Conversation(id = id, kind = kind, title = title, createdAt = now, updatedAt = now), shown, date, count)

    @Test fun `conversations are listed`() {
        val opened = ArrayList<Long>()
        var back = 0
        compose.setContent {
            DailyProgressTheme {
                ChatHistoryContent(
                    ChatHistoryUiState(
                        rows = listOf(
                            row(2, ConversationKind.ENTRY_DISCUSSION, "C语言笔记", "讨论：C语言笔记", "12月21日 13:04", 6),
                            row(1, ConversationKind.COACH, "教练", "教练", "2025年12月19日 21:04", 0),
                        ),
                        loaded = true,
                    ),
                    ChatHistoryActions(onBack = { back += 1 }, onOpen = { opened += it }),
                )
            }
        }
        compose.onNodeWithTag("page-conversations").assertIsDisplayed()
        compose.onNodeWithText("历史对话").assertIsDisplayed()
        compose.onNodeWithText("讨论：C语言笔记").assertIsDisplayed()
        compose.onNodeWithText("12月21日 13:04 · 6 条消息").assertIsDisplayed()
        compose.onNodeWithText("教练").assertIsDisplayed()
        compose.onNodeWithText("2025年12月19日 21:04 · 0 条消息").assertIsDisplayed()
        // 新的在上面
        val top = compose.onNodeWithTag("conversation-2").getBoundsInRoot().top
        val bottom = compose.onNodeWithTag("conversation-1").getBoundsInRoot().top
        assertTrue("新的在上面：$top / $bottom", top < bottom)
        compose.onNodeWithTag("conversation-1").performClick()
        compose.runOnIdle { assertEquals(listOf(1L), opened) }
        compose.onNodeWithContentDescription("返回").performClick()
        compose.runOnIdle { assertEquals(1, back) }
    }

    @Test fun `nothing yet says so`() {
        compose.setContent { DailyProgressTheme { ChatHistoryContent(ChatHistoryUiState(loaded = true), ChatHistoryActions()) } }
        compose.onNodeWithTag("page-conversations").assertIsDisplayed()
        compose.onNodeWithText("还没有对话").assertIsDisplayed()
        compose.onNodeWithTag("conversation-1").assertDoesNotExist()
    }
}
