package com.dailyprogress.app.ui.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyprogress.app.ai.model.AiErrorKind
import com.dailyprogress.app.ai.model.AiEvent
import com.dailyprogress.app.ai.model.AiException
import com.dailyprogress.app.ai.model.AiMode
import com.dailyprogress.app.ai.model.ContextItem
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.model.ChatMessage
import com.dailyprogress.app.domain.model.Conversation
import com.dailyprogress.app.domain.model.ConversationDetail
import com.dailyprogress.app.domain.model.ConversationKind
import com.dailyprogress.app.domain.model.MessageRole
import com.dailyprogress.app.domain.model.MessageStatus
import com.dailyprogress.app.domain.repository.AiAvailability
import com.dailyprogress.app.domain.usecase.ai.ChatUseCases
import com.dailyprogress.app.domain.usecase.ai.ConversationStart
import com.dailyprogress.app.domain.usecase.ai.ConversationTitles
import com.dailyprogress.app.domain.usecase.ai.PreparedSend
import com.dailyprogress.app.domain.usecase.ai.SaveArtifact
import com.dailyprogress.app.domain.usecase.ai.AttachmentSource
import com.dailyprogress.app.domain.usecase.ai.StartConversation
import com.dailyprogress.app.model.Attachment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate

/** “保存为成果”的问话：哪一条回复、标题、类型 */
data class ChatSave(val message: ChatMessage, val title: String, val type: ArtifactType)

/**
 * 对话页（设计 4.6）。[attachedCount] 只数记录，执行统计不算；[added] 是每条用户消息这一轮新附带的资料；
 * [streaming] 是正在生成的文字；[regenerate] 只在出错行没有的时候才有；[copied] 是刚复制过的那一条（它下面的“复制”写“已复制”）；
 * [done]：页面该关了（对话没了、删掉了）。
 */
data class ChatUiState(
    val conversation: Conversation? = null,
    val title: String = "",
    val attachedCount: Int = 0,
    val messages: List<ChatMessage> = emptyList(),
    val added: Map<Long, List<Attachment>> = emptyMap(),
    val loading: Boolean = true,
    val generating: Boolean = false,
    val streaming: String = "",
    val error: ChatError? = null,
    val regenerate: Boolean = false,
    val canSave: Boolean = false,
    val organizeType: ArtifactType? = null,
    val input: String = "",
    val pending: List<ContextItem> = emptyList(),            // 待发的附带，随下一条消息发出
    val attach: AttachState? = null,                         // “附带”的弹层开着
    val manifestOpen: Boolean = false,                       // 附带清单开着
    val manifest: List<Attachment> = emptyList(),            // 附带清单：这次对话附带过的全部资料
    val save: ChatSave? = null,
    val menu: Boolean = false,
    val confirmDelete: Boolean = false,
    val flash: String? = null,                             // “已保存为成果”，两秒后收起
    val copied: Long? = null,                              // 刚复制的回复
    val aiConfigured: Boolean = true,
    /** AI 请求修改数据时的说明，不为空就弹确认框 */
    val pendingConfirm: String? = null,
    val done: Boolean = false,
)

