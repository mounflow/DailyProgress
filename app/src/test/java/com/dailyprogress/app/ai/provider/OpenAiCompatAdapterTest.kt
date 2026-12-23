package com.dailyprogress.app.ai.provider

import com.dailyprogress.app.ai.model.AiErrorKind
import com.dailyprogress.app.ai.model.AiException
import com.dailyprogress.app.ai.model.ChatTurn
import com.dailyprogress.app.ai.model.ProviderConfig
import com.dailyprogress.app.ai.model.TurnRole
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.internal.closeQuietly
import okio.ByteString.Companion.toByteString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import java.io.IOException
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** 用本机的假服务器测适配器（设计文档决定 18：真实的调用验证不了）。这里跑的是真线程、真超时，所以超时的值给得很小 */
class OpenAiCompatAdapterTest {
    @get:Rule val limit: Timeout = Timeout(30, TimeUnit.SECONDS)
    private lateinit var server: MockWebServer
    private val short = AiTimeouts(Duration.ofSeconds(2), Duration.ofMillis(300), Duration.ofMillis(600))
    private val request = ChatRequest(
        "m1", "系统提示词", listOf(ChatTurn(TurnRole.USER, "你好"), ChatTurn(TurnRole.ASSISTANT, "嗨"), ChatTurn(TurnRole.USER, "再见")), 0.7, 1500,
    )

    @Before fun start() {
        server = MockWebServer()
        server.start()
    }

    @After fun stop() = server.closeQuietly()

    private fun config(path: String = "/v1", key: String = "sk-test-abc") = ProviderConfig(server.url(path).toString(), key, "m1")
    private fun sse(vararg lines: String) = MockResponse.Builder().setHeader("Content-Type", "text/event-stream").body(lines.joinToString("\n\n", "", "\n\n")).build()
    /** 慢慢给的响应体。假服务器（5.5.1）限速时连请求体也照着限速读，所以让它别读请求体，不然响应开头就被拖住 */
    private fun paced(body: String, bytes: Long, period: Long, unit: TimeUnit) = MockResponse.Builder().setHeader("Content-Type", "text/event-stream").body(body).throttleBody(bytes, period, unit).doNotReadRequestBody().build()
    private fun delta(text: String) = """data: {"choices":[{"delta":{"content":"$text"}}]}"""
    private fun reply(code: Int, body: String) = MockResponse.Builder().code(code).setHeader("Content-Type", "application/json").body(body).build()
    private fun collect(adapter: ProviderAdapter = OpenAiCompatAdapter(timeouts = short), config: ProviderConfig = config()) =
        runBlocking { adapter.stream(request, config).toList() }

    /** 发一次请求，把它抛出来的错交出来 */
    private fun failure(): AiException = try {
        collect()
        throw AssertionError("应该出错")
    } catch (e: AiException) {
        e
    }
    private fun failureOf(response: MockResponse): AiException {
        server.enqueue(response)
        return failure()
    }

    @Test fun `the request goes to chat completions with a bearer token`() {
        server.enqueue(sse(delta("好")))
        assertEquals(listOf("好"), collect(config = config(path = "/v1/")))
        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("/v1/chat/completions", recorded.target)
        assertEquals("Bearer sk-test-abc", recorded.headers["Authorization"])
        val body = kotlinx.serialization.json.Json.parseToJsonElement(recorded.body!!.utf8()).jsonObject
        assertEquals("m1", body["model"]!!.jsonPrimitive.content)
        assertEquals(true, body["stream"]!!.jsonPrimitive.boolean)
        assertEquals(0.7, body["temperature"]!!.jsonPrimitive.double, 0.0)
        assertEquals(1500, body["max_tokens"]!!.jsonPrimitive.int)
        val messages = body["messages"]!!.jsonArray
        assertEquals(listOf("system", "user", "assistant", "user"), messages.map { it.jsonObject["role"]!!.jsonPrimitive.content })
        assertEquals("系统提示词", messages[0].jsonObject["content"]!!.jsonPrimitive.content)
        assertEquals("再见", messages[3].jsonObject["content"]!!.jsonPrimitive.content)
        assertNull(body["response_format"])
    }

    @Test fun `a blank key sends no authorization header`() {
        server.enqueue(sse(delta("好")))
        collect(config = config(key = " "))
        assertNull(server.takeRequest().headers["Authorization"])
    }

