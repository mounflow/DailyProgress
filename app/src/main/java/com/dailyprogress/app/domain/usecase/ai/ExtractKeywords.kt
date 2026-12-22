package com.dailyprogress.app.domain.usecase.ai

import com.dailyprogress.app.ai.AiService
import com.dailyprogress.app.ai.model.AiErrorKind
import com.dailyprogress.app.ai.model.AiException
import com.dailyprogress.app.ai.model.AiMode
import com.dailyprogress.app.ai.model.AiRequest
import com.dailyprogress.app.ai.parser.ResponseParser
import com.dailyprogress.app.domain.repository.AiConfigRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** 从一条记录里提取用来检索的关键词（设计 6.7）。只取前 2000 个字；最多 6 个 */
class ExtractKeywords(
    private val config: AiConfigRepository,
    private val ai: AiService,
) {
    /** 没配置好、请求出错都抛 AiException */
    suspend fun extract(content: String): List<String> {
        val ready = config.requestConfig() ?: throw AiException(AiErrorKind.NOT_CONFIGURED)
        return ResponseParser.keywords(ai.completeText(AiRequest(AiMode.KEYWORDS, head(content)), ready))
    }

    private fun head(text: String): String =
        if (text.codePointCount(0, text.length) <= MAX_CHARS) text else text.substring(0, text.offsetByCodePoints(0, MAX_CHARS))

    private companion object {
        const val MAX_CHARS = 2000
    }
}

/** 第一次用“AI 找相关记录”前要说明一次（会把记录发给服务商）；用户点过“继续”以后不再问，开关在设置里 */
class RelatedKeywords(
    private val config: AiConfigRepository,
    private val extract: ExtractKeywords,
) {
    data class Setting(val enabled: Boolean, val needsConsent: Boolean, val configured: Boolean)

    fun observeSetting(): Flow<Setting> = combine(config.configured(), config.observeKeywordExtraction(), config.observeKeywordConsent()) { configured, on, agreed ->
        Setting(enabled = configured && on, needsConsent = !agreed, configured = configured)
    }

    /** 用户点过“继续”，以后不再问 */
    suspend fun agree() = config.agreeKeywordExtraction()

    /** 抛 AiException */
    suspend fun extract(content: String): List<String> = extract.extract(content)
}
