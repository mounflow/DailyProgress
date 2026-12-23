package com.dailyprogress.app.ui.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.ai.model.ContextItem
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.ChatMessage
import com.dailyprogress.app.domain.model.MessageRole
import com.dailyprogress.app.domain.model.MessageStatus
import com.dailyprogress.app.domain.usecase.ai.AttachmentLabels
import com.dailyprogress.app.model.Attachment
import com.dailyprogress.app.ui.components.AppBottomSheet
import com.dailyprogress.app.ui.components.ListRow
import com.dailyprogress.app.ui.components.AppIcons
import com.dailyprogress.app.ui.components.AppTopBar
import com.dailyprogress.app.ui.components.ConfirmDialog
import com.dailyprogress.app.ui.components.ControlledTextField
import com.dailyprogress.app.ui.components.FormRow
import com.dailyprogress.app.ui.components.FormTextField
import com.dailyprogress.app.ui.components.GreyTag
import com.dailyprogress.app.ui.components.MiniTag
import com.dailyprogress.app.ui.components.PillButton
import com.dailyprogress.app.ui.components.PillKind
import com.dailyprogress.app.ui.components.RoundIconButton
import com.dailyprogress.app.ui.components.TextAction
import com.dailyprogress.app.ui.components.MarkdownText
import com.dailyprogress.app.ui.components.ChipButton
import com.dailyprogress.app.ui.components.ChipText
import com.dailyprogress.app.ui.theme.appColors
import java.time.LocalDate

/** 对话页要做的事。界面只调这些，测试里把它们记下来 */
data class ChatActions(
    val onBack: () -> Unit = {},
    val onOpenHistory: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onSubtitle: () -> Unit = {},                 // 顶栏第二行：附带清单
    val onMenu: () -> Unit = {},
    val onNewConversation: () -> Unit = {},
    val onRequestDelete: () -> Unit = {},
    val onCopy: (ChatMessage) -> Unit = {},
    val onRequestSave: (ChatMessage) -> Unit = {},
    val onRegenerate: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onInputChange: (String) -> Unit = {},
    val onSend: () -> Unit = {},
    val onAttach: () -> Unit = {},
    val onRemovePending: (Int) -> Unit = {},
    val onCloseAttach: () -> Unit = {},
    val onToggleStats: (ContextItem) -> Unit = {},
    val onSearch: (String) -> Unit = {},
    val onToggleEntry: (Long) -> Unit = {},
    val onDoneAttach: () -> Unit = {},
    val onCloseManifest: () -> Unit = {},
    val onCancelDelete: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onSaveTitleChange: (String) -> Unit = {},
    val onSaveType: (ArtifactType) -> Unit = {},
    val onCancelSave: () -> Unit = {},
    val onConfirmSave: () -> Unit = {},
    val onDismissMenu: () -> Unit = {},
    val onAllowModification: () -> Unit = {},
    val onDeclineModification: () -> Unit = {},
)

@Composable
fun ChatScreen(viewModel: ChatViewModel, onBack: () -> Unit, onOpenHistory: () -> Unit, onOpenSettings: () -> Unit, onDone: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onDone() }
    // 复制走系统的剪贴板；复制的是回复的原文（Markdown 的标记还在）
    val context = LocalContext.current
    ChatContent(
        state,
        ChatActions(
            onBack = onBack,
            onOpenHistory = onOpenHistory,
            onOpenSettings = onOpenSettings,
            onMenu = viewModel::openMenu,
            onDismissMenu = viewModel::closeMenu,
            onNewConversation = viewModel::newConversation,
            onRequestDelete = viewModel::requestDelete,
            onCancelDelete = viewModel::cancelDelete,
            onDelete = viewModel::delete,
            onCopy = { message ->
                (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("AI 回复", message.content))
                viewModel.copied(message.id)
            },
            onRequestSave = viewModel::requestSave,
            onRegenerate = viewModel::regenerate,
            onRetry = viewModel::retry,
            onInputChange = viewModel::onInputChange,
            onSend = viewModel::send,
            onAllowModification = viewModel::allowModification,
            onDeclineModification = viewModel::declineModification,
            onAttach = viewModel::openAttach,
            onRemovePending = viewModel::removePending,
            onCloseAttach = viewModel::closeAttach,
            onToggleStats = viewModel::toggleStats,
            onSearch = viewModel::onSearch,
            onToggleEntry = viewModel::toggleEntry,
            onDoneAttach = viewModel::doneAttach,
            onSubtitle = viewModel::openManifest,
            onCloseManifest = viewModel::closeManifest,
            onSaveTitleChange = viewModel::onSaveTitleChange,
            onSaveType = viewModel::onSaveType,
            onCancelSave = viewModel::cancelSave,
            onConfirmSave = viewModel::confirmSave,
        ),
    )
}