    @Test fun `deltas arrive in order and done ends the stream`() {
        server.enqueue(
            sse(
                """data: {"choices":[{"delta":{"reasoning_content":"想"}}]}""",
                delta("你"),
                """data: {"choices":[{"delta":{}}]}""",
                delta("好"),
                "data: [DONE]",
                delta("不该出现"),
            ),
        )
        assertEquals(listOf("你", "好"), collect())
    }

    @Test fun `a body that trickles in is still read whole`() {
        // Review Focus 1：一行字被拆成很多小段传过来（每 10 毫秒 7 个字节），拼完整了才解析
        val line = delta("字".repeat(60))
        server.enqueue(paced("$line\n\n", 7, 10, TimeUnit.MILLISECONDS))
        val patient = OpenAiCompatAdapter(timeouts = AiTimeouts(Duration.ofSeconds(2), Duration.ofSeconds(5), Duration.ofSeconds(20)))
        assertEquals(listOf("字".repeat(60)), runBlocking { patient.stream(request, config()).toList() })
    }

    @Test fun `reasoning content, empty deltas and usage chunks are skipped`() {
        server.enqueue(
            sse(
                ": keep-alive", "event: message", """data: {"choices":[{"delta":{"reasoning_content":"让我想想"}}]}""",
                """data: {"choices":[],"usage":{"total_tokens":12}}""", "data: 不是 JSON", """data: {"choices":[{"delta":{"content":""}}]}""",
                delta("答"), "data: [DONE]",
            ),
        )
        assertEquals(listOf("答"), collect())
    }

    @Test fun `an error hidden in a 200 response is reported`() {
        assertEquals(AiErrorKind.NOT_FOUND, failureOf(sse("""data: {"error": {"message": "Model Not Exist", "code": "1004"}}""")).kind)
        assertEquals(AiErrorKind.TOO_LONG, failureOf(sse("""data: {"error": {"message": "prompt is too long: context_length_exceeded"}}""")).kind)
        assertEquals(AiErrorKind.SERVER, failureOf(sse("""data: {"error": {"message": "system is busy", "code": "500"}}""")).kind)
    }

    @Test fun `statuses map to error kinds`() {
        fun error(message: String, code: String? = null) = """{"error": {"message": "$message"${code?.let { ", \"code\": \"$it\"" } ?: ""}}}"""
        val cases = listOf(
            Triple(401, error("Invalid Authentication"), AiErrorKind.AUTH),
            Triple(403, error("no permission"), AiErrorKind.AUTH),
            Triple(429, error("Rate limit reached"), AiErrorKind.RATE_LIMITED),
            Triple(404, error("Not Found"), AiErrorKind.NOT_FOUND),
            Triple(500, error("internal error"), AiErrorKind.SERVER),
            Triple(503, error("overloaded"), AiErrorKind.SERVER),
            // OpenAI 的说法
            Triple(400, error("The model 'x' does not exist", "model_not_found"), AiErrorKind.NOT_FOUND),
            // 智谱的说法
            Triple(400, error("模型不存在，请检查模型代码", "1211"), AiErrorKind.NOT_FOUND),
            // DeepSeek 的说法
            Triple(400, error("Model Not Exist"), AiErrorKind.NOT_FOUND),
            Triple(400, error("This model's maximum context length is 65536 tokens", "context_length_exceeded"), AiErrorKind.TOO_LONG),
            Triple(400, error("模型输入长度超限", "1261"), AiErrorKind.TOO_LONG),
            Triple(400, error("bad request"), AiErrorKind.SERVER),
            Triple(400, "", AiErrorKind.SERVER),
            Triple(422, error("unprocessable"), AiErrorKind.SERVER),
        )
        for ((code, body, kind) in cases) {
            // 除认证、限流、地址不存在以外的 4xx 会用非流式再请求一次，所以排两个
            val retried = code in 400..499 && code !in setOf(401, 403, 404, 429)
            repeat(if (retried) 2 else 1) { server.enqueue(reply(code, body)) }
            assertEquals("$code $body", kind, failure().kind)
        }
    }

