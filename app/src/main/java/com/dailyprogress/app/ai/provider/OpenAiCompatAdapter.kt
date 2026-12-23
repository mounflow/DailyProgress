package com.dailyprogress.app.ai.provider

import com.dailyprogress.app.ai.model.AiErrorKind
import com.dailyprogress.app.ai.model.AiException
import com.dailyprogress.app.ai.model.ProviderConfig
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

    override fun stream(request: ChatRequest, config: ProviderConfig): Flow<String> = flow {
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
            for (turn in request.turns) add(buildJsonObject { put("role", if (turn.role == TurnRole.USER) "user" else "assistant"); put("content", turn.content) })
        }
        val body = buildJsonObject {
            put("model", request.model)
            put("messages", messages)
            put("stream", stream)
            put("temperature", request.temperature)
            put("max_tokens", request.maxTokens)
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

    /** 读完整个响应体：是事件流就一个事件一个事件地处理，不是就当一个完整的回答 */
    private suspend fun readBody(response: Response, emit: suspend (String) -> Unit) {
        val body = response.body
        if (body.contentType()?.subtype?.contains("event-stream") != true) {
            textOf(body.string())?.let { emit(it) }
            return
        }
        val parser = SseParser()
        val source = body.source()
        while (true) {
            val event = parser.feed(source.readUtf8Line() ?: break) ?: continue
            if (event(event, emit)) return
        }
        parser.end()?.let { event(it, emit) }
    }

    /** 处理一个事件。[DONE] 返回 true */
    private suspend fun event(data: String, emit: suspend (String) -> Unit): Boolean {
        if (data == "[DONE]") return true
        hiddenError(data)?.let { throw it }
        textOf(data)?.let { emit(it) }
        return false
    }

    /** 一个事件或一个完整响应里的文字：流式的在 `choices[0].delta.content`，非流式的在 `choices[0].message.content`。没有就是 null */
    private fun textOf(data: String): String? {
        val root = runCatching { json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return null
        val first = (root["choices"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return null
        val content = (first["delta"] as? JsonObject)?.get("content") ?: (first["message"] as? JsonObject)?.get("content")
        return (content as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotEmpty() }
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
