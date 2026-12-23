package com.dailyprogress.app.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * 模型给工具调用传的参数（JSON 文本）。不同服务商写得松紧不一：数字可能是字符串、数组可能是逗号分隔的，
 * 这里都尽量认出来，认不出来的当没传。放在 :model 是因为 domain 不能直接引 kotlinx.serialization。
 */
class ToolArgs private constructor(private val obj: JsonObject) {
    fun text(name: String): String? {
        val value = obj[name] ?: return null
        if (value is JsonNull) return null
        return (value as? JsonPrimitive)?.content?.also { if (it.isBlank()) return null }
    }

    fun long(name: String): Long? {
        val value = obj[name] ?: return null
        val primitive = value as? JsonPrimitive ?: return null
        return primitive.longOrNull ?: primitive.content.trim().toLongOrNull()
    }

    fun double(name: String): Double? {
        val value = obj[name] ?: return null
        val primitive = value as? JsonPrimitive ?: return null
        return primitive.doubleOrNull ?: primitive.content.trim().toDoubleOrNull()
    }

    fun bool(name: String): Boolean? {
        val value = obj[name] ?: return null
        val primitive = value as? JsonPrimitive ?: return null
        return primitive.booleanOrNull ?: when (primitive.content.trim().lowercase()) {
            "true", "1", "yes" -> true
            "false", "0", "no" -> false
            else -> null
        }
    }

    fun list(name: String): List<String>? {
        return when (val value = obj[name]) {
            null, is JsonNull -> null
            is JsonArray -> value.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p !is JsonNull }?.content?.trim()?.takeIf { s -> s.isNotEmpty() } }
            is JsonPrimitive -> value.content.split(',', '，', '、').map { it.trim() }.filter { it.isNotEmpty() }
            else -> null
        }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }

        /** 参数不是合法 JSON 对象时是 null */
        fun parse(raw: String): ToolArgs? {
            val text = raw.trim().ifEmpty { "{}" }
            return runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()?.let { ToolArgs(it) }
        }

        val EMPTY: ToolArgs = ToolArgs(JsonObject(emptyMap()))
    }
}
