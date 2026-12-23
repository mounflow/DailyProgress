package com.dailyprogress.app.ai.model

import java.time.LocalDate

/** 一次请求是哪一种事。前五个进对话；KEYWORDS、PLAN 是不进对话的一次性请求 */
enum class AiMode { DISCUSS, ORGANIZE, DAILY_REVIEW, WEEKLY_REVIEW, COACH, KEYWORDS, PLAN }

enum class TurnRole { USER, ASSISTANT, TOOL }

/** 模型要求调用的一个工具（OpenAI 兼容的 function call） */
data class ToolCall(val id: String, val name: String, val arguments: String = "")

/** 可以交给模型的工具：名字、说明、参数的 JSON Schema（parametersJson 是 JSON Schema 对象的文本） */
data class ToolSpec(val name: String, val description: String, val parametersJson: String)

/** 发给服务商的一条消息。带 toolCalls 的是模型要调工具的回复；TOOL 是工具执行的结果 */
data class ChatTurn(
    val role: TurnRole,
    val content: String,
    val toolCalls: List<ToolCall> = emptyList(),
    val toolCallId: String? = null,
    /** 思考模式下模型这一轮的思考内容，按服务商要求（DeepSeek）原样传回去 */
    val reasoning: String? = null,
)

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
    /** 每次请求都带上的当前数据概览（日期、计划、最近记录、任务等），由用例从数据库现取 */
    val dataOverview: List<String> = emptyList(),
)

/** 一次请求用的明文配置。每次请求由仓库解密后传入，用完即弃，不缓存、不记日志 */
data class ProviderConfig(val baseUrl: String, val apiKey: String, val model: String)

sealed interface AiEvent {
    data object Start : AiEvent              // 第一个流事件到了（服务商在响应，哪怕还没出字）
    data class Delta(val text: String) : AiEvent
    data object Complete : AiEvent
    data class Failed(val error: AiException) : AiEvent
    /** 模型这一轮说的是要调工具，之前流出来的字作废 */
    data object ResetText : AiEvent
}
