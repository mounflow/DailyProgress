package com.dailyprogress.app.ai.parser

import com.dailyprogress.app.model.PlanSuggestion
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** 读模型给的 JSON：关键词、计划建议。模型爱把 JSON 包在代码块里、前后加话，所以先找第一个配平的对象（架构 7.5） */
object ResponseParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    /** 最多 6 个：去掉首尾空白，空的和重复的不要；读不出来返回空表 */
    fun keywords(text: String): List<String> = firstJsonObject(text)?.let { obj ->
        runCatching { json.parseToJsonElement(obj).jsonObject["keywords"]?.jsonArray }
            .getOrNull()
            ?.mapNotNull { (it as? JsonPrimitive)?.takeIf { primitive -> primitive.isString }?.content }
            .orEmpty()
    }.orEmpty().mapNotNull { it.trim().takeIf { cleaned -> cleaned.isNotEmpty() } }.distinct().take(6)

    /** 回复里第一个配平的 JSON 对象；字符串里的括号不算。没有返回 null */
    fun firstJsonObject(text: String): String? {
        var start = -1
        var depth = 0
        var inString = false
        var escaped = false
        for (i in text.indices) {
            val c = text[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                '{' -> if (depth++ == 0) start = i
                '}' -> if (depth > 0 && --depth == 0) return text.substring(start, i + 1)
            }
        }
        return null
    }

    /** 第一个配平的对象用 [PlanSuggestion] 的序列化器读出来；任何一步不行返回 null。合不合规由调用的一方去查 */
    fun plan(text: String): PlanSuggestion? = firstJsonObject(text)?.let { obj ->
        runCatching { json.decodeFromString(PlanSuggestion.serializer(), obj) }.getOrNull()
    }
}
