package com.dailyprogress.app.domain.usecase.ai

import com.dailyprogress.app.ai.model.AiErrorKind
import com.dailyprogress.app.ai.model.AiException
import com.dailyprogress.app.di.AppContainer
import com.dailyprogress.app.testutil.FakeAiService
import com.dailyprogress.app.testutil.MainDispatcherRule
import com.dailyprogress.app.testutil.MutableClock
import com.dailyprogress.app.testutil.createAiContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class RelatedKeywordsTest {
    @get:Rule val main = MainDispatcherRule()
    private val clock = MutableClock(Instant.parse("2026-12-21T08:00:00Z"))

    @Test fun `the setting needs ai and the switch`() = runTest(main.dispatcher) {
        val container = createAiContainer(clock)
        val bare = createAiContainer(clock, withProvider = false)
        try {
            val setting = container.relatedKeywords.observeSetting().first()
            assertEquals(RelatedKeywords.Setting(enabled = true, needsConsent = true, configured = true), setting)
            // 配置了但关着：不算打开，但算配置了
            container.aiConfigRepository.setKeywordExtraction(false)
            assertEquals(RelatedKeywords.Setting(enabled = false, needsConsent = true, configured = true), container.relatedKeywords.observeSetting().first())
            // 没配置 AI：开关开着也不算打开
            assertEquals(RelatedKeywords.Setting(enabled = false, needsConsent = true, configured = false), bare.relatedKeywords.observeSetting().first())
        } finally {
            container.close()
            bare.close()
        }
    }

    @Test fun `consent is remembered`() = runTest(main.dispatcher) {
        val container = createAiContainer(clock)
        try {
            container.relatedKeywords.agree()
            assertEquals(RelatedKeywords.Setting(enabled = true, needsConsent = false, configured = true), container.relatedKeywords.observeSetting().first())
            assertEquals(true, container.aiConfigRepository.observeKeywordConsent().first())
        } finally {
            container.close()
        }
    }

    @Test fun `extraction fails when ai is not configured`() = runTest(main.dispatcher) {
        val ai = FakeAiService()
        val container = createAiContainer(clock, ai)
        val bare = createAiContainer(clock, ai, withProvider = false)
        try {
            try {
                bare.relatedKeywords.extract("内容")
                throw AssertionError("应该出错")
            } catch (e: AiException) {
                assertEquals(AiErrorKind.NOT_CONFIGURED, e.kind)
            }
            ai.fail(AiException(AiErrorKind.AUTH))
            try {
                container.relatedKeywords.extract("内容")
                throw AssertionError("应该出错")
            } catch (e: AiException) {
                assertEquals(AiErrorKind.AUTH, e.kind)
            }
            ai.text("""{"keywords": ["页表"]}""")
            assertEquals(listOf("页表"), container.relatedKeywords.extract("内容"))
        } finally {
            container.close()
            bare.close()
        }
    }
}
