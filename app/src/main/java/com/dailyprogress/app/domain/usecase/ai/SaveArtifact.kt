package com.dailyprogress.app.domain.usecase.ai

import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.Conversation
import com.dailyprogress.app.domain.model.ConversationKind
import com.dailyprogress.app.domain.model.EntryRules
import com.dailyprogress.app.domain.repository.ArtifactRepository
import com.dailyprogress.app.domain.repository.ConversationRepository
import kotlinx.coroutines.flow.first

/** 把一条回复存成成果（PRD 6.8）：用户确认以后才存，标题和类型可以先替用户填好 */
class SaveArtifact(
    private val artifacts: ArtifactRepository,
    private val conversations: ConversationRepository,
) {
    /** 回复的第一行有字的行，去掉 # 和 * 这些记号，最多 100 个字；没有字是 null */
    fun defaultTitle(reply: String): String? =
        reply.lineSequence().map { it.trim(' ', '\t', '#', '*') }.firstOrNull { it.isNotEmpty() }?.let { EntryRules.limit(it, MAX_TITLE) }

    /** 整理：选的类型；复盘：每日复盘 / 每周复盘；其余：核心观点 */
    fun defaultType(conversation: Conversation, organizeType: ArtifactType?): ArtifactType = when (conversation.kind) {
        ConversationKind.ORGANIZE -> organizeType ?: ArtifactType.TECH_NOTE
        ConversationKind.DAILY_REVIEW -> ArtifactType.DAILY_REVIEW
        ConversationKind.WEEKLY_REVIEW -> ArtifactType.WEEKLY_REVIEW
        else -> ArtifactType.KEY_POINTS
    }

    /**
     * 来源记录是这条消息附带的全部记录；复盘类的来源周期是 refDate 那一天或那一周；成果记着来自哪次对话。
     * 标题空白抛 IllegalArgumentException
     */
    suspend fun save(conversationId: Long, messageId: Long, title: String, type: ArtifactType): Long {
        val detail = conversations.observe(conversationId).first() ?: throw IllegalArgumentException("这次对话已经不在了")
        val conversation = detail.conversation
        val message = detail.messages.firstOrNull { it.id == messageId } ?: throw IllegalArgumentException("这条消息已经不在了")
        // 复盘类的来源周期：那一天，或 refDate（周一）起的七天
        val from = conversation.refDate?.takeIf { review(conversation) }
        val to = from?.takeIf { conversation.kind == ConversationKind.WEEKLY_REVIEW }?.plusDays(6) ?: from
        return artifacts.save(
            Artifact(
                title = title,
                content = message.content,
                type = type,
                sourceEntryIds = message.attachments.filter { it.type == "entry" }.mapNotNull { it.id }.distinct(),
                sourceStart = from,
                sourceEnd = to,
                conversationId = conversationId,
                createdAt = message.createdAt,
                updatedAt = message.createdAt,
            ),
        )
    }

    private fun review(conversation: Conversation) =
        conversation.kind == ConversationKind.DAILY_REVIEW || conversation.kind == ConversationKind.WEEKLY_REVIEW

    private companion object {
        const val MAX_TITLE = 100
    }
}
