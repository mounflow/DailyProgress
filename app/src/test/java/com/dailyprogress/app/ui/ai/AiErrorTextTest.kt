package com.dailyprogress.app.ui.ai

import com.dailyprogress.app.ai.model.AiErrorKind
import org.junit.Assert.assertEquals
import org.junit.Test

/** 各种出错在界面上怎么说（计划（三）任务 9 的表，文字一字不差） */
class AiErrorTextTest {
    @Test fun `every kind has its sentence and the right way out`() {
        val table = linkedMapOf(
            AiErrorKind.NOT_CONFIGURED to Triple("还没有配置 AI 服务", false, true),
            AiErrorKind.NETWORK to Triple("网络连接失败", true, false),
            AiErrorKind.AUTH to Triple("API Key 无效", false, true),
            AiErrorKind.RATE_LIMITED to Triple("请求太频繁，稍后再试", true, false),
            AiErrorKind.NOT_FOUND to Triple("请检查 Base URL 和模型名", false, true),
            AiErrorKind.TOO_LONG to Triple("内容超出了模型的上下文长度，请少附带几条记录，或换一个模型", false, false),
            AiErrorKind.SERVER to Triple("AI 服务暂时不可用", true, false),
            AiErrorKind.EMPTY to Triple("AI 没有返回内容", true, false),
            AiErrorKind.PARSE to Triple("没能生成可用的计划，请换个说法重试", false, false),
        )
        // 九种都在表里，一种不多一种不少
        assertEquals(AiErrorKind.entries.toList(), table.keys.toList())
        for ((kind, sentence) in table) {
            val shown = AiErrorText.of(kind)
            assertEquals("$kind 的文字", sentence.first, shown.text)
            assertEquals("$kind 有没有重试", sentence.second, shown.retry)
            assertEquals("$kind 有没有去设置", sentence.third, shown.settings)
            assertEquals("$kind：short 和 of 的文字相同", sentence.first, AiErrorText.short(kind))
        }
    }
}
