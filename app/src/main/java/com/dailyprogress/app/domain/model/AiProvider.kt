package com.dailyprogress.app.domain.model

import java.time.Instant

/** 预设的三家服务商（用户定的）：名称和兼容地址，选了以后还能改 */
enum class ProviderPreset(val label: String, val baseUrl: String) {
    ZHIPU("智谱 GLM", "https://open.bigmodel.cn/api/paas/v4"),
    MINIMAX("MiniMax", "https://api.minimaxi.com/v1"),
    DEEPSEEK("DeepSeek", "https://api.deepseek.com"),
}

/**
 * 一家服务商。界面拿到的只有“有没有密钥”，密钥本身不露出来。
 * [needsKey]：存过密钥但解不开了（换机恢复以后）——这家要重新输入 API Key，按没有配置处理（设计 6.10）
 */
data class AiProvider(
    val id: Long = 0,
    val name: String,
    val baseUrl: String,
    val models: List<String>,
    val defaultModel: String?,
    val hasKey: Boolean,
    val needsKey: Boolean = false,
    val createdAt: Instant,
)

/** 现在用的是哪一家的哪个模型 */
data class CurrentModel(val providerId: Long, val model: String)