    @Test fun `a 4xx on the streaming call is retried once without streaming`() {
        server.enqueue(reply(400, """{"error": {"message": "stream is not supported"}}"""))
        server.enqueue(reply(200, """{"choices":[{"message":{"content":"非流式的回答"}}]}"""))
        assertEquals(listOf("非流式的回答"), collect())
        fun streamed() = kotlinx.serialization.json.Json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject["stream"]!!.jsonPrimitive.boolean
        assertEquals(true, streamed())
        assertEquals(false, streamed())
    }

    /** 回 [code] 的响应。后面排一个正常的响应：要是重试了，就会被读到，请求数也就不是 1 */
    private fun notRetried(code: Int, kind: AiErrorKind) {
        server.enqueue(reply(code, """{"error": {"message": "x"}}"""))
        server.enqueue(sse(delta("重试才会读到")))
        assertEquals(kind, failure().kind)
        assertEquals("重试了", 1, server.requestCount)
    }

    @Test fun `authentication errors are not retried`() = notRetried(401, AiErrorKind.AUTH)
    @Test fun `permission errors are not retried`() = notRetried(403, AiErrorKind.AUTH)
    @Test fun `rate limits are not retried`() = notRetried(429, AiErrorKind.RATE_LIMITED)
    @Test fun `server errors are not retried`() = notRetried(500, AiErrorKind.SERVER)
    @Test fun `a wrong address is not retried`() = notRetried(404, AiErrorKind.NOT_FOUND)

    @Test fun `timeouts are reported as network trouble`() {
        // 第一个流事件一直不来
        fun elapsed(response: MockResponse): Pair<AiErrorKind, Duration> {
            val started = System.nanoTime()
            val failure = failureOf(response)
            return failure.kind to Duration.ofNanos(System.nanoTime() - started)
        }
        fun Duration.between(low: Long, high: Long) = toMillis() >= low && toMillis() < high
        // 第一个流事件一直不来（等第一个事件也是 60 秒的超时，这里是 300 毫秒）
        val (firstKind, firstTime) = elapsed(MockResponse.Builder().onResponseStart(SocketEffect.Stall).build())
        assertEquals(AiErrorKind.NETWORK, firstKind)
        assertTrue("用了 $firstTime", firstTime.between(150, 550))
        // 来了一段，第二段 600 毫秒以后才到：读到一半空了 300 毫秒就断，不是等到总时长 600 毫秒
        val (idleKind, idleTime) = elapsed(paced(delta("一") + "\n\n" + delta("二"), 50, 600, TimeUnit.MILLISECONDS))
        assertEquals(AiErrorKind.NETWORK, idleKind)
        assertTrue("用了 $idleTime", idleTime.between(150, 550))
        // 每 200 毫秒来一个字节，读超时（300 毫秒）碰不到：到点是总时长（600 毫秒）
        val (slowKind, slowTime) = elapsed(paced("x".repeat(10), 1, 200, TimeUnit.MILLISECONDS))
        assertEquals(AiErrorKind.NETWORK, slowKind)
        assertTrue("用了 $slowTime", slowTime.between(450, 3_000))
    }

    @Test fun `a last event without a blank line, and windows line breaks, still come through`() {
        // 流到最后一个事件就断了，没有空行收尾
        server.enqueue(MockResponse.Builder().setHeader("Content-Type", "text/event-stream").body(delta("尾") + "\n").build())
        assertEquals(listOf("尾"), collect())
        server.enqueue(MockResponse.Builder().setHeader("Content-Type", "text/event-stream").body(delta("甲") + "\r\n\r\n" + "data: [DONE]\r\n\r\n").build())
        assertEquals(listOf("甲"), collect())
    }

    @Test fun `cancelling the collection is a cancellation, not a network error`() {
        // 读到一半被取消（比如用户离开了页面）：断开连接读会报错，但这次取消不能变成“网络出错”冒出来
        val opening = delta("一") + "\n\n"
        server.enqueue(paced(opening + delta("二") + "\n\n", opening.toByteArray().size.toLong(), 5, TimeUnit.SECONDS))
        val outcome = runBlocking {
            try {
                withTimeout(150) { OpenAiCompatAdapter(timeouts = short).stream(request, config()).collect() }
                null
            } catch (e: Throwable) {
                e
            }
        }
        assertTrue("得到了 $outcome", outcome is TimeoutCancellationException)
    }

