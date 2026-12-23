package com.dailyprogress.app.domain.usecase.ai

import com.dailyprogress.app.ai.AiService
import com.dailyprogress.app.ai.context.ContextBuilder
import com.dailyprogress.app.ai.model.AiErrorKind
import com.dailyprogress.app.ai.model.AiEvent
import com.dailyprogress.app.ai.model.AiException
import com.dailyprogress.app.ai.model.AiMode
import com.dailyprogress.app.ai.model.AiRequest
import com.dailyprogress.app.ai.model.ChatTurn
import com.dailyprogress.app.ai.model.ContextItem
import com.dailyprogress.app.ai.model.ProviderConfig
import com.dailyprogress.app.ai.model.TurnRole
import com.dailyprogress.app.ai.prompt.PromptManager
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.ChatMessage
import com.dailyprogress.app.domain.model.ConversationDetail
import com.dailyprogress.app.domain.model.ConversationKind
import com.dailyprogress.app.domain.model.MessageRole
import com.dailyprogress.app.domain.model.MessageStatus
import com.dailyprogress.app.domain.repository.AiConfigRepository
import com.dailyprogress.app.domain.repository.ConversationRepository
import com.dailyprogress.app.model.Attachment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.LocalDate

/** 一次要发的请求：准备好了，用户的话已经写进对话 */
data class PreparedSend(
    val conversationId: Long,
    val userMessageId: Long,
    val request: AiRequest,
    val config: ProviderConfig,
    val manifest: List<Attachment>,
)

/**
 * 对话的流程（设计 6.2、6.5）：准备请求、发出去、把回复存下来。
 * 每次请求用的明文配置解密以后只放在 [PreparedSend] 里，用完即弃。
 */
