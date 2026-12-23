package com.dailyprogress.app.ai.provider

import com.dailyprogress.app.ai.model.AiErrorKind
import com.dailyprogress.app.ai.model.AiException
import com.dailyprogress.app.ai.model.ChatTurn
import com.dailyprogress.app.ai.model.ProviderConfig
import com.dailyprogress.app.ai.model.ToolCall
import com.dailyprogress.app.ai.model.TurnRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.util.TreeMap
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException

/**
 * OpenAI 兼容的适配器（架构 7.2、设计文档 6.3）：`POST {baseUrl}/chat/completions`，`Authorization: Bearer`，
 * 流式读 SSE 的 `data` 行里的 `choices[0].delta.content`，`data: [DONE]` 结束。思考内容（`reasoning_content`）不要。
 *
 * 流式请求得到 4xx、又不是认证、限流时，用非流式再请求一次：不带 `/v1` 的兼容端点常常不支持流式。
 * 不记任何日志：请求里有用户的记录和 API Key。
 */
@OptIn(InternalCoroutinesApi::class)
class OpenAiCompatAdapter(baseClient: OkHttpClient = OkHttpClient(), timeouts: AiTimeouts = AiTimeouts()) : ProviderAdapter {
    private val client = baseClient.newBuilder()
        .connectTimeout(timeouts.connect)
        .readTimeout(timeouts.event)
        .callTimeout(timeouts.total)
        .build()
    private val json = Json { ignoreUnknownKeys = true }

    override fun stream(request: ChatRequest, config: ProviderConfig): Flow<String> = textOnly(request, config)

    override fun streamTurn(request: ChatRequest, config: ProviderConfig): Flow<TurnChunk> = flow {
        val streaming = client.newCall(http(request, config, stream = true))
        // 收集一取消就断开连接：不然读会一直等到下一个事件或者读超时
        val watcher = currentCoroutineContext().job.invokeOnCompletion(onCancelling = true, invokeImmediately = true) { streaming.cancel() }
        try {
            streaming.execute().use { response ->
                if (response.isSuccessful) {
                    readBody(response) { emit(it) }
                    return@flow
                }
                val problem = AiException(problemOf(response.code, errorText(response.body.string())))
                // 认证、限流、地址不存在不是“不支持流式”造成的，重试没有意义
                if (response.code !in 400..499 || response.code in NO_RETRY) throw problem
                client.newCall(http(request, config, stream = false)).execute().use { plain ->
                    if (!plain.isSuccessful) throw AiException(problemOf(plain.code, errorText(plain.body.string())))
                    readBody(plain) { emit(it) }
                }
            }
        } catch (e: IOException) {
            // 是被取消才断开的：照常当取消处理，不报成网络出错
            currentCoroutineContext().ensureActive()
            throw AiException(AiErrorKind.NETWORK)
        } finally {
            watcher.dispose()
            streaming.cancel()
        }
    }.flowOn(Dispatchers.IO)

    private val NO_RETRY = setOf(401, 403, 404, 429)

    override suspend fun listModels(config: ProviderConfig): List<String> = withContext(Dispatchers.IO) {
        try {
            client.newCall(modelsRequest(config)).execute().use { response ->
                val body = response.body.string()
                if (!response.isSuccessful) throw AiException(problemOf(response.code, errorText(body)))
                modelsOf(body)
            }
        } catch (e: IOException) {
            currentCoroutineContext().ensureActive()
            throw AiException(AiErrorKind.NETWORK)
        }
    }

    /** `GET {baseUrl}/models`（OpenAI 兼容的模型列表）。地址、密钥坏了和发对话一样报，不冒 IllegalArgumentException */
    private fun modelsRequest(config: ProviderConfig): Request {
        val builder = try {
            Request.Builder()
                .url(config.baseUrl.trim().trimEnd('/') + "/models")
                .get()
                .header("Accept", "application/json")
        } catch (e: IllegalArgumentException) {
            throw AiException(AiErrorKind.NOT_FOUND)
        }
        if (config.apiKey.isNotBlank()) {
            try {
                builder.header("Authorization", "Bearer ${config.apiKey.trim()}")
            } catch (e: IllegalArgumentException) {
                throw AiException(AiErrorKind.AUTH)
            }
        }
        return builder.build()
    }

