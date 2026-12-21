package com.dailyprogress.app.ai.model

import java.time.LocalDate

/** 一次请求是哪一种事。前五个进对话；KEYWORDS、PLAN 是不进对话的一次性请求 */
enum class AiMode { DISCUSS, ORGANIZE, DAILY_REVIEW, WEEKLY_REVIEW, COACH, KEYWORDS, PLAN }

enum class TurnRole { USER, ASSISTANT }

/** 发给服务商的一条消息 */
data class ChatTurn(val role: TurnRole, val content: String)

/** 附带给模型的一份资料。ai 包不知道它们来自哪张表，由用例组装 */
sealed interface ContextItem {
    data class Entry(val id: Long, val title: String?, val createdAt: LocalDate, val content: String) : ContextItem
    data class DayStats(val date: LocalDate, val lines: List<String>) : ContextItem
    data class PeriodStats(val from: LocalDate, val to: LocalDate, val lines: List<String>, val previousRate: Int? = null) : ContextItem
}

data class AiRequest(
    val mode: AiMode,
    val userText: String,
    val context: List<ContextItem> = emptyList(),
    val history: List<ChatTurn> = emptyList(),
    val organizeType: String? = null,        // 只在 ORGANIZE 时有：“技术笔记”这类类型的名字
)

/** 一次请求用的明文配置。每次请求由仓库解密后传入，用完即弃，不缓存、不记日志 */
data class ProviderConfig(val baseUrl: String, val apiKey: String, val model: String)

sealed interface AiEvent {
    data object Start : AiEvent              // 第一个流事件到了（服务商在响应，哪怕还没出字）
    data class Delta(val text: String) : AiEvent
    data object Complete : AiEvent
    data class Failed(val error: AiException) : AiEvent
}
