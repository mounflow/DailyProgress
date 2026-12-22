package com.dailyprogress.app.data.repository

import com.dailyprogress.app.data.db.dao.ConversationCount
import com.dailyprogress.app.data.db.dao.AiDao
import com.dailyprogress.app.data.db.toDomain
import com.dailyprogress.app.data.db.toEntity
import com.dailyprogress.app.domain.model.ChatMessage
import com.dailyprogress.app.domain.model.Conversation
import com.dailyprogress.app.domain.model.ConversationDetail
import com.dailyprogress.app.domain.model.ConversationSummary
import com.dailyprogress.app.domain.model.MessageStatus
import com.dailyprogress.app.domain.repository.ConversationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class ConversationRepositoryImpl(private val dao: AiDao) : ConversationRepository {
    override fun conversationsOf(entryId: Long): Flow<List<ConversationSummary>> = dao.observeConversationCountsOf(entryId).map { it.toSummaries() }

    override fun observeAll(): Flow<List<ConversationSummary>> = dao.observeConversationCounts().map { it.toSummaries() }

    override fun observe(id: Long): Flow<ConversationDetail?> = combine(dao.observeConversation(id), dao.observeMessages(id)) { conversation, messages ->
        conversation?.let { ConversationDetail(it.toDomain(), messages.map { it.toDomain() }) }
    }

    override suspend fun create(conversation: Conversation): Long = dao.insertConversation(conversation.toEntity())

    override suspend fun append(message: ChatMessage): Long = dao.appendMessage(message.toEntity())

    override suspend fun replaceContent(messageId: Long, content: String, status: MessageStatus) = dao.updateContent(messageId, content, status.name)

    override suspend fun delete(id: Long) = dao.deleteConversation(id)

    private fun List<ConversationCount>.toSummaries() = map { ConversationSummary(it.conversation.toDomain(), it.messageCount) }
}
