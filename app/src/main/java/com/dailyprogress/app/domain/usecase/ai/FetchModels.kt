package com.dailyprogress.app.domain.usecase.ai

import com.dailyprogress.app.ai.AiService
import com.dailyprogress.app.ai.model.ProviderConfig

/** 编辑服务商时的“获取模型列表”：问服务商现在能用哪些模型（`GET {baseUrl}/models`）。出错抛 AiException */
class FetchModels(private val ai: AiService) {
    suspend fun fetch(config: ProviderConfig): List<String> = ai.listModels(config)
}