/**
 * AI 对话页（设计 4.6）：顶栏两行（名字、附带了几条记录）加历史和菜单；消息从下往上排，新的在最下面；
 * 最下面是附带、输入框、发送键。对话没了、删掉了由 [ChatViewModel] 把页面关掉
 */
@Composable
fun ChatContent(state: ChatUiState, actions: ChatActions) {
    // “今天的执行统计”要看今天是哪天
    val today = remember { LocalDate.now() }
    val shown = !state.loading
    // 长按一条 AI 回复弹出来的操作（复制 / 保存为成果）
    var replyActionsFor by remember { mutableStateOf<ChatMessage?>(null) }
    Scaffold(
        modifier = Modifier.testTag("page-chat"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(
                title = state.title, onBack = actions.onBack, titleTag = "chat-title",
                subtitle = "附带 ${state.attachedCount} 条记录".takeIf { shown && state.attachedCount > 0 },
                onSubtitle = actions.onSubtitle,
                actions = {
                    RoundIconButton(AppIcons.History, "历史", actions.onOpenHistory, Modifier.testTag("chat-history"))
                    Spacer(Modifier.width(8.dp))
                    Box {
                        RoundIconButton(Icons.Filled.MoreVert, "菜单", actions.onMenu, Modifier.testTag("chat-menu"))
                        DropdownMenu(expanded = state.menu, onDismissRequest = actions.onDismissMenu) {
                            DropdownMenuItem(text = { Text("新对话") }, onClick = actions.onNewConversation, modifier = Modifier.testTag("chat-menu-new"))
                            DropdownMenuItem(text = { Text("删除对话") }, onClick = actions.onRequestDelete, modifier = Modifier.testTag("chat-menu-delete"))
                        }
                    }
                },
            )
        },
        bottomBar = { if (shown) Composer(state, actions, today) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) { if (shown) Messages(state, actions, today) { replyActionsFor = it } }
    }
    if (state.confirmDelete) {
        ConfirmDialog("删除对话？", "删除后不能恢复。", "删除", onConfirm = actions.onDelete, onDismiss = actions.onCancelDelete, destructive = true)
    }
    state.save?.let { ask -> SaveSheet(ask, actions) }
    state.attach?.let { sheet ->
        AttachSheet(
            sheet,
            AttachActions(
                onClose = actions.onCloseAttach, onToggleStats = actions.onToggleStats, onSearch = actions.onSearch,
                onToggleEntry = actions.onToggleEntry, onDone = actions.onDoneAttach,
            ),
            today,
        )
    }
    if (state.manifestOpen) ManifestSheet(state.manifest, actions.onCloseManifest)
    replyActionsFor?.let { message ->
        val whole = message.status == MessageStatus.OK
        AppBottomSheet("这条回复", onDismiss = { replyActionsFor = null }, titleTag = "chat-reply-actions-title") {
            ListRow(title = "复制", modifier = Modifier.testTag("chat-reply-copy"), onClick = {
                replyActionsFor = null
                actions.onCopy(message)
            })
            // 半截的回复不留作成果（想留先复制，或者重新生成）
            if (state.canSave && whole) {
                ListRow(title = "保存为成果", modifier = Modifier.testTag("chat-reply-save"), onClick = {
                    replyActionsFor = null
                    actions.onRequestSave(message)
                })
            }
        }
    }
    state.pendingConfirm?.let { description ->
        ConfirmDialog(
            title = "允许 AI 修改数据？",
            text = description,
            confirmLabel = "允许",
            onConfirm = actions.onAllowModification,
            onDismiss = actions.onDeclineModification,
            dismissLabel = "不允许",
            tag = "chat-confirm-write",
            confirmTag = "chat-allow-write",
            dismissTag = "chat-decline-write",
        )
    }
}

