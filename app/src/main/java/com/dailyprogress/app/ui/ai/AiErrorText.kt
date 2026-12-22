package com.dailyprogress.app.ui.ai

import com.dailyprogress.app.ai.model.AiErrorKind

/** 一条回复下面那行红字：说什么、有没有“重试”、有没有“去设置” */
data class ChatError(val text: String, val retry: Boolean, val settings: Boolean)

/** 各种出错在界面上怎么说（设计 6.6；文案里不用“失败”）。对话页和“测试连接”共用 */
object AiErrorText {
    fun of(kind: AiErrorKind): ChatError = when (kind) {
        AiErrorKind.NOT_CONFIGURED -> ChatError("还没有配置 AI 服务", retry = false, settings = true)
        AiErrorKind.NETWORK -> ChatError("网络连接失败", retry = true, settings = false)
        AiErrorKind.AUTH -> ChatError("API Key 无效", retry = false, settings = true)
        AiErrorKind.RATE_LIMITED -> ChatError("请求太频繁，稍后再试", retry = true, settings = false)
        // 改这两样都要去设置，所以也给出路（设计文档里我定的）
        AiErrorKind.NOT_FOUND -> ChatError("请检查 Base URL 和模型名", retry = false, settings = true)
        AiErrorKind.TOO_LONG -> ChatError("内容超出了模型的上下文长度，请少附带几条记录，或换一个模型", retry = false, settings = false)
        AiErrorKind.SERVER -> ChatError("AI 服务暂时不可用", retry = true, settings = false)
        AiErrorKind.EMPTY -> ChatError("AI 没有返回内容", retry = true, settings = false)
        AiErrorKind.PARSE -> ChatError("没能生成可用的计划，请换个说法重试", retry = false, settings = false)
    }

    /** 只要文字：“测试连接”的结果用它 */
    fun short(kind: AiErrorKind): String = of(kind).text
}
