package com.dailyprogress.app.domain.usecase.ai

import com.dailyprogress.app.ai.AiService
import com.dailyprogress.app.ai.model.ProviderConfig
import java.time.Duration

/** 设置页的“测试连接”：用表单里现填的那一套发一条极短的请求，报告用时。出错抛 AiException */
class TestConnection(private val ai: AiService) {
    suspend fun test(config: ProviderConfig): Duration = ai.ping(config)
}