/**
 * 消息。页面停在最底下的时候（一开始就是），新来的消息、正在长的字、弹出来的键盘都把页面带着停在底下；
 * 往上翻过以后就不再带，翻回最底下才恢复
 */
@Composable
private fun Messages(state: ChatUiState, actions: ChatActions, today: LocalDate, onReplyActions: (ChatMessage) -> Unit) {
    val listState = rememberLazyListState()
    var following by remember { mutableStateOf(true) }
    val connection = remember(listState) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val info = listState.layoutInfo
                val last = info.visibleItemsInfo.lastOrNull()
                val atEnd = last != null && last.index == info.totalItemsCount - 1 && last.offset + last.size <= info.viewportEndOffset + 1
                if (atEnd) following = true else if (consumed.y > 0) following = false
                return Offset.Zero
            }
        }
    }
    val viewport by remember { derivedStateOf { listState.layoutInfo.viewportEndOffset } }
    val typing = state.generating && state.streaming.isEmpty()
    LaunchedEffect(following, state.messages.size, typing, state.streaming, state.error?.text, state.regenerate, state.aiConfigured, viewport) {
        if (following) listState.stickToBottom()
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().nestedScroll(connection).testTag("chat-list"),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        items(state.messages, key = { it.id }) { message ->
            if (message.role == MessageRole.USER) {
                UserMessage(message, state.added[message.id].orEmpty(), today)
            } else {
                AiMessage(message, onLongClick = { onReplyActions(message) })
            }
        }
        if (state.generating) {
            item(key = "streaming") {
                if (typing) TypingBubble() else AiBubble(state.streaming, "chat-streaming", "chat-streaming-text")
            }
        }
        state.error?.let { error -> item(key = "error") { ErrorLine(error, actions) } }
        if (state.regenerate) item(key = "regenerate") { TextAction("重新生成", actions.onRegenerate, Modifier.testTag("chat-regenerate")) }
        if (!state.aiConfigured && state.error == null) item(key = "unconfigured") { Unconfigured(actions) }
    }
}

/** 滚到最底下。最后一条比屏幕还高（一条很长的回复）时 scrollToItem 停在它的顶上，所以再往下滚一段 */
private suspend fun LazyListState.stickToBottom() {
    val last = layoutInfo.totalItemsCount - 1
    if (last < 0) return
    scrollToItem(last)
    scrollBy(1_000_000f)
}

/** AI 的话：左边的白气泡；长按弹出“复制”“保存为成果”；“生成中断”的在气泡下面有个灰标签 */
@Composable
private fun AiMessage(message: ChatMessage, onLongClick: () -> Unit) {
    val whole = message.status == MessageStatus.OK
    Column(Modifier.fillMaxWidth()) {
        AiBubble(message.content, "chat-ai-${message.id}", "chat-ai-text-${message.id}", onLongClick)
        if (!whole) {
            Spacer(Modifier.height(5.dp))
            GreyTag("生成中断", Modifier.testTag("chat-interrupted-${message.id}"))
        }
    }
}

private val AiBubbleShape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp)
private val UserBubbleShape = RoundedCornerShape(18.dp, 18.dp, 6.dp, 18.dp)

