package com.dailyprogress.app.domain.usecase.ai

import com.dailyprogress.app.ai.model.AiMode
import com.dailyprogress.app.ai.prompt.PromptManager
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.Conversation
import com.dailyprogress.app.domain.model.ConversationDetail
import com.dailyprogress.app.domain.model.ConversationKind
import com.dailyprogress.app.domain.model.ConversationSummary
import com.dailyprogress.app.domain.model.DateRange
import com.dailyprogress.app.domain.model.EntryRules
import com.dailyprogress.app.domain.model.MessageRole
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.domain.repository.ConversationRepository
import com.dailyprogress.app.domain.repository.WorkspaceRepository
import com.dailyprogress.app.domain.stats.Formatting
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

/** 从哪个入口进对话页（PRD 7.2）。从入口来的是 start；打开已有的对话是 conversationId */
sealed interface ConversationStart {
    data class Discuss(val entryId: Long) : ConversationStart
    data class DiscussTogether(val entryId: Long, val withEntryIds: List<Long>) : ConversationStart
    data class Organize(val entryId: Long, val type: ArtifactType, val withEntryIds: List<Long> = emptyList()) : ConversationStart
    data class DayReview(val date: LocalDate) : ConversationStart
    data class WeekReview(val monday: LocalDate) : ConversationStart
    data object Coach : ConversationStart
}

/** 对话在列表里显示的名字：讨论和整理前面带种类，复盘和教练原样 */
object ConversationTitles {
    fun display(conversation: Conversation): String = when (conversation.kind) {
        ConversationKind.ENTRY_DISCUSSION -> "讨论：${conversation.title}"
        ConversationKind.ORGANIZE -> "整理：${conversation.title}"
        else -> conversation.title
    }
}

/**
 * 按入口决定打开哪一个对话（PRD 7.2 的表）：讨论、复盘、教练复用已有的，一起讨论和整理每次新建。
 * 两种情况都不会有“先开一个空页面再跳走”。
 */
