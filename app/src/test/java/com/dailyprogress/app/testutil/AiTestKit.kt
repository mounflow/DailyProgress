package com.dailyprogress.app.testutil

import com.dailyprogress.app.ai.AiService
import com.dailyprogress.app.ai.model.AiErrorKind
import com.dailyprogress.app.ai.model.AiEvent
import com.dailyprogress.app.ai.model.AiException
import com.dailyprogress.app.ai.model.AiMode
import com.dailyprogress.app.ai.model.AiRequest
import com.dailyprogress.app.ai.model.ProviderConfig
import com.dailyprogress.app.ai.model.ToolCall
import com.dailyprogress.app.ai.model.ToolSpec
import com.dailyprogress.app.data.security.KeyProvider
import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.domain.model.AiProvider
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import java.time.Clock
import java.time.Duration
import javax.crypto.spec.SecretKeySpec

/** 测试里固定的 AES 密钥。Android Keystore 在 JVM 上没有 */
fun fixedKey(): KeyProvider = KeyProvider { SecretKeySpec(ByteArray(32) { (it * 13 + 5).toByte() }, "AES") }

/** 按剧本回话的假服务商：记下每一次请求；可以流到一半卡住等取消；可以出错 */
class FakeAiService : AiService {
    val calls = mutableListOf<Pair<AiRequest, ProviderConfig>>()
    private class Text(val value: String)
    private class Hang(val partial: String)
    private class Cut(val partial: String, val error: AiException)
    private val script = ArrayDeque<Any>()

    /** 下一次请求分两段回这段文字 */
    fun text(text: String) = script.addLast(Text(text))

    /** 下一次请求回这几个字以后一直等着，直到被取消 */
    fun hang(partial: String) = script.addLast(Hang(partial))

    /** 下一次请求直接出错 */
    fun fail(error: AiException) = script.addLast(error)

    /** 下一次请求回这几个字以后出错 */
    fun cut(partial: String, error: AiException) = script.addLast(Cut(partial, error))

    var pingError: AiException? = null
    var pingTime: Duration = Duration.ofMillis(120)

    /** 设了以后“测试连接”走这里（想让它一直等着的时候用） */
    var pingOverride: (suspend () -> Duration)? = null

    /** “获取模型列表”回哪些、要不要出错、每次问的时候用的配置 */
    var models: List<String> = listOf("m1", "m2")
    var modelsError: AiException? = null
    var modelsOverride: (suspend () -> List<String>)? = null
    val modelCalls = mutableListOf<ProviderConfig>()

    /** 正在等着的请求数 */
    val hanging = MutableStateFlow(0)

    /** 带工具的对话走这里：能拿到工具列表和执行器，自己把事件放进 out（没设就退化成普通 chat） */
    var toolRun: (suspend (List<ToolSpec>, suspend (ToolCall) -> String, MutableList<AiEvent>) -> Unit)? = null
    val lastTools = mutableListOf<ToolSpec>()

    override fun chatWithTools(request: AiRequest, config: ProviderConfig, tools: List<ToolSpec>, execute: suspend (ToolCall) -> String): Flow<AiEvent> = flow {
        val run = toolRun
        if (run == null) {
            emitAll(chat(request, config))
            return@flow
        }
        calls += request to config
        lastTools.clear()
        lastTools += tools
        val out = mutableListOf<AiEvent>()
        run(tools, execute, out)
        out.forEach { emit(it) }
    }

    override fun chat(request: AiRequest, config: ProviderConfig): Flow<AiEvent> = flow {
        calls += request to config
        when (val step = script.removeFirstOrNull()) {
            is AiException -> throw step
            is Cut -> {
                if (step.partial.isNotEmpty()) {
                    emit(AiEvent.Start)
                    emit(AiEvent.Delta(step.partial))
                }
                emit(AiEvent.Failed(step.error))
            }
            is Hang -> {
                if (step.partial.isNotEmpty()) {
                    emit(AiEvent.Start)
                    emit(AiEvent.Delta(step.partial))
                }
                hanging.value++
                try {
                    awaitCancellation()
                } finally {
                    hanging.value--
                }
            }
            else -> {
                // 没有剧本就回一句“好的”
                val text = (step as? Text)?.value ?: "好的"
                if (text.isEmpty()) {
                    emit(AiEvent.Failed(AiException(AiErrorKind.EMPTY)))
                    return@flow
                }
                emit(AiEvent.Start)
                emit(AiEvent.Delta(text.substring(0, half(text))))
                emit(AiEvent.Delta(text.substring(half(text))))
                emit(AiEvent.Complete)
            }
        }
    }

    override suspend fun completeText(request: AiRequest, config: ProviderConfig): String {
        val text = StringBuilder()
        var failed: AiEvent.Failed? = null
        chat(request, config).collect {
            if (it is AiEvent.Delta) text.append(it.text)
            if (it is AiEvent.Failed) failed = it
        }
        failed?.let { throw it.error }
        if (text.isEmpty()) throw AiException(AiErrorKind.EMPTY)
        return text.toString()
    }

    override suspend fun listModels(config: ProviderConfig): List<String> {
        modelCalls += config
        modelsOverride?.let { return it() }
        modelsError?.let { throw it }
        return models
    }

    override suspend fun ping(config: ProviderConfig): Duration {
        calls += AiRequest(AiMode.COACH, "Reply with OK.") to config
        pingOverride?.let { return it() }
        pingError?.let { throw it }
        return pingTime
    }

    private fun half(text: String) = text.offsetByCodePoints(0, text.codePointCount(0, text.length) / 2)
}

/** 内存数据库 + 设置 + 一家配置好的服务商（模型 m1、m2，当前 m1）+ 假服务商 */
suspend fun createAiContainer(
    clock: Clock,
    ai: FakeAiService = FakeAiService(),
    withProvider: Boolean = true,
    key: KeyProvider = fixedKey(),
): AppContainer {
    val container = createTestContainer(clock, keyProvider = key, aiService = ai)
    if (withProvider) {
        container.aiConfigRepository.saveProvider(
            AiProvider(name = "测试服务商", baseUrl = "https://ai.example/v1", models = listOf("m1", "m2"), defaultModel = "m1", hasKey = false, createdAt = clock.instant()),
            "sk-test-123",
        )
    }
    return container
}