/** 白色的圆角气泡，左下角收小。宽是整行的九成（样式图里是固定宽度），字用 Markdown */
@Composable
private fun AiBubble(text: String, tag: String, textTag: String, onLongClick: (() -> Unit)? = null) {
    Box(
        Modifier.fillMaxWidth(AI_BUBBLE_WIDTH).shadow(1.dp, AiBubbleShape).clip(AiBubbleShape).background(MaterialTheme.appColors.card)
            .then(if (onLongClick != null) Modifier.combinedClickable(onClick = {}, onLongClick = onLongClick, onLongClickLabel = "回复操作") else Modifier)
            .testTag(tag).padding(horizontal = 13.dp, vertical = 11.dp),
    ) {
        MarkdownText(text, Modifier.testTag(textTag), dense = true)
    }
}

private const val AI_BUBBLE_WIDTH = 0.9f

/** 正在等第一个字：三个点 */
@Composable
private fun TypingBubble() {
    Row(
        Modifier.shadow(1.dp, AiBubbleShape).clip(AiBubbleShape).background(MaterialTheme.appColors.card).testTag("chat-typing")
            .semantics { contentDescription = "AI 正在回复" }.padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(3) { Box(Modifier.size(7.dp).clip(CircleShape).background(MaterialTheme.appColors.muted)) }
    }
}

/** 用户的话：右边浅绿的气泡、粗体；这一轮新附带的资料在气泡上面一排小标签 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UserMessage(message: ChatMessage, added: List<Attachment>, today: LocalDate) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        if (added.isNotEmpty()) {
            FlowRow(
                Modifier.fillMaxWidth().testTag("chat-user-tags-${message.id}"),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) { added.forEach { MiniTag(AttachmentLabels.tag(it, today)) } }
            Spacer(Modifier.height(5.dp))
        }
        SelectionContainer {
            Box(
                Modifier.widthIn(max = USER_BUBBLE_WIDTH).clip(UserBubbleShape).background(MaterialTheme.appColors.tint)
                    .testTag("chat-user-${message.id}").padding(horizontal = 13.dp, vertical = 11.dp),
            ) {
                Text(message.content, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.W700), color = MaterialTheme.appColors.onTint)
            }
        }
    }
}

private val USER_BUBBLE_WIDTH = 272.dp

/** 回复出错：一行红字，后面是“重试”，或者“去设置” */
@Composable
private fun ErrorLine(error: ChatError, actions: ChatActions) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            error.text,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.W500),
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f, fill = false).testTag("chat-error"),
        )
        if (error.retry) TextAction("重试", actions.onRetry, Modifier.testTag("chat-retry"))
        if (error.settings) TextAction("去设置", actions.onOpenSettings, Modifier.testTag("chat-settings"))
    }
}

/** 还没有配置 AI：先说一声，免得打了字才知道 */
@Composable
private fun Unconfigured(actions: ChatActions) {
    Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("还没有配置 AI 服务", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextAction("去设置", actions.onOpenSettings, Modifier.testTag("chat-settings"))
    }
}