class ChatViewModel(
    private val conversationId: Long?,        // 打开已有的对话
    private val start: ConversationStart?,    // 从入口进来：按 PRD 7.2 的表找到或新建。两个只有一个不是 null
    private val chats: ChatUseCases,
    private val openings: StartConversation,
    private val saver: SaveArtifact,
    private val sources: AttachmentSource,
    availability: AiAvailability,
    private val clock: Clock,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState

    /** 这个对话最近读到的样子；换对话时清掉 */
    private var detail: ConversationDetail? = null
    private var watching: Job? = null
    private var generating: Job? = null

    /** 同步的“正在发 / 正在重新生成”的闸门：generating 要等准备请求的 IO 做完才点亮，连点两下会漏进去两次 */
    private var sending = false

    /** 同步的“正在存为成果”的闸门：连点两下存会存出两份 */
    private var saving = false

    /** 正在等用户回答的“允许 AI 修改数据吗” */
    private var confirmAnswer: CompletableDeferred<Boolean>? = null

    /** 正在替换的那条半截回复：重新生成的时候先不让它显示，新的来了才换上 */
    private var replacing: Long? = null
    private var flashJob: Job? = null
    private var copiedJob: Job? = null

    /** “附带”弹层里的搜索词（停笔 200 毫秒再搜） */
    private val attachSearch = MutableStateFlow("")
    private var searchJob: Job? = null

    init {
        require((conversationId == null) != (start == null)) { "打开已有的对话和从入口进来，只能有一种" }
        viewModelScope.launch {
            availability.configured().collect { configured -> _uiState.update { it.copy(aiConfigured = configured) } }
        }
        viewModelScope.launch {
            if (start != null) enter(start, fresh = false) else watch(requireNotNull(conversationId))
        }
    }

    fun onInputChange(text: String) = _uiState.update { it.copy(input = text) }

    /** 发输入框里的话。空白不发 */
    fun send() {
        if (_uiState.value.generating || sending) return
        val text = _uiState.value.input
        if (text.isBlank()) return
        val id = detail?.conversation?.id ?: return
        // 待发的附带随这条消息发出
        deliver(id, text, _uiState.value.pending)
    }

    /** 出错行后面的“重试”：和“重新生成”是同一件事 */
    fun retry() = regenerate()

    /**
     * 最后一条是“生成中断”的回复：换掉它；最后一条是用户的话（生成时应用被关掉了）：新加一条。
     * 两种都不重复写用户的话
     */
    fun regenerate() {
        if (_uiState.value.loading || _uiState.value.generating || sending) return
        val id = detail?.conversation?.id ?: return
        val messages = detail?.messages.orEmpty()
        val last = messages.lastOrNull() ?: return
        val cut = last.role == MessageRole.ASSISTANT && last.status == MessageStatus.INTERRUPTED
        val asked = if (cut) messages.lastOrNull { it.role == MessageRole.USER } else last
        if (asked == null || asked.role != MessageRole.USER) return
        sending = true
        generating = viewModelScope.launch {
            try {
                val send = try {
                    chats.prepareResend(id, asked.id)
                } catch (e: AiException) {
                    failed(e)
                    return@launch
                } catch (_: IllegalStateException) {
                    // 这次对话已经不在了
                    close()
                    return@launch
                } catch (_: IllegalArgumentException) {
                    // 那条用户的话已经不在了
                    close()
                    return@launch
                }
                begin(replace = if (cut) last.id else null)
                reply(send, replace = if (cut) last.id else null)
            } finally {
                sending = false
            }
        }
    }

    /** 菜单里的“新对话”：同一类、同一条记录（或同一天、同一周）的新对话，并照规则自动发第一句 */
    fun newConversation() {
        val conversation = detail?.conversation ?: return
        _uiState.update { it.copy(menu = false) }
        // 正在生成的留在原来那个对话里（已经写出来的字标“生成中断”）
        dropConfirm()
        generating?.cancel()
        viewModelScope.launch { enter(openings.startAgain(conversation), fresh = true) }
    }

    /** 确认框里的“允许”：AI 这次修改真的执行 */
    fun allowModification() {
        confirmAnswer?.complete(true)
    }

    /** 确认框里的“不允许”（或点外面关掉）：AI 这次修改不执行 */
    fun declineModification() {
        confirmAnswer?.complete(false)
    }

    fun openMenu() = _uiState.update { it.copy(menu = true) }
    fun closeMenu() = _uiState.update { it.copy(menu = false) }

    fun requestDelete() = _uiState.update { it.copy(menu = false, confirmDelete = true) }
    fun cancelDelete() = _uiState.update { it.copy(confirmDelete = false) }

    fun delete() {
        val id = detail?.conversation?.id ?: return
        if (!_uiState.value.confirmDelete) return
        _uiState.update { it.copy(confirmDelete = false) }
        // 正在生成的连接先断掉：不会再往已经删掉的对话里写字
        dropConfirm()
        generating?.cancel()
        viewModelScope.launch {
            chats.delete(id)
            close()
        }
    }

    /** 问标题和类型；默认值是 SaveArtifact 给的 */
    fun requestSave(message: ChatMessage) {
        val conversation = detail?.conversation ?: return
        _uiState.update {
            it.copy(save = ChatSave(message, saver.defaultTitle(message.content).orEmpty(), saver.defaultType(conversation, ChatUseCases.organizeTypeOf(detail!!))))
        }
    }

    fun onSaveTitleChange(text: String) = _uiState.update { it.copy(save = it.save?.copy(title = text)) }
    fun onSaveType(type: ArtifactType) = _uiState.update { it.copy(save = it.save?.copy(type = type)) }
    fun cancelSave() = _uiState.update { it.copy(save = null) }

    /** 标题空白不能存。存好了问话收起来，说一声 */
    fun confirmSave() {
        if (saving) return
        val ask = _uiState.value.save ?: return
        if (ask.title.isBlank()) return
        saving = true
        viewModelScope.launch {
            try {
                try {
                    // 标题首尾的空白由仓库去掉
                    saver.save(ask.message.conversationId, ask.message.id, ask.title, ask.type)
                } catch (_: IllegalArgumentException) {
                    // 对话或者这条消息已经不在了：页面自己会关
                    return@launch
                }
                _uiState.update { it.copy(save = null) }
                flash(SAVED)
            } finally {
                saving = false
            }
        }
    }

    /** 界面复制完调一下：这一条下面的“复制”改成“已复制”，两秒后改回来 */
    fun copied(messageId: Long) {
        _uiState.update { it.copy(copied = messageId) }
        flash(COPIED)
        copiedJob?.cancel()
        copiedJob = viewModelScope.launch {
            delay(FLASH_FOR)
            _uiState.update { it.copy(copied = null) }
        }
    }

    /** 打开“附带”：三样执行统计和搜记录。勾上的进待发的附带；关了弹层它们还在，就是输入框上面的小标签 */
    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    fun openAttach() {
        if (detail == null || _uiState.value.attach != null) return
        attachSearch.value = ""
        _uiState.update { it.copy(attach = attachState(emptyList(), it.pending)) }
        searchJob = viewModelScope.launch {
            attachSearch.debounce { if (it.isEmpty()) 0L else SEARCH_DELAY_MS }
                .flatMapLatest { sources.search(it) }
                .collect { found -> _uiState.update { it.copy(attach = it.attach?.copy(results = found)) } }
        }
    }

    /** 关掉“附带”：勾上的留着 */
    fun closeAttach() {
        searchJob?.cancel()
        searchJob = null
        _uiState.update { it.copy(attach = null) }
    }

    /** 弹层里的“完成”：和 [closeAttach] 一样 */
    fun doneAttach() = closeAttach()

    fun onSearch(text: String) {
        attachSearch.value = text
        _uiState.update { it.copy(attach = it.attach?.copy(query = text)) }
    }

    /** 勾或取消一样执行统计。不是弹层里的三样、或者这次对话已经附带过那一天、那一段的，点了没反应 */
    fun toggleStats(item: ContextItem) {
        val sheet = _uiState.value.attach ?: return
        val key = ChatUseCases.itemKey(item)
        if (sheet.options.none { ChatUseCases.itemKey(it.item) == key } || key in attachedKeys()) return
        toggle(item, key)
    }

    /** 勾或取消一条记录。对话里已经附带过的、记录满了以后没勾上的，点了没反应 */
    fun toggleEntry(id: Long) {
        val sheet = _uiState.value.attach ?: return
        if (id in sheet.attachedEntries) return
        val pending = _uiState.value.pending
        val at = pending.indexOfFirst { it is ContextItem.Entry && it.id == id }
        if (at >= 0) {
            setPending(pending.filterIndexed { index, _ -> index != at })
            return
        }
        if (!sheet.full) sheet.results.firstOrNull { it.id == id }?.let { val item = sources.itemOf(it); toggle(item, ChatUseCases.itemKey(item)) }
    }

    /** 去掉一个待发的附带（输入框上面小标签的叉） */
    fun removePending(index: Int) {
        setPending(_uiState.value.pending.filterIndexed { i, _ -> i != index })
    }

    private fun toggle(item: ContextItem, key: String) {
        val pending = _uiState.value.pending
        val has = pending.any { ChatUseCases.itemKey(it) == key }
        setPending(if (has) pending.filter { ChatUseCases.itemKey(it) != key } else pending + item)
    }

    private fun setPending(pending: List<ContextItem>) {
        _uiState.update { it.copy(pending = pending, attach = it.attach?.let { sheet -> attachState(sheet.results, pending) }) }
    }

    /** 这次对话附带过的全部资料：按第一次出现的先后，重复的只留一份 */
    private fun attached(): List<Attachment> {
        val seen = HashSet<String>()
        return detail?.messages.orEmpty().flatMap { it.attachments }.filter { seen.add(ChatUseCases.attachmentKey(it)) }
    }

    private fun attachedKeys(): Set<String> = attached().map(ChatUseCases::attachmentKey).toSet()

    /** 弹层该显示的样子：三样统计勾没勾、附带过没有；记录满没满（待发的加上已经附带的） */
    private fun attachState(results: List<WorkspaceEntry>, pending: List<ContextItem>): AttachState {
        val attached = attached()
        val attachedKeys = attached.map(ChatUseCases::attachmentKey).toSet()
        val pickedKeys = pending.map(ChatUseCases::itemKey).toSet()
        val attachedEntries = attached.filter { it.type == ENTRY }.mapNotNull { it.id }.toSet()
        val today = LocalDate.now(clock)
        val stats = listOf(
            ContextItem.DayStats(today, emptyList()) to "今天的执行统计",
            ContextItem.PeriodStats(today.with(DayOfWeek.MONDAY), today, emptyList()) to "本周的执行统计",
            ContextItem.PeriodStats(today.withDayOfMonth(1), today, emptyList()) to "本月的执行统计",
        )
        val pendingEntries = pending.filterIsInstance<ContextItem.Entry>().map { it.id }
        return AttachState(
            options = stats.map { (item, label) ->
                val key = ChatUseCases.itemKey(item)
                StatsOption(item, label, picked = key in pickedKeys, attached = key in attachedKeys)
            },
            query = attachSearch.value,
            results = results,
            pending = pending,
            attachedEntries = attachedEntries,
            full = (attachedEntries + pendingEntries).toSet().size >= ChatUseCases.MAX_ATTACHED_ENTRIES,
        )
    }

    /** 打开附带清单：这次对话附带过的全部资料 */
    fun openManifest() = _uiState.update { it.copy(manifestOpen = true, manifest = attached()) }

    fun closeManifest() = _uiState.update { it.copy(manifestOpen = false) }

    /** 从入口进来：找到或者新建对话；入口带了要自动发的第一句就替用户发出去 */
    private suspend fun enter(start: ConversationStart, fresh: Boolean) {
        val opened = openings.open(start, fresh) ?: run { close(); return }
        watch(opened.conversationId)
        // 等页面把这个对话读出来再发（对话已经不在了的，这时候页面就关了）
        if (_uiState.first { !it.loading || it.done }.done) return
        // first 不为空才是要自动发的：里面已经有消息的对话 StartConversation 给的是 null，所以只发这一次
        val first = opened.first ?: return
        deliver(opened.conversationId, first, opened.entryIds.mapNotNull { sources.entry(it) })
    }

    private fun watch(id: Long) {
        watching?.cancel()
        dropConfirm()
        generating?.cancel()
        sending = false
        searchJob?.cancel()
        searchJob = null
        detail = null
        replacing = null
        // 没发的草稿和待发的附带带到新的对话里去
        _uiState.update {
            ChatUiState(input = it.input, pending = it.pending, aiConfigured = it.aiConfigured, flash = it.flash)
        }
        watching = viewModelScope.launch {
            chats.observe(id).collect { shown -> if (shown == null) close() else show(shown) }
        }
    }

    private fun show(shown: ConversationDetail) {
        detail = shown
        render()
    }

    /** 按这个对话现在的样子和几面小旗子，把界面该显示的重新算一遍 */
    private fun render() {
        val shown = detail ?: return
        val generating = _uiState.value.generating
        // 重新生成的时候，那条半截的回复先让位
        val messages = if (generating) shown.messages.filter { it.id != replacing } else shown.messages
        _uiState.update {
            it.copy(
                conversation = shown.conversation,
                title = ConversationTitles.display(shown.conversation),
                attachedCount = shown.messages.flatMap { message -> message.attachments }.filter { it.type == ENTRY }.mapNotNull { it.id }.distinct().size,
                messages = messages,
                added = addedOf(messages),
                loading = false,
                regenerate = !generating && it.error == null && offersRegenerate(messages),
                canSave = ChatUseCases.modeOf(shown.conversation.kind) in SAVABLE,
                organizeType = ChatUseCases.organizeTypeOf(shown),
                attach = it.attach?.let { sheet -> attachState(sheet.results, it.pending) },
            )
        }
    }

    /** 每条用户消息这一轮新附带的：它的清单减去它前面那条消息的清单（第一条减去空）。没有新的不列 */
    private fun addedOf(messages: List<ChatMessage>): Map<Long, List<Attachment>> = buildMap {
        messages.forEachIndexed { index, message ->
            if (message.role != MessageRole.USER) return@forEachIndexed
            val before = messages.getOrNull(index - 1)?.attachments.orEmpty().map(ChatUseCases::attachmentKey).toSet()
            message.attachments.filter { ChatUseCases.attachmentKey(it) !in before }.takeIf { it.isNotEmpty() }?.let { put(message.id, it) }
        }
    }

    /** 最后一条是“生成中断”的回复，或者最后一条是用户的话 */
    private fun offersRegenerate(messages: List<ChatMessage>): Boolean {
        val last = messages.lastOrNull() ?: return false
        return last.role == MessageRole.USER || (last.role == MessageRole.ASSISTANT && last.status == MessageStatus.INTERRUPTED)
    }

    /** 用户的话先写进对话，再准备请求（调用的时候页面已经读出来了）。正在生成的时候不发；没配置好 AI 时什么都不写 */
    private fun deliver(id: Long, text: String, added: List<ContextItem> = emptyList()) {
        if (_uiState.value.generating || sending) return
        sending = true
        generating = viewModelScope.launch {
            try {
                val send = try {
                    chats.prepareSend(id, text, added)
                } catch (e: AiException) {
                    failed(e)
                    return@launch
                } catch (e: IllegalStateException) {
                    // 这次对话已经不在了
                    close()
                    return@launch
                }
                // 用户的话写下去了，待发的附带跟着走了
                _uiState.update { it.copy(input = "", pending = emptyList()) }
                begin(replace = null)
                reply(send, replace = null)
            } finally {
                sending = false
            }
        }
    }

    /** 没配置好：什么都不写，输入框和待发的附带都留着，只在下面说出是怎么回事 */
    private fun failed(e: AiException) {
        _uiState.update { it.copy(error = AiErrorText.of(e.kind)) }
        render()
    }

    /** 开始生成：出错行收起来。换掉那条半截的回复时，它先让位 */
    private fun begin(replace: Long?) {
        replacing = replace
        _uiState.update { it.copy(error = null, generating = true, streaming = "") }
        render()
    }

    /** 把流出来的字收集起来，收完写进对话。[replace] 不为空是换掉那条半截的回复 */
    private suspend fun reply(send: PreparedSend, replace: Long?) {
        val text = StringBuilder()
        var failure: AiErrorKind? = null
        try {
            chats.stream(send) { description -> askConfirm(description) }.collect { event ->
                when (event) {
                    is AiEvent.Delta -> text.append(event.text).also { _uiState.update { state -> state.copy(streaming = text.toString()) } }
                    is AiEvent.Failed -> failure = event.error.kind
                    is AiEvent.ResetText -> {
                        text.setLength(0)
                        _uiState.update { state -> state.copy(streaming = "") }
                    }
                    else -> Unit
                }
            }
        } catch (e: CancellationException) {
            // 离开页面（协程被取消）：已经写出来的字留下、标“生成中断”；一个字都没有的不写
            if (text.isNotEmpty()) {
                withContext(NonCancellable) {
                    try {
                        chats.finishReply(send, text.toString(), MessageStatus.INTERRUPTED, replace)
                    } catch (_: Exception) {
                        // 写不进去也只是少了这半截，别把取消本身盖掉
                    }
                }
            }
            throw e
        } catch (e: AiException) {
            failure = e.kind
        }
        val content = text.toString()
        val error = when {
            failure == null -> if (finish(send, content, MessageStatus.OK, replace)) null else return
            // 已经有字的留着，标“生成中断”；一个字都没有的不写
            content.isNotEmpty() -> {
                if (!finish(send, content, MessageStatus.INTERRUPTED, replace)) return
                failure
            }
            else -> failure
        }
        _uiState.update { it.copy(generating = false, streaming = "", error = error?.let(AiErrorText::of)) }
        render()
    }

    /** 把回复写回对话。写不进去（对话在这期间在别处被删掉了）就收起这一页，不让数据库的错冒出去 */
    private suspend fun finish(send: PreparedSend, content: String, status: MessageStatus, replace: Long?): Boolean = try {
        chats.finishReply(send, content, status, replace)
        true
    } catch (_: Exception) {
        _uiState.update { it.copy(generating = false, streaming = "") }
        close()
        false
    }

    /** 问用户能不能让 AI 修改数据；等回答期间确认框开着。取消或离开页面都算不允许 */
    private suspend fun askConfirm(description: String): Boolean {
        dropConfirm()
        val answer = CompletableDeferred<Boolean>()
        confirmAnswer = answer
        _uiState.update { it.copy(pendingConfirm = description) }
        return try {
            answer.await()
        } finally {
            if (confirmAnswer === answer) confirmAnswer = null
            _uiState.update { it.copy(pendingConfirm = null) }
        }
    }

    private fun dropConfirm() {
        confirmAnswer?.complete(false)
        confirmAnswer = null
        if (_uiState.value.pendingConfirm != null) _uiState.update { it.copy(pendingConfirm = null) }
    }

    private fun flash(text: String) {
        flashJob?.cancel()
        _uiState.update { it.copy(flash = text) }
        flashJob = viewModelScope.launch {
            delay(FLASH_FOR)
            _uiState.update { it.copy(flash = null) }
        }
    }

    private fun close() {
        _uiState.update { it.copy(done = true) }
    }

    private companion object {
        const val ENTRY = "entry"
        const val SEARCH_DELAY_MS = 200L
        const val SAVED = "已保存为成果"
        const val COPIED = "已复制"
        val FLASH_FOR = java.time.Duration.ofSeconds(2).toMillis()
        val SAVABLE = setOf(AiMode.DISCUSS, AiMode.ORGANIZE, AiMode.DAILY_REVIEW, AiMode.WEEKLY_REVIEW, AiMode.COACH)
    }
}
