package com.dailyprogress.app.domain.repository

import com.dailyprogress.app.domain.model.ConversationSummary
import kotlinx.coroutines.flow.Flow

interface ConversationRepository {
    fun conversationsOf(entryId: Long): Flow<List<ConversationSummary>>   // 更新时间新的在前
}