class StartConversation(
    private val conversations: ConversationRepository,
    private val workspace: WorkspaceRepository,
    private val clock: Clock,
) {
    /** first：要自动发出的第一句（null 是不自动发）；entryIds：发这一句时附带的记录 */
    data class Opened(val conversationId: Long, val first: String?, val entryIds: List<Long>)

    /** 记录没了（删掉了、进了回收站）是 null。[fresh] 是 true 一律新建（菜单里的“新对话”，决定 22） */
    suspend fun open(start: ConversationStart, fresh: Boolean = false): Opened? {
        val now = clock.instant()
        return when (start) {
            is ConversationStart.Discuss -> {
                live(start.entryId) ?: return null
                val existing = if (fresh) null else latestDiscussion(start.entryId)
                val ask = PromptManager.firstMessage(AiMode.DISCUSS)
                existing?.let { resumed(it, ask, listOf(start.entryId)) }
                    ?: started(ConversationKind.ENTRY_DISCUSSION, start.entryId, null, ask, listOf(start.entryId), now)
            }
            is ConversationStart.DiscussTogether -> {
                live(start.entryId) ?: return null
                val attached = listOf(start.entryId) + others(start.entryId, start.withEntryIds)
                started(
                    ConversationKind.ENTRY_DISCUSSION, start.entryId, null,
                    PromptManager.firstMessage(AiMode.DISCUSS, entries = 2), attached, now,
                )
            }
            is ConversationStart.Organize -> {
                live(start.entryId) ?: return null
                val attached = listOf(start.entryId) + others(start.entryId, start.withEntryIds)
                started(ConversationKind.ORGANIZE, start.entryId, null, PromptManager.firstMessage(AiMode.ORGANIZE, start.type.label), attached, now)
            }
            is ConversationStart.DayReview -> {
                val found = if (fresh) null else reviews(ConversationKind.DAILY_REVIEW).firstOrNull { it.conversation.refDate == start.date }
                val ask = PromptManager.firstMessage(AiMode.DAILY_REVIEW)
                found?.let { resumed(it, ask, emptyList()) }
                    ?: started(ConversationKind.DAILY_REVIEW, null, start.date, ask, emptyList(), now)
            }
            is ConversationStart.WeekReview -> {
                val found = if (fresh) null else reviews(ConversationKind.WEEKLY_REVIEW).firstOrNull { it.conversation.refDate == start.monday }
                val ask = PromptManager.firstMessage(AiMode.WEEKLY_REVIEW)
                found?.let { resumed(it, ask, emptyList()) }
                    ?: started(ConversationKind.WEEKLY_REVIEW, null, start.monday, ask, emptyList(), now)
            }
            ConversationStart.Coach -> {
                val found = if (fresh) null else conversations.observeAll().first().firstOrNull { it.conversation.kind == ConversationKind.COACH }
                found?.let { resumed(it, null, emptyList()) } ?: started(ConversationKind.COACH, null, null, null, emptyList(), now)
            }
        }
    }

    /** 菜单里的“新对话”（决定 22）：开一个和 [conversation] 同种类、同一个对象的对话。整理的类型取自它的第一条用户消息 */
    suspend fun startAgain(conversation: Conversation): ConversationStart = again(conversation, conversations.observe(conversation.id).first())

    /** 这条记录最近一次“讨论”：跳过“一起讨论”开的对话（它的第一句是“请分析这几条记录之间的联系。”）。刚开还没有消息的也算 */
    private suspend fun latestDiscussion(entryId: Long): ConversationSummary? {
        val together = PromptManager.firstMessage(AiMode.DISCUSS, entries = 2)
        return conversations.conversationsOf(entryId).first().firstOrNull { summary ->
            if (summary.conversation.kind != ConversationKind.ENTRY_DISCUSSION) return@firstOrNull false
            if (summary.messageCount == 0) return@firstOrNull true
            conversations.observe(summary.conversation.id).first()?.messages?.firstOrNull { it.role == MessageRole.USER }?.content != together
        }
    }

    /** 某一种复盘的全部对话，更新时间新的在前 */
    private suspend fun reviews(kind: ConversationKind) = conversations.observeAll().first().filter { it.conversation.kind == kind }

    /** 已有的对话：里面已经有消息了就不再自动发 */
    private fun resumed(summary: ConversationSummary, ask: String?, entryIds: List<Long>): Opened =
        if (summary.messageCount == 0) Opened(summary.conversation.id, ask, entryIds) else Opened(summary.conversation.id, null, emptyList())

    private suspend fun started(kind: ConversationKind, entryId: Long?, refDate: LocalDate?, ask: String?, entryIds: List<Long>, now: Instant): Opened {
        val title = when (kind) {
            ConversationKind.DAILY_REVIEW -> "${Formatting.dateLabel(refDate!!)} 复盘"
            ConversationKind.WEEKLY_REVIEW -> "${Formatting.rangeLabel(DateRange(refDate!!, refDate.plusDays(6)))} 复盘"
            ConversationKind.COACH -> "教练"
            else -> name(entryId!!)
        }
        val id = conversations.create(Conversation(kind = kind, title = title, entryId = entryId, refDate = refDate, createdAt = now, updatedAt = now))
        return Opened(id, ask, entryIds)
    }

    /** 一起讨论、一起整理时另外带上的记录：当前这条和已经不在了、进了回收站的都不要，顺序不变，不重复 */
    private suspend fun others(current: Long, ids: List<Long>): List<Long> = ids.filter { it != current }.distinct().filter { live(it) != null }

    private suspend fun live(entryId: Long): WorkspaceEntry? = workspace.get(entryId)?.takeIf { it.deletedAt == null }

    private suspend fun name(entryId: Long): String {
        val entry = live(entryId) ?: return EntryRules.NO_TITLE
        return EntryRules.displayName(entry.title, entry.content)
    }

    companion object {
        /** 把一个对话换回它的入口。[detail] 有消息时，整理的类型取自第一条用户消息；不知道时按技术笔记 */
        fun again(conversation: Conversation, detail: ConversationDetail? = null): ConversationStart {
            val entryId = conversation.entryId
            return when (conversation.kind) {
                ConversationKind.ENTRY_DISCUSSION -> if (entryId == null) ConversationStart.Coach else ConversationStart.Discuss(entryId)
                ConversationKind.ORGANIZE -> if (entryId == null) ConversationStart.Coach else ConversationStart.Organize(entryId, detail?.let(ChatUseCases::organizeTypeOf) ?: ArtifactType.TECH_NOTE)
                ConversationKind.DAILY_REVIEW -> conversation.refDate?.let(ConversationStart::DayReview) ?: ConversationStart.Coach
                ConversationKind.WEEKLY_REVIEW -> conversation.refDate?.let(ConversationStart::WeekReview) ?: ConversationStart.Coach
                ConversationKind.COACH -> ConversationStart.Coach
            }
        }
    }
}
