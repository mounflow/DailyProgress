package com.dailyprogress.app.ai.provider

import com.dailyprogress.app.ai.model.ChatTurn
import com.dailyprogress.app.ai.model.ProviderConfig
import kotlinx.coroutines.flow.Flow
import java.time.Duration

/** 发给服务商的一次请求（和具体服务商无关的部分） */
data class ChatRequest(
    val model: String,
    val systemPrompt: String,
    val turns: List<ChatTurn>,
    val temperature: Double,
    val maxTokens: Int,
)

/** 连接 15 秒；等第一个流事件、两个流事件之间空闲都是 60 秒（按读超时实现，设计文档决定 19）；一次请求总共 180 秒 */
data class AiTimeouts(
    val connect: Duration = Duration.ofSeconds(15),
    val event: Duration = Duration.ofSeconds(60),
    val total: Duration = Duration.ofSeconds(180),
)

interface ProviderAdapter {
    /** 增量文本。网络、超时、服务商报错都抛 AiException；收集一取消就断开连接 */
    fun stream(request: ChatRequest, config: ProviderConfig): Flow<String>

    /** 服务商现在能用的模型名（`GET {baseUrl}/models` 的 `data[].id`，去重、去空白、保持服务商的顺序）。出错抛 AiException */
    suspend fun listModels(config: ProviderConfig): List<String>
}