/** 底部：待发的附带、提示、一行（附带、输入框、发送键）。白底、上面两个角是圆的，让出键盘和系统导航栏 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Composer(state: ChatUiState, actions: ChatActions, today: LocalDate) {
    val top = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    val canSend = state.input.isNotBlank() && !state.generating
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().imePadding().shadow(2.dp, top).clip(top).background(MaterialTheme.appColors.card)
            // 有待发的附带时上面不留空：小标签自己上下各带了 10dp 的能点范围
            .testTag("chat-composer").padding(start = 12.dp, end = 12.dp, top = if (state.pending.isEmpty()) 9.dp else 0.dp, bottom = 14.dp),
    ) {
        if (state.pending.isNotEmpty()) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                state.pending.forEachIndexed { index, item ->
                    PendingTag(AttachmentLabels.tag(item, today), index) { actions.onRemovePending(index) }
                }
            }
        }
        if (state.flash != null) {
            Text(
                state.flash, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp, bottom = 2.dp).testTag("chat-flash"),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            AttachButton(actions.onAttach)
            Spacer(Modifier.width(6.dp))
            // 画出来是 40dp 高的胶囊；输入框自己的触摸区会被撑到 48dp（上下各多 4dp），不用另外套一层
            ControlledTextField(
                value = state.input,
                onValueChange = actions.onInputChange,
                modifier = Modifier.weight(1f).requiredHeight(40.dp).clip(CircleShape).background(MaterialTheme.appColors.chip).testTag("chat-input"),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (canSend) actions.onSend() }),
                decorationBox = { innerTextField ->
                    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                        if (state.input.isEmpty()) {
                            Text(INPUT_PLACEHOLDER, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.appColors.muted, maxLines = 1)
                        }
                        innerTextField()
                    }
                },
            )
            Spacer(Modifier.width(6.dp))
            SendButton(canSend, actions.onSend)
        }
    }
}

private const val INPUT_PLACEHOLDER = "继续问，或者换个话题"

/** “附带”：回形针加字 */
@Composable
private fun AttachButton(onClick: () -> Unit) {
    val colour = MaterialTheme.appColors.onTint
    Row(
        Modifier.clip(CircleShape).clickable(onClick = onClick).minimumInteractiveComponentSize().testTag("chat-attach").padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Attach, contentDescription = null, tint = colour, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(2.dp))
        Text("附带", style = MaterialTheme.typography.labelLarge, color = colour)
    }
}

/** 发送键：能点的范围是 48dp，画出来的圆是当中 40dp。不能发的时候淡下去 */
@Composable
private fun SendButton(enabled: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.clip(CircleShape).clickable(enabled = enabled, onClick = onClick).minimumInteractiveComponentSize().testTag("chat-send"),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(40.dp).alpha(if (enabled) 1f else 0.4f).background(scheme.primary, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "发送", tint = scheme.onPrimary, modifier = Modifier.size(28.dp))
        }
    }
}

/**
 * 待发的一个附带：浅绿的小标签，末尾一个叉。点标签就是去掉它。
 * 能点的范围放在“至少 48dp”的外面：标签看着只有 28dp 高，上下各多出来的 10dp 也点得到
 */
@Composable
private fun PendingTag(label: String, index: Int, onRemove: () -> Unit) {
    val app = MaterialTheme.appColors
    Row(
        Modifier.clip(CircleShape).clickable(onClick = onRemove).minimumInteractiveComponentSize()
            .testTag("chat-pending-remove-$index").semantics { contentDescription = "不再附带$label" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.height(28.dp).background(app.tint, CircleShape).testTag("chat-pending-$index").padding(start = 9.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.W600), color = app.onTint,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp),
            )
            Spacer(Modifier.width(2.dp))
            Icon(Icons.Filled.Close, contentDescription = null, tint = app.onTint, modifier = Modifier.size(14.dp))
        }
    }
}

/** “保存为成果”的问话：标题、八种类型、取消和保存 */
@Composable
private fun SaveSheet(ask: ChatSave, actions: ChatActions) {
    AppBottomSheet("保存为成果", onDismiss = actions.onCancelSave) {
        FormRow("标题") {
            FormTextField(ask.title, actions.onSaveTitleChange, Modifier.testTag("chat-save-title"), placeholder = "给这份成果起个名字")
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ArtifactType.entries.forEach { type ->
                ChipButton(selected = type == ask.type, onClick = { actions.onSaveType(type) }, modifier = Modifier.testTag("chat-save-type-${type.name}")) {
                    ChipText(type.label, on = type == ask.type)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton("取消", actions.onCancelSave, Modifier.weight(1f))
            PillButton("保存", actions.onConfirmSave, Modifier.weight(1f).testTag("chat-save-confirm"), kind = PillKind.SOLID, enabled = ask.title.isNotBlank())
        }
    }
}
