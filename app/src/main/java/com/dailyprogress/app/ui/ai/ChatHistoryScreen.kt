package com.dailyprogress.app.ui.ai

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dailyprogress.app.ui.components.AppCard
import com.dailyprogress.app.ui.components.AppTopBar
import com.dailyprogress.app.ui.components.Chevron
import com.dailyprogress.app.ui.components.EmptyState
import com.dailyprogress.app.ui.components.ListRow
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors

data class ChatHistoryActions(
    val onBack: () -> Unit = {},
    val onOpen: (Long) -> Unit = {},
)

@Composable
fun ChatHistoryScreen(viewModel: ChatHistoryViewModel, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ChatHistoryContent(state, ChatHistoryActions(onBack = onBack, onOpen = onOpen))
}

/**
 * 历史对话（设计 4.6）：一张卡片，一行一个对话——名字，小字“更新时间 · n 条消息”。
 * 一个都没有：中间一句“还没有对话”。还没读出来的时候什么都不显示
 */
@Composable
fun ChatHistoryContent(state: ChatHistoryUiState, actions: ChatHistoryActions) {
    Scaffold(
        modifier = Modifier.testTag("page-conversations"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar("历史对话", onBack = actions.onBack) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                !state.loaded -> Unit
                state.rows.isEmpty() -> EmptyState("还没有对话", actionLabel = null, onAction = null)
                else -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        .padding(start = Dimens.pagePadding, end = Dimens.pagePadding, top = 6.dp, bottom = Dimens.pagePadding),
                ) {
                    AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                        state.rows.forEachIndexed { index, row ->
                            if (index > 0) HorizontalDivider(Modifier.fillMaxWidth(), 1.dp, MaterialTheme.appColors.hairline)
                            ListRow(
                                title = row.title,
                                subtitle = "${row.date} · ${row.messageCount} 条消息",
                                trailing = { Chevron() },
                                onClick = { actions.onOpen(row.conversation.id) },
                                // 和回收站一样，行左右各留一点空
                                modifier = Modifier.padding(horizontal = 6.dp).testTag("conversation-${row.conversation.id}"),
                            )
                        }
                    }
                }
            }
        }
    }
}
