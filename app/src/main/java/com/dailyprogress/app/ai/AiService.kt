package com.dailyprogress.app.ai

import com.dailyprogress.app.ai.model.AiEvent
import com.dailyprogress.app.ai.model.AiRequest
import com.dailyprogress.app.ai.model.ProviderConfig
import com.dailyprogress.app.ai.model.ToolCall
import com.dailyprogress.app.ai.model.ToolSpec
import kotlinx.coroutines.flow.Flow
import java.time.Duration

/**
 * AI 的对外入口。实现见 [com.dailyprogress.app.ai.AiServiceImpl]。
 *
 * 和设计文档 6.2 不一样的地方：关键词提取、计划建议不在这里。它们的解析和校验要用 domain 里的规则，
 * 而 ai 包不能引用 domain，所以它们是 domain 的用例（ExtractKeywords、SuggestPlan），AiService 只负责“要一段文字”。
 */
interface AiService {
    /** Start、Delta…、Complete，或者 Failed；自己不抛 AiException */
    fun chat(request: AiRequest, config: ProviderConfig): Flow<AiEvent>

    /** 不进对话的一次性请求（关键词、计划建议）。出错抛 AiException；一个字都没有抛 EMPTY */
    suspend fun completeText(request: AiRequest, config: ProviderConfig): String

    /** 测试连接；出错抛 AiException */
    suspend fun ping(config: ProviderConfig): Duration

    /** 服务商现在能用的模型名（只读，不花 token）；出错抛 AiException */
    suspend fun listModels(config: ProviderConfig): List<String>

    /**
     * 带工具的对话：模型可以要求调用 [tools] 里的工具，执行由 [execute] 负责（结果文本回给模型），
     * 可能来回好几轮，最后把最终回复以 Start/Delta…/Complete（或 Failed）流出来。
     * 默认实现不支持工具，退化成普通对话。
     */
    fun chatWithTools(
        request: AiRequest,
        config: ProviderConfig,
        tools: List<ToolSpec>,
        execute: suspend (ToolCall) -> String,
    ): Flow<AiEvent> = chat(request, config)
}
