package com.dailyprogress.app.ui.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyprogress.app.domain.model.Conversation
import com.dailyprogress.app.domain.repository.ConversationRepository
import com.dailyprogress.app.domain.stats.Formatting
import com.dailyprogress.app.domain.usecase.ai.ConversationTitles
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate

/** 历史页的一行。[date] 是最后更新的时间：“12月19日 21:04”（不是同一年带上年份） */
data class ConversationRow(val conversation: Conversation, val title: String, val date: String, val messageCount: Int)

data class ChatHistoryUiState(val rows: List<ConversationRow> = emptyList(), val loaded: Boolean = false)

/** 历史对话：所有的对话，最后更新的在前（仓库给的就是这个顺序）。还没读出来时 [ChatHistoryUiState.loaded] 是 false */
class ChatHistoryViewModel(conversations: ConversationRepository, private val clock: Clock) : ViewModel() {
    private val _uiState = MutableStateFlow(ChatHistoryUiState())
    val uiState: StateFlow<ChatHistoryUiState> = _uiState

    init {
        viewModelScope.launch {
            conversations.observeAll().collect { list ->
                val today = LocalDate.now(clock)
                _uiState.update {
                    it.copy(
                        rows = list.map { summary ->
                            ConversationRow(
                                conversation = summary.conversation,
                                title = ConversationTitles.display(summary.conversation),
                                date = Formatting.dateTime(summary.conversation.updatedAt, clock.zone, today),
                                messageCount = summary.messageCount,
                            )
                        },
                        loaded = true,
                    )
                }
            }
        }
    }
}
