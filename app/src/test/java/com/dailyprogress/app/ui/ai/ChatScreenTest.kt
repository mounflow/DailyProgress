package com.dailyprogress.app.ui.ai

import android.view.KeyEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.ai.model.ContextItem
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.ChatMessage
import com.dailyprogress.app.domain.model.MessageRole
import com.dailyprogress.app.domain.model.MessageStatus
import com.dailyprogress.app.domain.stats.Formatting
import com.dailyprogress.app.domain.usecase.ai.AttachmentLabels
import com.dailyprogress.app.domain.usecase.ai.ChatUseCases
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.model.Attachment
import com.dailyprogress.app.ui.Px
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.textColorOf
import com.dailyprogress.app.ui.px
import com.dailyprogress.app.ui.midY
import com.dailyprogress.app.ui.pxAt
import com.dailyprogress.app.ui.textLayoutOf
import com.dailyprogress.app.ui.components.TOP_BAR_SUBTITLE
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import com.dailyprogress.app.ui.theme.LightAppColors
import com.dailyprogress.app.ui.theme.LightColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class ChatScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val now = Instant.parse("2026-12-22T08:00:00Z")
    private val today = LocalDate.now()
    private val long = "一个非常非常非常非常非常非常非常非常长的记录标题用来测试省略号够不够长"

    private fun said(id: Long, text: String) = ChatMessage(id = id, conversationId = 1, role = MessageRole.USER, content = text, createdAt = now)
    private fun replied(id: Long, text: String, status: MessageStatus = MessageStatus.OK) =
        ChatMessage(id = id, conversationId = 1, role = MessageRole.ASSISTANT, content = text, status = status, createdAt = now)

    /** 一问一答几轮：id 是 1 起的奇数提问、偶数回答 */
    private fun talk(rounds: Int): List<ChatMessage> = (1..rounds).flatMap { listOf(said(2L * it - 1, "提问 $it"), replied(2L * it, "回答 $it")) }

    /**
     * 页面：状态可以改，界面要做的事按顺序记在 [got] 里。
     * 视图模型听了一定会改的状态（菜单开合、确认框、输入框里的字、保存问话）这里照常改回去，和真的一样
     */
    private var focusManager: FocusManager? = null

    private inner class Page(first: ChatUiState) {
        var state by mutableStateOf(first)
            private set
        val got = ArrayList<String>()

        fun set(change: (ChatUiState) -> ChatUiState) {
            state = change(state)
        }

        fun show() = compose.setContent {
            DailyProgressTheme {
                focusManager = LocalFocusManager.current
                ChatContent(
                    state,
                    ChatActions(
                        onBack = { got += "back" }, onOpenHistory = { got += "history" }, onOpenSettings = { got += "settings" },
                        onSubtitle = { got += "subtitle" },
                        onMenu = { got += "menu"; set { it.copy(menu = true) } },
                        onDismissMenu = { got += "dismissMenu"; set { it.copy(menu = false) } },
                        onNewConversation = { got += "new"; set { it.copy(menu = false) } },
                        onRequestDelete = { got += "requestDelete"; set { it.copy(menu = false, confirmDelete = true) } },
                        onCopy = { got += "copy ${it.id}" }, onRequestSave = { got += "save ${it.id}" },
                        onRegenerate = { got += "regenerate" }, onRetry = { got += "retry" },
                        onInputChange = { text -> got += "input $text"; set { it.copy(input = text) } },
                        onSend = { got += "send" }, onAttach = { got += "attach" }, onRemovePending = { got += "remove $it" },
                        onCloseAttach = { got += "closeAttach"; set { it.copy(attach = null) } },
                        onToggleStats = { got += "stats ${ChatUseCases.itemKey(it)}" },
                        onSearch = { text -> got += "search $text"; set { it.copy(attach = it.attach?.copy(query = text)) } },
                        onToggleEntry = { id -> got += "entry $id" },
                        onDoneAttach = { got += "doneAttach"; set { it.copy(attach = null) } },
                        onCloseManifest = { got += "closeManifest"; set { it.copy(manifestOpen = false) } },
                        onCancelDelete = { got += "cancelDelete"; set { it.copy(confirmDelete = false) } },
                        onDelete = { got += "delete"; set { it.copy(confirmDelete = false) } },
                        onSaveTitleChange = { text -> got += "title $text"; set { it.copy(save = it.save?.copy(title = text)) } },
                        onSaveType = { type -> got += "type ${type.name}"; set { it.copy(save = it.save?.copy(type = type)) } },
                        onCancelSave = { got += "cancelSave"; set { it.copy(save = null) } },
                        onConfirmSave = { got += "confirmSave"; set { it.copy(save = null) } },
                    ),
                )
            }
        }
    }

    private fun entry(id: Long, title: String) = WorkspaceEntry(id = id, title = title, content = "正文", createdAt = now, updatedAt = now)

    private fun tagStartingWith(prefix: String) = SemanticsMatcher("testTag 以 $prefix 开头") {
        it.config.contains(SemanticsProperties.TestTag) && it.config[SemanticsProperties.TestTag].startsWith(prefix)
    }

    /** 按返回键，把弹出来的菜单收起来。按键要送给菜单自己那个窗口，不是页面 */
    private fun pressBackOnMenu() {
        val menu = compose.onAllNodes(isRoot()).fetchSemanticsNodes().last()
        val window = (menu.root as ViewRootForTest).view.parent as View
        compose.runOnUiThread {
            window.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
            window.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
        }
        compose.waitForIdle()
    }

    private fun height(node: SemanticsNodeInteraction) = node.getBoundsInRoot().let { (it.bottom - it.top).value }
    private fun width(node: SemanticsNodeInteraction) = node.getBoundsInRoot().let { (it.right - it.left).value }

    /** 列表里现在排着版的那些话 */
    private fun laidOut() = compose.onAllNodes(hasText("提问", substring = true) or hasText("回答", substring = true))
        .fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].first().text }.toSet()

    @Test fun `ai replies sit on the left and the user's words on the right`() {
        Page(
            ChatUiState(
                title = "教练", loading = false, canSave = true,
                messages = listOf(said(1, "顺着调用关系看，看到第三层就乱了。"), replied(2, "先找核心数据结构。")),
            ),
        ).show()
        val ai = compose.onNodeWithTag("chat-ai-2")
        val mine = compose.onNodeWithTag("chat-user-1")
        ai.assertIsDisplayed()
        mine.assertIsDisplayed()
        val page = compose.onNodeWithTag("page-chat").getBoundsInRoot()
        val a = ai.getBoundsInRoot()
        val m = mine.getBoundsInRoot()
        assertTrue("AI 的气泡从左边开始：$a", a.left < page.left + 20.dp)
        assertTrue("AI 的气泡占了大半行：$a / $page", a.right - a.left > (page.right - page.left) * 0.8f)
        assertTrue("用户的话靠右：$m / $page", page.right - m.right < 20.dp)
        assertTrue("用户的话不占满：$m", m.right - m.left < (page.right - page.left) * 0.8f)
        assertTrue("先问后答", m.bottom <= a.top)
        // 白气泡、浅绿气泡
        // （离角 8dp：圆角是 18dp，太靠角就采到气泡外面了）
        assertColour(LightAppColors.card, compose.px(ai, dx = -((a.right - a.left) / 2 - 8.dp), dy = -((a.bottom - a.top) / 2 - 8.dp)), "AI 的气泡")
        assertColour(LightAppColors.tint, compose.px(mine, dx = (m.right - m.left) / 2 - 8.dp, dy = -((m.bottom - m.top) / 2 - 8.dp)), "用户的气泡")
        // AI 的字小一号；用户的字是粗的
        assertEquals(14, textLayoutOf(compose.onNodeWithText("先找核心数据结构。")).layoutInput.style.fontSize.value.toInt())
        assertTrue(compose.onNodeWithText("先找核心数据结构。").getBoundsInRoot().left >= a.left)
        val mineText = compose.onNodeWithText("顺着调用关系看，看到第三层就乱了。")
        assertEquals(FontWeight.W700, textLayoutOf(mineText).layoutInput.style.fontWeight)
        assertColour(LightAppColors.onTint, textColorOf(mineText), "用户的话的字")
        // 回复下面不再一直挂着“复制”“保存为成果”；长按气泡才弹出来
        compose.onAllNodesWithText("复制").assertCountEquals(0)
        compose.onAllNodesWithText("保存为成果").assertCountEquals(0)
        ai.performTouchInput { longClick() }
        compose.onNodeWithTag("chat-reply-actions-title").assertIsDisplayed()
        compose.onNodeWithTag("chat-reply-copy").assertIsDisplayed()
        compose.onNodeWithTag("chat-reply-save").assertIsDisplayed()
    }

    @Test fun `only whole replies can be saved, and only where the conversation allows`() {
        val page = Page(
            ChatUiState(
                loading = false, canSave = true,
                messages = listOf(said(1, "问一句"), replied(2, "完整的回复"), replied(4, "半截的回复", MessageStatus.INTERRUPTED)),
            ),
        )
        page.show()
        // 完整的回复：复制和保存为成果都有
        compose.onNodeWithTag("chat-ai-2").performTouchInput { longClick() }
        compose.onNodeWithTag("chat-reply-copy").assertIsDisplayed()
        compose.onNodeWithTag("chat-reply-save").assertIsDisplayed()
        compose.onNodeWithTag("chat-reply-copy").performClick()
        compose.waitForIdle()
        // 半截的回复可以先复制，不留给它“保存为成果”
        compose.onNodeWithTag("chat-ai-4").performTouchInput { longClick() }
        compose.onNodeWithTag("chat-reply-copy").assertIsDisplayed()
        compose.onNodeWithTag("chat-reply-save").assertDoesNotExist()
        compose.onNodeWithTag("chat-reply-copy").performClick()
        compose.waitForIdle()
        // 这个对话不让保存成果：只剩复制
        page.set { it.copy(canSave = false) }
        compose.onNodeWithTag("chat-ai-2").performTouchInput { longClick() }
        compose.onNodeWithTag("chat-reply-save").assertDoesNotExist()
        compose.onNodeWithTag("chat-reply-copy").assertIsDisplayed()
    }

    @Test fun `a reply being generated shows the dots until the first characters arrive`() {
        val page = Page(ChatUiState(title = "教练", loading = false, generating = true, input = "问一句"))
        page.show()
        compose.onNodeWithTag("chat-typing").assertIsDisplayed()
        compose.onNodeWithContentDescription("AI 正在回复").assertIsDisplayed()
        page.set { it.copy(streaming = "先问一个最关键的：") }
        compose.onNodeWithTag("chat-typing").assertDoesNotExist()
        compose.onNodeWithText("先问一个最关键的：").assertIsDisplayed()
        // 出字以后就是一条 AI 的气泡在长，没有复制
        val streaming = compose.onNodeWithTag("chat-streaming")
        streaming.assertIsDisplayed()
        assertTrue(streaming.getBoundsInRoot().left < compose.onNodeWithTag("page-chat").getBoundsInRoot().left + 20.dp)
        compose.onAllNodes(tagStartingWith("chat-ai-copy-")).assertCountEquals(0)
        page.set { it.copy(generating = false, streaming = "") }
        compose.onNodeWithTag("chat-streaming").assertDoesNotExist()
    }

    @Test fun `a cut-off reply is marked and offers regenerate`() {
        val page = Page(
            ChatUiState(
                loading = false, canSave = true, regenerate = true,
                messages = listOf(said(1, "问一句"), replied(2, "半截", MessageStatus.INTERRUPTED)),
            ),
        )
        page.show()
        val bubble = compose.onNodeWithTag("chat-ai-2").getBoundsInRoot()
        val mark = compose.onNodeWithTag("chat-interrupted-2")
        mark.assertTextEquals("生成中断")
        assertTrue("标签在气泡下面：$mark / $bubble", mark.getBoundsInRoot().top >= bubble.bottom)
        compose.onNodeWithText("半截").assertIsDisplayed()
        val again = compose.onNodeWithTag("chat-regenerate")
        again.assertIsDisplayed()
        assertTrue("重新生成在最下面", again.getBoundsInRoot().top >= mark.getBoundsInRoot().bottom)
        again.performClick()
        compose.runOnIdle { assertEquals(listOf("regenerate"), page.got) }
        page.set { it.copy(regenerate = false) }
        compose.onNodeWithTag("chat-regenerate").assertDoesNotExist()
    }

    @Test fun `errors offer retry or the way to settings`() {
        val page = Page(ChatUiState(title = "教练", loading = false, error = ChatError("网络连接失败", retry = true, settings = false)))
        page.show()
        compose.onNodeWithTag("chat-error").assertTextEquals("网络连接失败")
        assertColour(LightColors.error, textColorOf(compose.onNodeWithTag("chat-error")), "出错行")
        val retry = compose.onNodeWithTag("chat-retry")
        retry.assertIsDisplayed()
        assertTrue("重试紧跟在出错的字后面", retry.getBoundsInRoot().left >= compose.onNodeWithTag("chat-error").getBoundsInRoot().right - 16.dp)
        compose.onNodeWithTag("chat-settings").assertDoesNotExist()
        compose.onNodeWithTag("chat-regenerate").assertDoesNotExist()
        retry.performClick()
        compose.runOnIdle { assertEquals(listOf("retry"), page.got) }
        page.set { it.copy(error = ChatError("API Key 无效", retry = false, settings = true)) }
        compose.onNodeWithTag("chat-retry").assertDoesNotExist()
        compose.onNodeWithTag("chat-error").assertTextEquals("API Key 无效")
        compose.onNodeWithTag("chat-settings").performClick()
        compose.runOnIdle { assertEquals(listOf("retry", "settings"), page.got) }
    }

    @Test fun `the bottom bar has attach, input and send, and send is off while generating`() {
        val page = Page(ChatUiState(title = "教练", loading = false))
        page.show()
        val input = compose.onNodeWithTag("chat-input")
        val send = compose.onNodeWithTag("chat-send")
        val attach = compose.onNodeWithTag("chat-attach")
        input.assertIsDisplayed()
        compose.onNodeWithText("继续问，或者换个话题").assertIsDisplayed()
        compose.onNodeWithText("附带").assertIsDisplayed()
        send.assertIsNotEnabled()
        // 输入框在最下面一行，发送键在它右边、附带在它左边；底是白的
        val i = input.getBoundsInRoot()
        val whole = compose.onNodeWithTag("page-chat").getBoundsInRoot()
        assertTrue("输入框离页面底太远：$i / $whole", (whole.bottom - i.bottom).value < 40f)
        assertTrue(send.getBoundsInRoot().left >= i.right)
        assertTrue("附带紧挨着输入框", attach.getBoundsInRoot().right <= i.left + 1.dp)
        val composer = compose.onNodeWithTag("chat-composer").getBoundsInRoot()
        assertColour(LightAppColors.card, compose.pxAt(6.dp, composer.midY), "底部输入区的底")
        assertColour(LightAppColors.chip, compose.px(input, dx = -((i.right - i.left) / 2 - 4.dp)), "输入框的底")
        // 能点的地方都是 48dp
        assertEquals(48f, height(send), 0.01f)
        assertEquals(48f, width(send), 0.01f)
        assertEquals(48f, height(attach), 0.01f)
        attach.performClick()
        compose.runOnIdle { assertEquals(listOf("attach"), page.got) }
        // 打了字就能发；键盘上的发送键也能发
        input.performTextInput("那 free 呢")
        compose.runOnIdle { assertEquals(listOf("attach", "input 那 free 呢"), page.got) }
        send.assertIsEnabled()
        // 输入框画出来是 40dp 高，上下各 4dp 的地方点的也能把光标放进去（输入框自己的触摸区被撑到 48dp）
        val box = input.getBoundsInRoot()
        compose.onNodeWithText("继续问，或者换个话题").assertDoesNotExist()
        compose.runOnIdle { focusManager?.clearFocus() }
        compose.waitForIdle()
        input.assertIsNotFocused()
        compose.onNodeWithTag("chat-composer").performTouchInput { click(Offset((box.left - composer.left + 60.dp).toPx(), (box.top - composer.top - 3.5.dp).toPx())) }
        input.assertIsFocused()
        compose.runOnIdle { focusManager?.clearFocus() }
        compose.waitForIdle()
        input.assertIsNotFocused()
        compose.onNodeWithTag("chat-composer").performTouchInput { click(Offset((box.left - composer.left + 60.dp).toPx(), (box.bottom - composer.top + 3.5.dp).toPx())) }
        input.assertIsFocused()
        input.performImeAction()
        compose.runOnIdle { assertEquals(listOf("attach", "input 那 free 呢", "send"), page.got) }
        send.performClick()
        compose.runOnIdle { assertEquals("send", page.got.last()) }
        // （圆心偏右 16dp：在圆里、图标外）
        assertColour(LightColors.primary, compose.px(send, dx = 16.dp), "发送键的圆")
        // 生成中不能发，圆淡下去
        page.set { it.copy(generating = true) }
        compose.onNodeWithTag("chat-send").assertIsNotEnabled()
        assertFalse("淡下去的发送键", Px.same(LightColors.primary, compose.px(compose.onNodeWithTag("chat-send"), dx = 16.dp)))
        // 只有空白也不能发
        page.set { it.copy(generating = false, input = "   ") }
        compose.onNodeWithTag("chat-send").assertIsNotEnabled()
    }

    @Test fun `an empty conversation shows only the input`() {
        val page = Page(ChatUiState(title = "教练", loading = false))
        page.show()
        compose.onNodeWithTag("chat-input").assertIsDisplayed()
        compose.onAllNodes(hasAnyAncestor(hasTestTag("chat-list"))).assertCountEquals(0)
        compose.onNodeWithContentDescription("返回").assertIsDisplayed()
        // 还在读的时候什么都不画
        page.set { it.copy(loading = true) }
        compose.onNodeWithTag("chat-input").assertDoesNotExist()
        compose.onNodeWithTag("chat-list").assertDoesNotExist()
    }

    @Test fun `the top bar names the conversation, counts the attachments and offers history and a menu`() {
        val page = Page(ChatUiState(title = "讨论：C语言笔记", attachedCount = 2, loading = false))
        page.show()
        compose.onNodeWithTag("chat-title").assertTextEquals("讨论：C语言笔记")
        compose.onNodeWithTag(TOP_BAR_SUBTITLE).assertContentDescriptionEquals("附带 2 条记录")
        compose.onNodeWithText("附带 2 条记录", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("chat-history").performClick()
        compose.onNodeWithTag("chat-menu").performClick()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithTag(TOP_BAR_SUBTITLE).performClick()
        compose.runOnIdle { assertEquals(listOf("history", "menu", "back", "subtitle"), page.got) }
        // 没有附带资料就不写第二行
        page.set { it.copy(attachedCount = 0) }
        compose.onNodeWithTag(TOP_BAR_SUBTITLE).assertDoesNotExist()
        // 名字太长：一行，省略号收尾
        page.set { it.copy(title = long) }
        val layout = textLayoutOf(compose.onNodeWithTag("chat-title"))
        assertEquals(1, layout.lineCount)
        assertTrue(layout.isLineEllipsized(0))
    }

    @Test fun `the menu offers a new conversation and delete, and delete asks first`() {
        val page = Page(ChatUiState(title = "教练", loading = false))
        page.show()
        compose.onNodeWithTag("chat-menu-new").assertDoesNotExist()
        // 点菜单键打开；按返回键收起来
        compose.onNodeWithTag("chat-menu").performClick()
        compose.onNodeWithText("新对话").assertIsDisplayed()
        compose.onNodeWithText("删除对话").assertIsDisplayed()
        pressBackOnMenu()
        compose.onNodeWithTag("chat-menu-new").assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf("menu", "dismissMenu"), page.got) }
        // “新对话”：菜单收起来
        compose.onNodeWithTag("chat-menu").performClick()
        compose.onNodeWithText("新对话").performClick()
        compose.onNodeWithTag("chat-menu-new").assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf("menu", "dismissMenu", "menu", "new"), page.got) }
        // “删除对话”：先问一句；取消了什么都不发生
        compose.onNodeWithTag("chat-menu").performClick()
        compose.onNodeWithText("删除对话").performClick()
        compose.onNodeWithTag("chat-menu-new").assertDoesNotExist()
        compose.onNodeWithText("删除对话？").assertIsDisplayed()
        compose.onNodeWithText("删除后不能恢复。").assertIsDisplayed()
        compose.onNodeWithTag("confirm-cancel").performClick()
        compose.runOnIdle { assertEquals(listOf("menu", "dismissMenu", "menu", "new", "menu", "requestDelete", "cancelDelete"), page.got) }
        compose.onNodeWithText("删除对话？").assertDoesNotExist()
        // 确认了才删
        compose.onNodeWithTag("chat-menu").performClick()
        compose.onNodeWithText("删除对话").performClick()
        compose.onNodeWithTag("confirm-ok").performClick()
        compose.runOnIdle {
            assertEquals(listOf("menu", "dismissMenu", "menu", "new", "menu", "requestDelete", "cancelDelete", "menu", "requestDelete", "delete"), page.got)
        }
    }

    @Test fun `saving asks for a title and a type and refuses a blank title`() {
        val page = Page(ChatUiState(title = "教练", loading = false))
        page.show()
        compose.onNodeWithTag("chat-save-title").assertDoesNotExist()
        page.set { it.copy(save = ChatSave(replied(7, "## 要点"), "  ", ArtifactType.KEY_POINTS)) }
        val title = compose.onNodeWithTag("chat-save-title")
        title.assertIsDisplayed()
        compose.onNodeWithText("保存为成果").assertIsDisplayed()
        val save = compose.onNodeWithTag("chat-save-confirm")
        save.assertIsNotEnabled()
        // 八种类型；一开始选中的是核心观点
        assertEquals(8, compose.onAllNodes(tagStartingWith("chat-save-type-")).fetchSemanticsNodes().size)
        compose.onNodeWithTag("chat-save-type-KEY_POINTS").assertIsSelected()
        compose.onNodeWithTag("chat-save-type-LEARNING_SUMMARY").assertIsNotSelected()
        compose.onNodeWithTag("chat-save-type-LEARNING_SUMMARY").performClick()
        compose.runOnIdle { assertEquals(listOf("type LEARNING_SUMMARY"), page.got) }
        compose.onNodeWithTag("chat-save-type-LEARNING_SUMMARY").assertIsSelected()
        compose.onNodeWithTag("chat-save-type-KEY_POINTS").assertIsNotSelected()
        title.performTextReplacement("我的要点")
        save.assertIsEnabled()
        save.performClick()
        compose.runOnIdle { assertEquals(listOf("type LEARNING_SUMMARY", "title 我的要点", "confirmSave"), page.got) }
        // 存好了问话收起来
        compose.onNodeWithTag("chat-save-title").assertDoesNotExist()
        // 取消也收起来
        page.set { it.copy(save = ChatSave(replied(7, "## 要点"), "要点", ArtifactType.KEY_POINTS)) }
        compose.onNodeWithText("取消").performClick()
        compose.runOnIdle { assertEquals(listOf("type LEARNING_SUMMARY", "title 我的要点", "confirmSave", "cancelSave"), page.got) }
        compose.onNodeWithTag("chat-save-title").assertDoesNotExist()
    }

    @Test fun `attachments are listed above the message that carried them`() {
        val mine = Attachment("entry", id = 3, title = "C语言笔记", chars = 120)
        val week = Attachment("periodStats", from = "2026-12-14", to = "2026-12-20")
        val day = Attachment("dayStats", date = today.toString())
        Page(
            ChatUiState(
                loading = false,
                messages = listOf(said(1, "请和我讨论这条记录。"), replied(2, "好的。"), said(3, "那这一周呢？"), said(5, "今天呢？")),
                added = mapOf(1L to listOf(mine), 3L to listOf(week), 5L to listOf(day)),
            ),
        ).show()
        val tags = compose.onNodeWithTag("chat-user-tags-1").getBoundsInRoot()
        compose.onNodeWithText("记录 · C语言笔记").assertIsDisplayed()
        val bubble = compose.onNodeWithTag("chat-user-1").getBoundsInRoot()
        assertTrue("小标签在气泡上面：$tags / $bubble", tags.bottom <= bubble.top)
        assertTrue("小标签靠右：$tags / $bubble", tags.right >= bubble.right - 1.dp)
        compose.onNodeWithText("执行统计 · 12月14日–12月20日").assertIsDisplayed()
        compose.onNodeWithText(AttachmentLabels.day(today, today)).assertIsDisplayed()
        // 没有新附带的、AI 的消息上面不画这一行
        compose.onAllNodesWithTag("chat-user-tags-2").assertCountEquals(0)
    }

    @Test fun `pending attachments sit above the input and can be removed`() {
        val page = Page(
            ChatUiState(
                loading = false,
                pending = listOf(ContextItem.Entry(3, "C语言笔记", today, "正文"), ContextItem.DayStats(today, emptyList())),
            ),
        )
        page.show()
        val first = compose.onNodeWithTag("chat-pending-0", useUnmergedTree = true)
        val second = compose.onNodeWithTag("chat-pending-1", useUnmergedTree = true)
        compose.onNodeWithText("记录 · C语言笔记").assertIsDisplayed()
        compose.onNodeWithText("今天的执行统计").assertIsDisplayed()
        val input = compose.onNodeWithTag("chat-input").getBoundsInRoot()
        assertTrue("待发的附带在输入框上面：$first / $input", first.getBoundsInRoot().bottom <= input.top)
        assertTrue(first.getBoundsInRoot().right < second.getBoundsInRoot().left)
        // 标签看着只有 28dp 高；点标签就是去掉，能点的地方是当中至少 48dp 见方：标签下面 19dp 也点得到
        assertEquals(28f, height(first), 0.01f)
        val remove = compose.onNodeWithTag("chat-pending-remove-1")
        assertEquals(48f, height(remove), 0.01f)
        assertTrue(width(remove) >= 48f)
        compose.onNodeWithTag("chat-pending-remove-1").assertContentDescriptionEquals("不再附带今天的执行统计")
        remove.performTouchInput { click(Offset(center.x, center.y + 19.dp.toPx())) }
        compose.runOnIdle { assertEquals(listOf("remove 1"), page.got) }
        compose.onNodeWithTag("chat-pending-remove-0").performClick()
        compose.runOnIdle { assertEquals(listOf("remove 1", "remove 0"), page.got) }
        page.set { it.copy(pending = emptyList()) }
        compose.onNodeWithTag("chat-pending-0", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("chat-pending-remove-0").assertDoesNotExist()
    }

    @Test fun `copying from the long-press sheet flashes above the input, and so does a saved note`() {
        val page = Page(ChatUiState(title = "教练", loading = false, messages = listOf(replied(2, "一"), replied(4, "二"))))
        page.show()
        compose.onNodeWithTag("chat-flash").assertDoesNotExist()
        compose.onNodeWithTag("chat-ai-2").performTouchInput { longClick() }
        compose.onNodeWithTag("chat-reply-copy").performClick()
        compose.runOnIdle { assertEquals(listOf("copy 2"), page.got) }
        compose.onNodeWithTag("chat-reply-copy").assertDoesNotExist()
        page.set { it.copy(flash = "已复制") }
        compose.onNodeWithTag("chat-flash").assertTextEquals("已复制")
        page.set { it.copy(flash = "已保存为成果") }
        val flash = compose.onNodeWithTag("chat-flash")
        flash.assertTextEquals("已保存为成果")
        val input = compose.onNodeWithTag("chat-input").getBoundsInRoot()
        assertTrue("提示在输入框上面：$flash / $input", flash.getBoundsInRoot().bottom <= input.top)
        page.set { it.copy(flash = null) }
        compose.onNodeWithTag("chat-flash").assertDoesNotExist()
    }

    @Test fun `without ai the page says so and leads to settings`() {
        val page = Page(ChatUiState(title = "教练", loading = false, aiConfigured = false))
        page.show()
        compose.onNodeWithText("还没有配置 AI 服务").assertIsDisplayed()
        compose.onNodeWithTag("chat-settings").performClick()
        compose.runOnIdle { assertEquals(listOf("settings"), page.got) }
        // 出错行自己有“去设置”，不再多说一句
        page.set { it.copy(error = ChatError("还没有配置 AI 服务", retry = false, settings = true)) }
        compose.onAllNodesWithText("还没有配置 AI 服务").assertCountEquals(1)
        compose.onAllNodesWithTag("chat-settings").assertCountEquals(1)
        page.set { it.copy(aiConfigured = true, error = null) }
        compose.onNodeWithText("还没有配置 AI 服务").assertDoesNotExist()
        compose.onNodeWithTag("chat-settings").assertDoesNotExist()
    }

    @Test fun `new replies keep the page at the bottom, even a very long one`() {
        val page = Page(ChatUiState(title = "教练", loading = false, messages = talk(30)))
        page.show()
        compose.onNodeWithText("回答 30").assertIsDisplayed()
        compose.onNodeWithText("提问 1").assertDoesNotExist()
        // 一条比屏幕还长的回复：停在它的末尾
        page.set { it.copy(messages = it.messages + replied(99, (1..40).joinToString("\n\n") { "第 ${it} 段。" })) }
        compose.onNodeWithText("第 40 段。").assertIsDisplayed()
        // 生成中新出的字也在视野里
        page.set { it.copy(messages = it.messages.dropLast(1), generating = true, streaming = "新的一段。\n\n再一段。\n\n最后一段。") }
        compose.onNodeWithText("最后一段。").assertIsDisplayed()
    }

    @Test fun `reading earlier messages is not interrupted by new ones`() {
        val page = Page(ChatUiState(title = "教练", loading = false, messages = talk(30)))
        page.show()
        compose.onNodeWithText("回答 30").assertIsDisplayed()
        repeat(2) {
            compose.onNodeWithTag("chat-list").performTouchInput { swipeDown() }
            compose.waitForIdle()
        }
        val reading = laidOut()
        assertFalse("往上翻了", "回答 30" in reading)
        assertTrue(reading.isNotEmpty())
        page.set { it.copy(messages = it.messages + said(100, "新的提问") + replied(101, "新的回答")) }
        compose.waitForIdle()
        assertEquals("还在原来的位置", reading, laidOut())
        // 翻回最底下：以后新来的又带着走
        repeat(8) {
            compose.onNodeWithTag("chat-list").performTouchInput { swipeUp() }
            compose.waitForIdle()
        }
        assertTrue("翻到了最底下", "新的回答" in laidOut())
        page.set { it.copy(messages = it.messages + said(102, "再来一句")) }
        compose.waitForIdle()
        compose.onNodeWithText("再来一句").assertIsDisplayed()
    }

    @Test fun `the attach sheet and the manifest are wired to the page`() {
        val day = ContextItem.DayStats(today, emptyList())
        val page = Page(ChatUiState(title = "教练", loading = false, messages = listOf(said(1, "问一句"), replied(2, "答一句")), added = mapOf(1L to listOf(Attachment("dayStats", date = today.toString()))), attachedCount = 1))
        page.show()
        // 顶栏第二行写着附带了几条；点了是附带清单
        compose.onNodeWithTag(TOP_BAR_SUBTITLE).performClick()
        compose.runOnIdle { assertEquals(listOf("subtitle"), page.got) }
        page.set { it.copy(manifestOpen = true, manifest = listOf(Attachment("entry", id = 1, title = "C语言笔记", chars = 3000))) }
        compose.onNodeWithTag("sheet-manifest").assertTextEquals("附带清单")
        compose.onNodeWithText("记录 · C语言笔记").assertIsDisplayed()
        compose.onNodeWithContentDescription("Close sheet").performTouchInput { click(Offset(4f, 4f)) }
        compose.runOnIdle { assertEquals(listOf("subtitle", "closeManifest"), page.got) }
        // “附带”：弹层里三样统计、搜记录、勾一条，完成以后收起来
        compose.onNodeWithTag("chat-attach").performClick()
        compose.runOnIdle { assertEquals(listOf("subtitle", "closeManifest", "attach"), page.got) }
        page.set { it.copy(attach = AttachState(options = listOf(StatsOption(day, "今天的执行统计", picked = false, attached = false)), results = listOf(entry(3, "指针")))) }
        compose.onNodeWithTag("attach-stats-day").performClick()
        compose.onNodeWithTag("attach-search").performTextInput("指")
        compose.onNodeWithTag("attach-entry-3").performClick()
        compose.onNodeWithTag("attach-done").performClick()
        compose.runOnIdle {
            assertEquals(listOf("subtitle", "closeManifest", "attach", "stats 一天$today", "search 指", "entry 3", "doneAttach"), page.got)
        }
        compose.onNodeWithTag("attach-done").assertDoesNotExist()
        // 弹层里点外面（遮罩）也是关掉
        compose.onNodeWithTag("chat-attach").performClick()
        page.set { it.copy(attach = AttachState()) }
        compose.onNodeWithContentDescription("Close sheet").performTouchInput { click(Offset(4f, 4f)) }
        compose.runOnIdle { assertEquals("closeAttach", page.got.last()) }
    }
}
