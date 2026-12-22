package com.dailyprogress.app.domain.model

import com.dailyprogress.app.model.Attachment
import java.time.Instant
import java.time.LocalDate

/** 成果的八种类型（PRD 6.3、6.8）。label 是界面上显示的字 */
enum class ArtifactType(val label: String) {
    TECH_NOTE("技术笔记"),
    PROBLEM_ANALYSIS("问题分析与解决方案"),
    LEARNING_SUMMARY("学习总结"),
    KEY_POINTS("核心观点"),
    OPEN_QUESTIONS("待研究问题"),
    STAGE_REFLECTION("阶段性思考总结"),
    DAILY_REVIEW("每日复盘"),
    WEEKLY_REVIEW("每周复盘");

    companion object {
        /** “整理成”里能选的类型：六种，复盘那两种从复盘、看板入口出，不在这里选 */
        val organizeTypes: List<ArtifactType> = entries.filter { it != DAILY_REVIEW && it != WEEKLY_REVIEW }
    }
}

/**
 * AI 成果（PRD 6.8）。AI 生成、用户确认后保存，之后只有用户能改。
 * 来源记录只是 ID，不设外键：记录删了成果还在，来源处显示“来源记录已删除”。
 */
data class Artifact(
    val id: Long = 0,
    val title: String,
    val content: String,
    val type: ArtifactType,
    val sourceEntryIds: List<Long> = emptyList(),
    val sourceStart: LocalDate? = null,
    val sourceEnd: LocalDate? = null,
    val conversationId: Long? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant? = null,
)

/** 对话的种类。refDate 只用于复盘：每日复盘是那一天，每周复盘是那周的周一 */
enum class ConversationKind { ENTRY_DISCUSSION, ORGANIZE, DAILY_REVIEW, WEEKLY_REVIEW, COACH }

data class Conversation(
    val id: Long = 0,
    val kind: ConversationKind,
    val title: String,
    val entryId: Long? = null,
    val refDate: LocalDate? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
)

enum class MessageRole { USER, ASSISTANT }

/** OK 是完整生成的；INTERRUPTED 是生成到一半停了，只留下了前面的部分 */
enum class MessageStatus { OK, INTERRUPTED }

data class ChatMessage(
    val id: Long = 0,
    val conversationId: Long,
    val role: MessageRole,
    val content: String,
    val attachments: List<Attachment> = emptyList(),
    val status: MessageStatus = MessageStatus.OK,
    val createdAt: Instant,
)

data class ConversationSummary(val conversation: Conversation, val messageCount: Int)

/** 一次对话和它的消息，消息按先后 */
data class ConversationDetail(val conversation: Conversation, val messages: List<ChatMessage>)
