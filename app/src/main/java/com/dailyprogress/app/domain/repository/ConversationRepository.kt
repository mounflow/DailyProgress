package com.dailyprogress.app.domain.repository

import com.dailyprogress.app.domain.model.ChatMessage
import com.dailyprogress.app.domain.model.Conversation
import com.dailyprogress.app.domain.model.ConversationDetail
import com.dailyprogress.app.domain.model.ConversationSummary
import com.dailyprogress.app.domain.model.MessageStatus
import kotlinx.coroutines.flow.Flow

interface ConversationRepository {
    fun conversationsOf(entryId: Long): Flow<List<ConversationSummary>>     // 更新时间新的在前
    /** 历史页：更新时间新的在前 */
    fun observeAll(): Flow<List<ConversationSummary>>
    /** 删掉了是 null */
    fun observe(id: Long): Flow<ConversationDetail?>
    suspend fun create(conversation: Conversation): Long

    /** 写消息，并把对话的更新时间改成这条消息的时间 */
    suspend fun append(message: ChatMessage): Long
    suspend fun replaceContent(messageId: Long, content: String, status: MessageStatus)

    /** 消息跟着删（外键级联），成果留着 */
    suspend fun delete(id: Long)
}