    /** 响应里 `data` 数组每一项的 `id`。读不出来算服务商出错 */
    private fun modelsOf(body: String): List<String> {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: throw AiException(AiErrorKind.SERVER)
        val data = root["data"] as? JsonArray ?: throw AiException(AiErrorKind.SERVER)
        return data.mapNotNull { item ->
            ((item as? JsonObject)?.get("id") as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
        }.distinct()
    }

    private fun http(request: ChatRequest, config: ProviderConfig, stream: Boolean): Request {
        val messages = buildJsonArray {
            add(buildJsonObject { put("role", "system"); put("content", request.systemPrompt) })
            for (turn in request.turns) add(messageOf(turn, config))
        }
        val body = buildJsonObject {
            put("model", request.model)
            put("messages", messages)
            put("stream", stream)
            put("temperature", request.temperature)
            put("max_tokens", request.maxTokens)
            if (request.tools.isNotEmpty()) {
                put("tools", buildJsonArray {
                    for (tool in request.tools) add(buildJsonObject {
                        put("type", "function")
                        put("function", buildJsonObject {
                            put("name", tool.name)
                            put("description", tool.description)
                            put("parameters", json.parseToJsonElement(tool.parametersJson))
                        })
                    })
                })
            }
        }.toString()
        // 地址或密钥是坏的（比如从备份恢复回来的设置）：OkHttp 会抛 IllegalArgumentException，这里换成正常的错，不让它冒出去崩掉
        val builder = try {
            Request.Builder()
                .url(config.baseUrl.trim().trimEnd('/') + "/chat/completions")
                .post(body.toRequestBody("application/json".toMediaType()))
                .header("Accept", if (stream) "text/event-stream" else "application/json")
        } catch (e: IllegalArgumentException) {
            throw AiException(AiErrorKind.NOT_FOUND)
        }
        // 密钥不是空白才带（架构 7.2）；带换行的密钥会让 OkHttp 拒绝这个头
        if (config.apiKey.isNotBlank()) {
            try {
                builder.header("Authorization", "Bearer ${config.apiKey.trim()}")
            } catch (e: IllegalArgumentException) {
                throw AiException(AiErrorKind.AUTH)
            }
        }
        return builder.build()
    }

    /** 一条消息写成 OpenAI 兼容的格式。带工具调用的助手消息带 tool_calls；DeepSeek 思考模式要求把 reasoning_content 原样传回 */
    private fun messageOf(turn: ChatTurn, config: ProviderConfig): JsonObject = buildJsonObject {
        when (turn.role) {
            TurnRole.USER -> { put("role", "user"); put("content", turn.content) }
            TurnRole.TOOL -> {
                put("role", "tool")
                put("tool_call_id", turn.toolCallId ?: "")
                put("content", turn.content)
            }
            TurnRole.ASSISTANT -> {
                put("role", "assistant")
                if (turn.toolCalls.isEmpty()) {
                    put("content", turn.content)
                } else {
                    if (turn.content.isBlank()) put("content", null as String?) else put("content", turn.content)
                    put("tool_calls", buildJsonArray {
                        for (call in turn.toolCalls) add(buildJsonObject {
                            put("id", call.id)
                            put("type", "function")
                            put("function", buildJsonObject { put("name", call.name); put("arguments", call.arguments) })
                        })
                    })
                    if (turn.reasoning != null && config.baseUrl.contains("deepseek", ignoreCase = true)) put("reasoning_content", turn.reasoning)
                }
            }
        }
    }

    /** 读完整个响应体：是事件流就一个事件一个事件地处理，不是就当一个完整的回答 */
    private suspend fun readBody(response: Response, emit: suspend (TurnChunk) -> Unit) {
        val body = response.body
        val calls = ToolAccumulator()
        if (body.contentType()?.subtype?.contains("event-stream") != true) {
            val data = body.string()
            hiddenError(data)?.let { throw it }
            fullResponse(data, emit)
            return
        }
        val parser = SseParser()
        val source = body.source()
        suspend fun handle(data: String): Boolean {
            if (data == "[DONE]") return true
            hiddenError(data)?.let { throw it }
            val root = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return false
            val first = (root["choices"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return false
            val delta = first["delta"] as? JsonObject
            if (delta != null) {
                (delta["content"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotEmpty() }?.let { emit(TurnChunk.Text(it)) }
                calls.addReasoning((delta["reasoning_content"] as? JsonPrimitive)?.takeIf { it.isString }?.content)
                calls.addDelta(delta)
            } else {
                val message = first["message"] as? JsonObject
                if (message != null) {
                    (message["content"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotEmpty() }?.let { emit(TurnChunk.Text(it)) }
                    calls.addReasoning((message["reasoning_content"] as? JsonPrimitive)?.takeIf { it.isString }?.content)
                    calls.addFull(message["tool_calls"] as? JsonArray)
                }
            }
            return false
        }
        var done = false
        while (true) {
            val event = parser.feed(source.readUtf8Line() ?: break) ?: continue
            if (handle(event)) { done = true; break }
        }
        if (!done) parser.end()?.let { handle(it) }
        val toolCalls = calls.list()
        if (toolCalls.isNotEmpty()) emit(TurnChunk.ToolCalls(toolCalls, if (calls.sawReasoning) calls.reasoningOrNull() else null))
    }

    private suspend fun fullResponse(data: String, emit: suspend (TurnChunk) -> Unit) {
        val root = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return
        val first = (root["choices"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return
        val message = first["message"] as? JsonObject ?: return
        (message["content"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotEmpty() }?.let { emit(TurnChunk.Text(it)) }
        val calls = ToolAccumulator()
        calls.addReasoning((message["reasoning_content"] as? JsonPrimitive)?.takeIf { it.isString }?.content)
        calls.addFull(message["tool_calls"] as? JsonArray)
        val list = calls.list()
        if (list.isNotEmpty()) emit(TurnChunk.ToolCalls(list, calls.reasoningOrNull()))
    }

    /** 收集流式返回的工具调用：同一个 index 的 id、name、arguments 拼在一起 */
    private class ToolAccumulator {
        private class Builder {
            var id: String = ""
            var name: String = ""
            val arguments = StringBuilder()
        }
        private val builders = TreeMap<Int, Builder>()
        private val reasoning = StringBuilder()
        var sawReasoning = false
            private set

        fun addReasoning(chunk: String?) {
            if (chunk != null) { sawReasoning = true; reasoning.append(chunk) }
        }

        /** 流式 delta 里的 tool_calls（按 index 累积） */
        fun addDelta(delta: JsonObject) {
            val array = delta["tool_calls"] as? JsonArray ?: return
            array.forEachIndexed { position, element ->
                val item = element as? JsonObject ?: return@forEachIndexed
                val index = (item["index"] as? JsonPrimitive)?.content?.toIntOrNull() ?: position
                val builder = builders.getOrPut(index) { Builder() }
                (item["id"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotEmpty() }?.let { if (builder.id.isEmpty()) builder.id = it }
                val function = item["function"] as? JsonObject ?: return@forEachIndexed
                (function["name"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotEmpty() }?.let { chunk ->
                    if (builder.name.isEmpty()) builder.name = chunk
                    else if (chunk != builder.name && !builder.name.endsWith(chunk)) builder.name += chunk
                }
                (function["arguments"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.let { builder.arguments.append(it) }
            }
        }

        /** message.tool_calls 里完整的工具调用 */
        fun addFull(array: JsonArray?) {
            array?.forEachIndexed { position, element ->
                val item = element as? JsonObject ?: return@forEachIndexed
                val builder = builders.getOrPut(position) { Builder() }
                (item["id"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotEmpty() }?.let { builder.id = it }
                val function = item["function"] as? JsonObject ?: return@forEachIndexed
                (function["name"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.let { builder.name = it }
                (function["arguments"] as? JsonPrimitive)?.let { arg -> if (arg.isString) builder.arguments.append(arg.content) }
            }
        }

        fun list(): List<ToolCall> = builders.values.filter { it.name.isNotBlank() }.mapIndexed { position, b ->
            ToolCall(b.id.ifEmpty { "call_$position" }, b.name.trim(), b.arguments.toString())
        }

        fun reasoningOrNull(): String? = reasoning.toString().takeIf { sawReasoning && it.isNotEmpty() }
    }

    /** 错误藏在 200 响应里：`{"error": …}` */
    private fun hiddenError(data: String): AiException? {
        val root = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return null
        return if (root.containsKey("error")) AiException(problemOf(null, errorText(data))) else null
    }

    /** 响应体里 `error` 的 message、code、type，连成一段小写，用来认是哪一种错。不是 JSON 就用原文的前 500 个字 */
    private fun errorText(body: String): String {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return body.take(500)
        val error = root["error"]
        val parts = when (error) {
            is JsonObject -> listOf("message", "code", "type").mapNotNull { (error[it] as? JsonPrimitive)?.content }
            is JsonPrimitive -> listOf(error.content)
            else -> emptyList()
        }
        return parts.joinToString(" ")
    }

    private val MODEL_WORDS = listOf("model_not_found", "model not exist", "does not exist", "模型不存在", "no such model")
    private val LENGTH_WORDS = listOf("context_length", "context length", "context window", "maximum context", "输入长度", "上下文")

    /** 认错（设计文档 6.6）。[status] 是 null 表示藏在 200 响应里的错。先查“地址或模型不存在”，再查“超出模型上下文” */
    internal fun problemOf(status: Int?, text: String): AiErrorKind {
        val lower = text.lowercase()
        fun mentions(words: List<String>) = words.any { lower.contains(it) }
        return when (status) {
            401, 403 -> AiErrorKind.AUTH
            429 -> AiErrorKind.RATE_LIMITED
            404 -> AiErrorKind.NOT_FOUND
            400, null -> when {
                mentions(MODEL_WORDS) -> AiErrorKind.NOT_FOUND
                mentions(LENGTH_WORDS) -> AiErrorKind.TOO_LONG
                else -> AiErrorKind.SERVER
            }
            else -> AiErrorKind.SERVER
        }
    }
}