class ChatUseCases(
    private val conversations: ConversationRepository,
    private val config: AiConfigRepository,
    private val sources: AttachmentSource,
    private val ai: AiService,
    private val clock: Clock,
    private val data: DataEngine,
) {
    /** 没配置好 AI 抛 AiException(NOT_CONFIGURED)，这时什么都不写。配置好了就先把用户的话写进去，再准备请求 */
    suspend fun prepareSend(conversationId: Long, userText: String, added: List<ContextItem>): PreparedSend {
        val ready = ready()
        val detail = detail(conversationId)
        // 从入口进来就该带着自己的资料：自动开口的那句没发出去时（比如当时还没配置好），第一句是用户自己写的，也带上。
        // 讨论、整理带记录；复盘带那一天或那一周的执行统计（周复盘带着上一周期的总体完成率）；教练什么都不带
        val own: List<ContextItem> = if (detail.messages.isEmpty()) {
            val c = detail.conversation
            when (c.kind) {
                ConversationKind.DAILY_REVIEW -> listOfNotNull(c.refDate?.let { sources.dayStats(it) })
                ConversationKind.WEEKLY_REVIEW -> listOfNotNull(c.refDate?.let { sources.periodStats(it, it.plusDays(6)) })
                else -> listOfNotNull(c.entryId?.let { sources.entry(it) })
            }
        } else emptyList()
        val plan = plan(detail.messages.lastOrNull()?.attachments.orEmpty(), added + own)
        val userMessageId = conversations.append(
            ChatMessage(conversationId = conversationId, role = MessageRole.USER, content = userText, attachments = plan.manifest, createdAt = clock.instant()),
        )
        return PreparedSend(conversationId, userMessageId, request(detail, detail.messages, userText, plan.sent, data.overview()), ready, plan.manifest)
    }

    /** 重新生成：不重复写用户的话，用那条消息附带的资料按现在的内容再请求一次 */
    suspend fun prepareResend(conversationId: Long, userMessageId: Long): PreparedSend {
        val ready = ready()
        val detail = detail(conversationId)
        val at = detail.messages.indexOfFirst { it.id == userMessageId }.takeIf { it >= 0 } ?: throw IllegalArgumentException("这条消息已经不在了")
        val asked = detail.messages[at]
        val plan = plan(asked.attachments, emptyList())
        return PreparedSend(conversationId, userMessageId, request(detail, detail.messages.take(at), asked.content, plan.sent, data.overview()), ready, plan.manifest)
    }

    /** [confirm] 对 AI 要改数据时的确认：返回 true 才真的改 */
    fun stream(send: PreparedSend, confirm: suspend (String) -> Boolean = { false }): Flow<AiEvent> =
        ai.chatWithTools(send.request, send.config, data.tools) { call -> data.execute(call, confirm) }

    /** 这个对话后来的样子；删掉了是 null */
    fun observe(conversationId: Long): Flow<ConversationDetail?> = conversations.observe(conversationId)

    /** [replaceMessageId] 不为空：替换那条半截的回复（决定 21）；否则新加一条，清单就是这次发的清单 */
    suspend fun finishReply(send: PreparedSend, content: String, status: MessageStatus, replaceMessageId: Long? = null): Long {
        if (replaceMessageId != null) {
            conversations.replaceContent(replaceMessageId, content, status)
            return replaceMessageId
        }
        return conversations.append(
            ChatMessage(conversationId = send.conversationId, role = MessageRole.ASSISTANT, content = content, attachments = send.manifest, status = status, createdAt = clock.instant()),
        )
    }

    suspend fun delete(conversationId: Long) = conversations.delete(conversationId)

    private suspend fun ready(): ProviderConfig = config.requestConfig() ?: throw AiException(AiErrorKind.NOT_CONFIGURED)

    private suspend fun detail(conversationId: Long): ConversationDetail =
        conversations.observe(conversationId).first() ?: throw IllegalStateException("这次对话已经不在了")

    /** 这一轮列在清单里和实际发出去的资料 */
    private class Plan(val sent: List<ContextItem>, val manifest: List<Attachment>)
    private sealed interface Line
    private class Live(val item: ContextItem) : Line
    private class Gone(val attachment: Attachment) : Line

    /**
     * [previous] 是这条对话最后一条消息的清单，[added] 是这一轮新附带的。
     * 资料按现在的内容重新取；清单里有、但记录已经没了或进了回收站的：不发，清单那一项写“已删除，未发送”。
     * 清单的顺序是先附带的在前（没了的留在原来的位置）。
     */
    private suspend fun plan(previous: List<Attachment>, added: List<ContextItem>): Plan {
        // 新附带的记录里已经没了、进了回收站的，根本不算附带
        val rest = ArrayList(merge(sources.reload(itemsOf(previous)), sources.reload(added)))
        val lines = ArrayList<Line>()
        for (attachment in previous) {
            val at = rest.indexOfFirst { itemKey(it) == attachmentKey(attachment) }
            if (at >= 0) {
                lines += Live(rest.removeAt(at))
            } else if (attachment.type == "entry") {
                lines += Gone(Attachment("entry", id = attachment.id, title = attachment.title, note = GONE_NOTE))
            }
            // 执行统计总能重新取到；清单里认不出来的项不要
        }
        rest.forEach { lines += Live(it) }
        // 清单里都列着，多出来的记录那一项由 ContextBuilder 写“超出 5 条，未发送”；请求里只带前 5 条记录
        val live = lines.filterIsInstance<Live>().map { it.item }
        val sent = live.filter { it !is ContextItem.Entry || it.id in live.filterIsInstance<ContextItem.Entry>().take(ContextBuilder.MAX_ENTRIES).map { entry -> entry.id }.toSet() }
        val computed = ContextBuilder.manifestOf(live).iterator()
        return Plan(sent, lines.map { if (it is Gone) it.attachment else computed.next() })
    }

    /** 整理的类型：对话里已有的第一条用户消息里有；这是第一句时就看这一句 */
    private fun request(detail: ConversationDetail, before: List<ChatMessage>, userText: String, items: List<ContextItem>, overview: List<String>): AiRequest {
        val type = organizeTypeOf(detail) ?: organizeTypeOf(detail.copy(messages = listOf(ChatMessage(conversationId = detail.conversation.id, role = MessageRole.USER, content = userText, createdAt = clock.instant()))))
        return AiRequest(modeOf(detail.conversation.kind), userText, items, historyBefore(before), type?.label, overview)
    }

    companion object {
        internal const val GONE_NOTE = "已删除，未发送"

        /** ENTRY_DISCUSSION → DISCUSS，其余同名 */
        fun modeOf(kind: ConversationKind): AiMode = if (kind == ConversationKind.ENTRY_DISCUSSION) AiMode.DISCUSS else AiMode.valueOf(kind.name)

        /** 发给服务商的历史。最后一条是“生成中断”的 AI 消息时不带上（决定 20）；没有字的消息也不带 */
        fun historyBefore(messages: List<ChatMessage>): List<ChatTurn> {
            val usable = messages.filter { it.content.isNotBlank() }
            val last = usable.lastOrNull()
            val complete = if (last != null && last.role == MessageRole.ASSISTANT && last.status == MessageStatus.INTERRUPTED) usable.dropLast(1) else usable
            return complete.map { ChatTurn(if (it.role == MessageRole.USER) TurnRole.USER else TurnRole.ASSISTANT, it.content) }
        }

        /** 整理的对话选的类型：第一条用户消息“请把这条记录整理成“X”。”里的 X。不是整理、认不出来都是 null */
        fun organizeTypeOf(detail: ConversationDetail): ArtifactType? {
            if (detail.conversation.kind != ConversationKind.ORGANIZE) return null
            val asked = detail.messages.firstOrNull { it.role == MessageRole.USER }?.content?.trim() ?: return null
            return ArtifactType.entries.firstOrNull { PromptManager.firstMessage(AiMode.ORGANIZE, it.label) == asked }
        }

        /** 记录按 id、一天按日期、一段时间按起止去重；先附带的在前 */
        fun merge(existing: List<ContextItem>, added: List<ContextItem>): List<ContextItem> {
            val seen = HashSet<String>()
            return (existing + added).filter { seen.add(itemKey(it)) }
        }

        /** 一次请求最多附带几条记录（执行统计不占这 5 条） */
        val MAX_ATTACHED_ENTRIES: Int get() = ContextBuilder.MAX_ENTRIES

        /** 资料的键：记录按 id、一天按日期、一段时间按起止。和 [attachmentKey] 是同一套写法；待发的附带去重、界面勾选用它 */
        fun itemKey(item: ContextItem): String = when (item) {
            is ContextItem.Entry -> "记录${item.id}"
            is ContextItem.DayStats -> "一天${item.date}"
            is ContextItem.PeriodStats -> "一段${item.from}/${item.to}"
        }

        /** 清单里一样东西的键：记录按 id、一天按日期、一段时间按起止。界面算“这一轮新附带了什么”也用它 */
        fun attachmentKey(attachment: Attachment): String = when (attachment.type) {
            "entry" -> "记录${attachment.id}"
            "dayStats" -> "一天${attachment.date}"
            "periodStats" -> "一段${attachment.from}/${attachment.to}"
            else -> "认不出${attachment.type}"
        }

        /** 清单变回资料：只有标题这些，正文由 AttachmentSource 重新取。认不出来的清单项不要 */
        fun itemsOf(manifest: List<Attachment>): List<ContextItem> = manifest.mapNotNull { attachment ->
            runCatching {
                when (attachment.type) {
                    "entry" -> attachment.id?.let { ContextItem.Entry(it, attachment.title, LocalDate.EPOCH, "") }
                    "dayStats" -> attachment.date?.let { ContextItem.DayStats(LocalDate.parse(it), emptyList()) }
                    "periodStats" -> if (attachment.from != null && attachment.to != null) ContextItem.PeriodStats(LocalDate.parse(attachment.from), LocalDate.parse(attachment.to), emptyList()) else null
                    else -> null
                }
            }.getOrNull()
        }
    }
}
