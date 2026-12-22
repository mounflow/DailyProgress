package com.dailyprogress.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dailyprogress.app.data.db.AppDatabase
import com.dailyprogress.app.data.db.entity.AiProviderEntity
import com.dailyprogress.app.data.security.ApiKeyCipher
import com.dailyprogress.app.data.security.KeyProvider
import com.dailyprogress.app.domain.model.AiProvider
import com.dailyprogress.app.domain.model.CurrentModel
import com.dailyprogress.app.domain.model.ProviderPreset
import com.dailyprogress.app.domain.repository.AiConfigRepository
import com.dailyprogress.app.ai.model.ProviderConfig
import com.dailyprogress.app.testutil.TestDataStore
import com.dailyprogress.app.testutil.fixedKey
import com.dailyprogress.app.testutil.testDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
class AiConfigRepositoryImplTest {
    private lateinit var db: AppDatabase
    private lateinit var store: TestDataStore
    private lateinit var repo: AiConfigRepository
    private val keyA: KeyProvider = fixedKey()
    private val keyB: KeyProvider = KeyProvider { SecretKeySpec(ByteArray(32) { (it * 3 + 1).toByte() }, "AES") }
    private val t0 = Instant.parse("2026-12-22T01:00:00Z")
    private val clock = Clock.fixed(t0, ZoneOffset.UTC)

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
        store = testDataStore()
        repo = open(keyA)
    }

    @After fun tearDown() {
        db.close()
        store.close()
    }

    /** 同一个库、同一个设置文件，换一把密钥再打开（换机恢复以后就是这种情况） */
    private fun open(key: KeyProvider): AiConfigRepository = AiConfigRepositoryImpl(db.aiDao(), ApiKeyCipher(key), store.store, Dispatchers.Unconfined, clock)

    private fun provider(name: String, models: List<String> = listOf("m1", "m2"), default: String? = null, id: Long = 0) = AiProvider(
        id = id, name = name, baseUrl = "https://$name.example/v1", models = models, defaultModel = default, hasKey = false, createdAt = t0,
    )

    @Test fun `a new provider becomes the current one with its default model`() = runBlocking {
        val id = repo.saveProvider(provider("甲", default = "m2"), "sk-test-1")
        assertEquals(CurrentModel(id, "m2"), repo.observeCurrent().first())
        // 没写默认模型：用第一个
        val second = repo.saveProvider(provider("乙"), "sk-test-2")
        assertEquals(CurrentModel(id, "m2"), repo.observeCurrent().first())
        assertEquals(listOf("甲", "乙"), repo.observeProviders().first().map { it.name })
        assertEquals(second, repo.observeProviders().first().last().id)
    }

    @Test fun `a second provider does not take over`() = runBlocking {
        val first = repo.saveProvider(provider("甲"), "sk-test-1")
        repo.saveProvider(provider("乙", default = "m2"), "sk-test-2")
        assertEquals(CurrentModel(first, "m1"), repo.observeCurrent().first())
        assertEquals("m1", repo.requestConfig()!!.model)
    }

    @Test fun `the key is stored encrypted and comes back only through requestConfig`() = runBlocking {
        val id = repo.saveProvider(provider("甲"), "sk-test-secret")
        val stored = db.aiDao().provider(id)!!
        assertFalse("库里是明文", stored.encryptedApiKey!!.contains("sk-test-secret"))
        assertEquals(ProviderConfig("https://甲.example/v1", "sk-test-secret", "m1"), repo.requestConfig())
        val shown = repo.observeProviders().first().single()
        assertTrue(shown.hasKey)
        assertFalse(shown.needsKey)
        assertFalse("界面拿到的服务商里不该有密钥", shown.toString().contains("sk-test-secret"))
    }

    @Test fun `configured needs a current provider, a model and a usable key`() = runBlocking {
        assertFalse(repo.configured().first())
        assertEquals(null, repo.requestConfig())
        assertEquals(null, repo.observeCurrent().first())
        repo.saveProvider(provider("甲"), "sk-test-1")
        assertTrue(repo.configured().first())
        repo.selectModel(repo.observeProviders().first().single().id, "m2")
        assertEquals(CurrentModel(repo.observeProviders().first().single().id, "m2"), repo.observeCurrent().first())
        assertEquals("m2", repo.requestConfig()!!.model)
    }

    @Test fun `deleting the current provider moves to the first remaining one`() = runBlocking {
        val first = repo.saveProvider(provider("甲"), "sk-test-1")
        repo.saveProvider(provider("乙", default = "m2"), "sk-test-2")
        val third = repo.saveProvider(provider("丙", listOf("p1", "p2", "p3")), "sk-test-3")
        repo.selectModel(third, "p3")
        repo.deleteProvider(third)
        assertEquals(CurrentModel(first, "m1"), repo.observeCurrent().first())
        assertTrue(repo.configured().first())
        // 删的不是当前这家：当前不变
        repo.selectModel(first, "m2")
        repo.deleteProvider(repo.observeProviders().first().last().id)
        assertEquals(CurrentModel(first, "m2"), repo.observeCurrent().first())
    }

    @Test fun `deleting the last provider leaves nothing configured`() = runBlocking {
        val id = repo.saveProvider(provider("甲"), "sk-test-1")
        repo.deleteProvider(id)
        assertEquals(null, repo.observeCurrent().first())
        assertFalse(repo.configured().first())
        assertEquals(null, repo.requestConfig())
        // 之后新建一家，它成为当前的
        val again = repo.saveProvider(provider("乙"), "sk-test-2")
        assertEquals(CurrentModel(again, "m1"), repo.observeCurrent().first())
    }

    @Test fun `a key that cannot be decrypted any more asks for the key again`() = runBlocking {
        // Review Focus 5：用密钥甲存一家，换机以后密钥变成乙，同一个库里的密文解不开了
        val id = repo.saveProvider(provider("甲"), "sk-test-1")
        val restored = open(keyB)
        val shown = restored.observeProviders().first().single()
        assertEquals(id, shown.id)
        assertTrue(shown.hasKey)
        assertTrue("应该提示重新输入密钥", shown.needsKey)
        assertFalse(restored.configured().first())
        assertEquals(null, restored.requestConfig())
        // 重新保存一次密钥就好了
        restored.saveProvider(shown.copy(needsKey = false), "sk-test-new")
        assertFalse(restored.observeProviders().first().single().needsKey)
        assertTrue(restored.configured().first())
        assertEquals("sk-test-new", restored.requestConfig()!!.apiKey)
    }

    @Test fun `the stored key can be read again for a connection test`() = runBlocking {
        assertEquals(null, repo.storedKey(1))
        val id = repo.saveProvider(provider("甲"), "sk-test-1")
        assertEquals("sk-test-1", repo.storedKey(id))
        // 换一把密钥以后读不出来了（换机恢复），不抛错
        assertEquals(null, open(keyB).storedKey(id))
        open(keyB).saveProvider(provider("甲", id = id), "sk-test-new")
        assertEquals("sk-test-new", open(keyB).storedKey(id))
    }

    @Test fun `removing the model in use falls back to the provider's default model`() = runBlocking {
        val id = repo.saveProvider(provider("甲", listOf("m1", "m2", "m3")), "sk-test-1")
        repo.selectModel(id, "m3")
        // 还在用 m3 的时候把 m3 删了：退到这家的默认模型
        repo.saveProvider(provider("甲", listOf("m1", "m2"), id = id), null)
        assertEquals(CurrentModel(id, "m1"), repo.observeCurrent().first())
        // 在用的模型没删：不动
        repo.selectModel(id, "m2")
        repo.saveProvider(provider("甲", listOf("m2", "m9"), default = "m9", id = id), null)
        assertEquals(CurrentModel(id, "m2"), repo.observeCurrent().first())
        // 当前模型没了，默认模型也没写：用第一个
        repo.selectModel(id, "m9")
        repo.saveProvider(provider("甲", listOf("m5", "m6"), id = id), null)
        assertEquals(CurrentModel(id, "m5"), repo.observeCurrent().first())
    }

    @Test fun `selecting a model outside the list is refused`() = runBlocking {
        val id = repo.saveProvider(provider("甲"), "sk-test-1")
        for ((provider, model) in listOf(id to "m9", 99L to "m1")) {
            try {
                repo.selectModel(provider, model)
                fail("应该拒绝：$provider $model")
            } catch (e: IllegalArgumentException) {
            }
        }
        assertEquals(CurrentModel(id, "m1"), repo.observeCurrent().first())
    }

    @Test fun `a provider without a model or key is refused`() = runBlocking {
        val bad: List<suspend () -> Unit> = listOf(
            { repo.saveProvider(provider("甲", listOf()), "sk-test-1") },
            { repo.saveProvider(provider("甲"), "") },
            { repo.saveProvider(provider("甲"), "   ") },
            { repo.saveProvider(provider("甲"), null) },
            { repo.saveProvider(provider("甲", default = "m9"), "sk-test-1") },
            { repo.saveProvider(provider("甲", listOf(" ", "")), "sk-test-1") },
            { repo.saveProvider(provider("  "), "sk-test-1") },
        )
        for ((n, attempt) in bad.withIndex()) {
            try {
                attempt()
                fail("应该拒绝：第 $n 个")
            } catch (e: IllegalArgumentException) {
            }
        }
        assertEquals("请填写 API Key", runCatching { repo.saveProvider(provider("甲"), "  ") }.exceptionOrNull()!!.message)
        assertEquals("请填写名称", runCatching { repo.saveProvider(provider("  "), "sk-test-1") }.exceptionOrNull()!!.message)
        assertTrue(repo.observeProviders().first().isEmpty())
        // 修改已有的服务商：不填密钥就是不改密钥，原来那把还在
        val id = repo.saveProvider(provider("甲"), "sk-test-1")
        repo.saveProvider(provider("乙", id = id), " ")
        assertEquals("乙", repo.observeProviders().first().single().name)
        assertEquals("sk-test-1", repo.requestConfig()!!.apiKey)
        // 填了就换掉
        repo.saveProvider(provider("乙", id = id), "sk-test-2")
        assertEquals("sk-test-2", repo.requestConfig()!!.apiKey)
    }

    @Test fun `keyword extraction is on by default and remembers the consent`() = runBlocking {
        assertTrue(repo.observeKeywordExtraction().first())
        assertFalse(repo.observeKeywordConsent().first())
        repo.setKeywordExtraction(false)
        repo.agreeKeywordExtraction()
        assertFalse(repo.observeKeywordExtraction().first())
        assertTrue(repo.observeKeywordConsent().first())
        repo.setKeywordExtraction(true)
        assertTrue(repo.observeKeywordExtraction().first())
    }

    private fun row(name: String, models: String, default: String?, key: String?) = AiProviderEntity(
        name = name, protocol = "openai_compat", baseUrl = "https://x", encryptedApiKey = key?.let { ApiKeyCipher(keyA).encrypt(it) },
        models = models, defaultModel = default, createdAt = t0.toEpochMilli(),
    )

    @Test fun `a provider whose model list cannot be read does not break the list`() = runBlocking {
        db.aiDao().insertProvider(row("坏的", "不是数组", "d1", "sk-test-1"))
        db.aiDao().insertProvider(row("错的", """[" a ","b"]""", "zzz", "sk-test-2"))
        repo.saveProvider(provider("好的"), "sk-test-3")
        val shown = repo.observeProviders().first()
        assertEquals(listOf("坏的", "错的", "好的"), shown.map { it.name })
        // 读不出来就当没有模型，只留下默认模型那一个；默认模型不在列表里就用第一个
        assertEquals(listOf("d1"), shown[0].models)
        assertEquals(listOf("a", "b"), shown[1].models)
        assertEquals("a", shown[1].defaultModel)
    }

    @Test fun `providers that exist without a chosen one count the first as current`() = runBlocking {
        // 直接写进库里的（比如当前那家被删掉时设置没来得及改）：按第一家算，照样能用
        val id = db.aiDao().insertProvider(row("甲", """["m1","m2"]""", "m2", "sk-test-1"))
        assertEquals(CurrentModel(id, "m2"), repo.observeCurrent().first())
        assertTrue(repo.configured().first())
        assertEquals("sk-test-1", repo.requestConfig()!!.apiKey)
    }

    @Test fun `a current provider without a key does not count as configured`() = runBlocking {
        val id = db.aiDao().insertProvider(row("没密钥", """["m1"]""", "m1", null))
        assertEquals(CurrentModel(id, "m1"), repo.observeCurrent().first())
        assertFalse(repo.configured().first())
        assertEquals(null, repo.requestConfig())
        val shown = repo.observeProviders().first().single()
        assertFalse(shown.hasKey)
        assertFalse(shown.needsKey)
    }

    @Test fun `presets point at the three services`() {
        assertEquals(listOf("智谱 GLM", "MiniMax", "DeepSeek"), ProviderPreset.entries.map { it.label })
        for (preset in ProviderPreset.entries) assertTrue(preset.baseUrl.startsWith("https://"))
    }
}
