package com.dailyprogress.app.data.repository

import com.dailyprogress.app.data.db.dao.AiDao
import com.dailyprogress.app.data.db.toDomain
import com.dailyprogress.app.domain.model.ConversationSummary
import com.dailyprogress.app.domain.repository.ConversationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class ConversationRepositoryImpl(private val dao: AiDao) : ConversationRepository {
    override fun conversationsOf(entryId: Long): Flow<List<ConversationSummary>> =
        combine(dao.observeConversationsOf(entryId), dao.observeMessagesOf(entryId)) { conversations, messages ->
            conversations.map { c -> ConversationSummary(c.toDomain(), messages.count { it.conversationId == c.id }) }
        }
}
