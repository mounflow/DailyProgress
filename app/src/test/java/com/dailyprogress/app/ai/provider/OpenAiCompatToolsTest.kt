package com.dailyprogress.app.ai.provider

import com.dailyprogress.app.ai.model.ChatTurn
import com.dailyprogress.app.ai.model.ProviderConfig
import com.dailyprogress.app.ai.model.ToolCall
import com.dailyprogress.app.ai.model.ToolSpec
import com.dailyprogress.app.ai.model.TurnRole
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.internal.closeQuietly
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import java.time.Duration
import java.util.concurrent.TimeUnit

class OpenAiCompatToolsTest {
    @get:Rule val limit: Timeout = Timeout(30, TimeUnit.SECONDS)
    private lateinit var server: MockWebServer
    private val short = AiTimeouts(Duration.ofSeconds(2), Duration.ofSeconds(3), Duration.ofSeconds(5))
    private val tool = ToolSpec("search_entries", "搜索记录", """{"type":"object","properties":{"query":{"type":"string"}},"required":["query"]}""")

    @Before fun start() {
        server = MockWebServer()
        server.start()
    }

    @After fun stop() = server.closeQuietly()

    private fun config(path: String = "/v1") = ProviderConfig(server.url(path).toString(), "sk-test-abc", "m1")
    private fun sse(vararg lines: String) = MockResponse.Builder().setHeader("Content-Type", "text/event-stream").body(lines.joinToString("\n\n", "", "\n\n")).build()
    private fun reply(body: String) = MockResponse.Builder().setHeader("Content-Type", "application/json").body(body).build()
    private fun request(turns: List<ChatTurn>, tools: List<ToolSpec> = listOf(tool)) = ChatRequest("m1", "系统", turns, 0.7, 1500, tools)
    private fun collect(request: ChatRequest, config: ProviderConfig = config()) = runBlocking { OpenAiCompatAdapter(timeouts = short).streamTurn(request, config).toList() }

    @Test fun `streamed tool call arguments are joined by index and tools are sent in the body`() {
        server.enqueue(sse(
            """data: {"choices":[{"delta":{"role":"assistant","tool_calls":[{"index":0,"id":"call_abc","type":"function","function":{"name":"search_entries","arguments":""}}]}}]}""",
            """data: {"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"arguments":"{\"qu"}}]}}]}""",
            """data: {"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"arguments":"ery\":\"malloc\"}"}}]}}]}""",
            """data: {"choices":[{"delta":{},"finish_reason":"tool_calls"}]}""",
            "data: [DONE]",
        ))
        val chunks = collect(request(listOf(ChatTurn(TurnRole.USER, "查一下"))))
        val calls = chunks.filterIsInstance<TurnChunk.ToolCalls>().single().calls
        assertEquals(listOf(ToolCall("call_abc", "search_entries", """{"query":"malloc"}""")), calls)
        assertTrue(chunks.none { it is TurnChunk.Text })
        val body = Json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject
        val sent = body["tools"]!!.jsonArray.single().jsonObject
        assertEquals("function", sent["type"]!!.jsonPrimitive.content)
        val fn = sent["function"]!!.jsonObject
        assertEquals("search_entries", fn["name"]!!.jsonPrimitive.content)
        assertEquals("object", fn["parameters"]!!.jsonObject["type"]!!.jsonPrimitive.content)
    }

    @Test fun `a non-streamed reply can also ask for a tool`() {
        server.enqueue(reply("""{"choices":[{"message":{"role":"assistant","content":null,"tool_calls":[{"id":"c1","type":"function","function":{"name":"read_entry","arguments":"{\"id\":1}"}}]}}]}"""))
        val chunks = collect(request(listOf(ChatTurn(TurnRole.USER, "读一下"))))
        assertEquals(listOf(TurnChunk.ToolCalls(listOf(ToolCall("c1", "read_entry", """{"id":1}""")))), chunks)
    }

    @Test fun `reasoning content is collected and passed back to deepseek with tool calls and tool results`() {
        server.enqueue(sse(
            """data: {"choices":[{"delta":{"reasoning_content":"先"}}]}""",
            """data: {"choices":[{"delta":{"reasoning_content":"想"}}]}""",
            """data: {"choices":[{"delta":{"tool_calls":[{"index":0,"id":"c1","function":{"name":"read_entry","arguments":"{}"}}]}}]}""",
            "data: [DONE]",
        ))
        val first = collect(request(listOf(ChatTurn(TurnRole.USER, "读一下"))))
        assertEquals("先想", first.filterIsInstance<TurnChunk.ToolCalls>().single().reasoning)
        server.takeRequest()

        server.enqueue(sse("""data: {"choices":[{"delta":{"content":"好"}}]}""", "data: [DONE]"))
        val turns = listOf(
            ChatTurn(TurnRole.USER, "读一下"),
            ChatTurn(TurnRole.ASSISTANT, "", toolCalls = listOf(ToolCall("c1", "read_entry", "{}")), reasoning = "先想"),
            ChatTurn(TurnRole.TOOL, "记录内容", toolCallId = "c1"),
        )
        val second = collect(request(turns, tools = emptyList()), config = config(path = "/deepseek/v1"))
        assertEquals(listOf(TurnChunk.Text("好")), second)
        val body = Json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject
        val messages = body["messages"]!!.jsonArray.map { it.jsonObject }
        assertEquals(listOf("system", "user", "assistant", "tool"), messages.map { it["role"]!!.jsonPrimitive.content })
        val assistant = messages[2]
        assertEquals("先想", assistant["reasoning_content"]!!.jsonPrimitive.content)
        assertEquals("c1", assistant["tool_calls"]!!.jsonArray.single().jsonObject["id"]!!.jsonPrimitive.content)
        val toolMessage = messages[3]
        assertEquals("c1", toolMessage["tool_call_id"]!!.jsonPrimitive.content)
        assertEquals("记录内容", toolMessage["content"]!!.jsonPrimitive.content)
        assertNull(body["tools"])
    }

    @Test fun `reasoning content is not sent to other providers`() {
        server.enqueue(sse("""data: {"choices":[{"delta":{"content":"好"}}]}""", "data: [DONE]"))
        collect(request(listOf(
            ChatTurn(TurnRole.USER, "读一下"),
            ChatTurn(TurnRole.ASSISTANT, "", toolCalls = listOf(ToolCall("c1", "read_entry", "{}")), reasoning = "先想"),
            ChatTurn(TurnRole.TOOL, "记录内容", toolCallId = "c1"),
        ), tools = emptyList()))
        val body = Json.parseToJsonElement(server.takeRequest().body!!.utf8()).jsonObject
        val assistant = body["messages"]!!.jsonArray[2].jsonObject
        assertNull(assistant["reasoning_content"])
    }
}
