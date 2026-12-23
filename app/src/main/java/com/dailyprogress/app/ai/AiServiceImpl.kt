package com.dailyprogress.app.ai

import com.dailyprogress.app.ai.context.ContextBuilder
import com.dailyprogress.app.ai.model.AiErrorKind
import com.dailyprogress.app.ai.model.AiEvent
import com.dailyprogress.app.ai.model.AiException
import com.dailyprogress.app.ai.model.AiMode
import com.dailyprogress.app.ai.model.AiRequest
import com.dailyprogress.app.ai.model.ContextItem
import com.dailyprogress.app.ai.model.ChatTurn
import com.dailyprogress.app.ai.model.ProviderConfig
import com.dailyprogress.app.ai.model.ToolCall
import com.dailyprogress.app.ai.model.ToolSpec
import com.dailyprogress.app.ai.model.TurnRole
import com.dailyprogress.app.ai.prompt.PromptManager
import com.dailyprogress.app.ai.provider.ChatRequest
import com.dailyprogress.app.ai.provider.ProviderAdapter
import com.dailyprogress.app.ai.provider.TurnChunk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.time.Duration

/**
 * [AiService] 的实现：提示词、资料打包都做好交给适配器，把增量变成事件（架构 7.1 的五步）。
 * 对话里的出错都用 [AiEvent.Failed] 交出去，不往上抛；取消照常往上走。
 */
class AiServiceImpl(private val adapter: ProviderAdapter) : AiService {

    override fun chat(request: AiRequest, config: ProviderConfig): Flow<AiEvent> = flow {
        val (temperature, maxTokens) = PromptManager.generation(request.mode)
        val entries = request.context.count { it is ContextItem.Entry }
        val http = ChatRequest(
            config.model, PromptManager.systemPrompt(request.mode, entries, request.organizeType),
            ContextBuilder.prepare(request).turns, temperature, maxTokens,
        )
        var started = false
        val text = StringBuilder()
        try {
            adapter.stream(http, config).collect { delta ->
                text.append(delta)
                if (!started) {
                    started = true
                    emit(AiEvent.Start)
                }
                emit(AiEvent.Delta(delta))
            }
            emit(if (text.isEmpty()) AiEvent.Failed(AiException(AiErrorKind.EMPTY)) else AiEvent.Complete)
        } catch (e: AiException) {
            emit(AiEvent.Failed(e))
        }
    }

    override fun chatWithTools(
        request: AiRequest,
        config: ProviderConfig,
        tools: List<ToolSpec>,
        execute: suspend (ToolCall) -> String,
    ): Flow<AiEvent> = flow {
        val (temperature, maxTokens) = PromptManager.generation(request.mode)
        val entries = request.context.count { it is ContextItem.Entry }
        val system = PromptManager.systemPrompt(request.mode, entries, request.organizeType)
        val turns = ContextBuilder.prepare(request).turns.toMutableList()
        var started = false
        val text = StringBuilder()
        try {
            for (round in 0..MAX_TOOL_ROUNDS) {
                val http = ChatRequest(
                    config.model, system, turns.toList(), temperature, maxTokens,
                    if (round < MAX_TOOL_ROUNDS) tools else emptyList(),
                )
                text.setLength(0)
                var calls: List<ToolCall> = emptyList()
                var reasoning: String? = null
                var streamed = false
                adapter.streamTurn(http, config).collect { chunk ->
                    when (chunk) {
                        is TurnChunk.Text -> {
                            text.append(chunk.text)
                            streamed = true
                            if (!started) {
                                started = true
                                emit(AiEvent.Start)
                            }
                            emit(AiEvent.Delta(chunk.text))
                        }
                        is TurnChunk.ToolCalls -> {
                            calls = chunk.calls
                            reasoning = chunk.reasoning
                        }
                    }
                }
                if (calls.isEmpty()) {
                    emit(if (text.isEmpty()) AiEvent.Failed(AiException(AiErrorKind.EMPTY)) else AiEvent.Complete)
                    return@flow
                }
                // 这一轮模型是在要工具：刚才如果流出了字不算数，让界面清掉
                if (streamed) {
                    text.setLength(0)
                    emit(AiEvent.ResetText)
                }
                turns += ChatTurn(TurnRole.ASSISTANT, text.toString(), toolCalls = calls, reasoning = reasoning)
                for (call in calls) {
                    val result = try {
                        execute(call)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        "工具执行出错：" + (e.message ?: e.javaClass.simpleName)
                    }
                    turns += ChatTurn(TurnRole.TOOL, result, toolCallId = call.id)
                }
            }
            emit(AiEvent.Failed(AiException(AiErrorKind.SERVER)))
        } catch (e: AiException) {
            emit(AiEvent.Failed(e))
        }
    }

    override suspend fun completeText(request: AiRequest, config: ProviderConfig): String {
        val text = StringBuilder()
        collectAll(request, config) { text.append(it) }
        if (text.isEmpty()) throw AiException(AiErrorKind.EMPTY)
        return text.toString()
    }

    override suspend fun listModels(config: ProviderConfig): List<String> = adapter.listModels(config)

    override suspend fun ping(config: ProviderConfig): Duration {
        val started = System.nanoTime()
        // 一条极短的请求：通不通、多久。回的是什么不要紧
        collectAll(AiRequest(AiMode.COACH, PING), config) { }
        return Duration.ofNanos(System.nanoTime() - started)
    }

    private suspend fun collectAll(request: AiRequest, config: ProviderConfig, onText: (String) -> Unit) {
        val (temperature, maxTokens) = PromptManager.generation(request.mode)
        // 这里只有关键词、计划建议和测试连接（ping 借 COACH 的模式）。测试连接只要极短：temperature 也用 0.1，不用 0——
        // 智谱的 temperature 区间不含 0（设计文档决定 6）
        val ping = request.mode == AiMode.COACH
        val http = ChatRequest(
            config.model, PromptManager.systemPrompt(request.mode, 0), ContextBuilder.prepare(request).turns,
            if (ping) 0.1 else temperature, if (ping) 16 else maxTokens,
        )
        adapter.stream(http, config).collect { onText(it) }
    }

    private companion object {
        const val PING = "Reply with OK."
        /** 一次对话里最多连着让模型调几轮工具；再多就强制它回答 */
        const val MAX_TOOL_ROUNDS = 5
    }
}