    @Test fun `stopping the collection closes the connection`() {
        // 第二个事件 5 秒以后才来。只拿第一段就停：连接要马上断开，不是等到读超时
        val opening = delta("一") + "\n\n"
        server.enqueue(paced(opening + delta("二") + "\n\n", opening.toByteArray().size.toLong(), 5, TimeUnit.SECONDS))
        val ended = CountDownLatch(1)
        val watching = OkHttpClient.Builder().eventListener(object : EventListener() {
            override fun callEnd(call: Call) = ended.countDown()
            override fun callFailed(call: Call, ioe: IOException) = ended.countDown()
        }).build()
        val first = runBlocking { withTimeout(2_000) { OpenAiCompatAdapter(watching, short).stream(request, config()).take(1).toList() } }
        assertEquals(listOf("一"), first)
        assertTrue("连接没有断开", ended.await(2, TimeUnit.SECONDS))
    }

    @Test fun `a malformed base url is reported as a wrong address, not a crash`() {
        val adapter = OpenAiCompatAdapter(timeouts = short)
        for (url in listOf("https://a b/v1", "https://a:abc/v1", "not a url")) {
            val e = try {
                collect(adapter, ProviderConfig(url, "sk-test-abc", "m1"))
                throw AssertionError("应该出错：$url")
            } catch (e: AiException) {
                e
            }
            assertEquals(url, AiErrorKind.NOT_FOUND, e.kind)
        }
    }

    @Test fun `a key with a line break is reported as an invalid key, not a crash`() {
        val adapter = OpenAiCompatAdapter(timeouts = short)
        val e = try {
            collect(adapter, ProviderConfig(server.url("/v1").toString(), "sk-test\nX-Evil: 1", "m1"))
            throw AssertionError("应该出错")
        } catch (e: AiException) {
            e
        }
        assertEquals(AiErrorKind.AUTH, e.kind)
    }

    @Test fun `models come from the models endpoint with the bearer token`() {
        server.enqueue(reply(200, """{"object":"list","data":[{"id":"deepseek-flash","object":"model"},{"id":"deepseek-v4-pro"},{"id":" "},{"id":"deepseek-flash"},{"name":"no id"}]}"""))
        val ids = runBlocking { OpenAiCompatAdapter(timeouts = short).listModels(config(path = "/v1/")) }
        assertEquals(listOf("deepseek-flash", "deepseek-v4-pro"), ids)
        val recorded = server.takeRequest()
        assertEquals("GET", recorded.method)
        assertEquals("/v1/models", recorded.target)
        assertEquals("Bearer sk-test-abc", recorded.headers["Authorization"])
    }

    @Test fun `a model list that fails is reported like any other failure`() {
        server.enqueue(reply(401, """{"error":{"message":"bad key"}}"""))
        val e = try {
            runBlocking { OpenAiCompatAdapter(timeouts = short).listModels(config()) }
            throw AssertionError("应该出错")
        } catch (e: AiException) {
            e
        }
        assertEquals(AiErrorKind.AUTH, e.kind)
    }

    @Test fun `a model list that is not a list is a server problem`() {
        for (body in listOf("not json", """{"data":"x"}""", """{"object":"list"}""")) {
            server.enqueue(reply(200, body))
            val e = try {
                runBlocking { OpenAiCompatAdapter(timeouts = short).listModels(config()) }
                throw AssertionError("应该出错：$body")
            } catch (e: AiException) {
                e
            }
            assertEquals(body, AiErrorKind.SERVER, e.kind)
        }
    }

    @Test fun `a malformed base url or key is reported when listing models too`() {
        val adapter = OpenAiCompatAdapter(timeouts = short)
        val bad = try {
            runBlocking { adapter.listModels(ProviderConfig("https://a b/v1", "sk-test-abc", "m1")) }
            throw AssertionError("应该出错")
        } catch (e: AiException) {
            e
        }
        assertEquals(AiErrorKind.NOT_FOUND, bad.kind)
        val key = try {
            runBlocking { adapter.listModels(ProviderConfig(server.url("/v1").toString(), "sk-test\nX-Evil: 1", "m1")) }
            throw AssertionError("应该出错")
        } catch (e: AiException) {
            e
        }
        assertEquals(AiErrorKind.AUTH, key.kind)
    }
}
