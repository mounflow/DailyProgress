package com.dailyprogress.app.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.booleanPreferencesKey
import com.dailyprogress.app.ai.model.ProviderConfig
import com.dailyprogress.app.data.db.dao.AiDao
import com.dailyprogress.app.data.db.entity.AiProviderEntity
import com.dailyprogress.app.data.db.toDomain
import com.dailyprogress.app.data.db.toEntity
import com.dailyprogress.app.data.security.ApiKeyCipher
import com.dailyprogress.app.domain.model.AiProvider
import com.dailyprogress.app.domain.model.CurrentModel
import com.dailyprogress.app.domain.repository.AiConfigRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Clock

/**
 * 服务商在数据库里，当前用的是哪一家、哪个模型、关键词开关在设置文件里（设计 6.10）。
 * 解密要走 Keystore，所以都放到计算线程上做，不挡界面。
 */
class AiConfigRepositoryImpl(
    private val dao: AiDao,
    private val cipher: ApiKeyCipher,
    private val store: DataStore<Preferences>,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val clock: Clock = Clock.systemDefaultZone(),
) : AiConfigRepository {
    /** 界面要的两样东西：服务商列表（每家带“密钥还解不解得开”）、当前用的是哪一家和哪个模型 */
    private data class View(val providers: List<AiProvider>, val current: AiProvider?, val model: String?)
    private data class Saved(val providerId: Long?, val model: String?)

    // 读不出来（磁盘正忙等）就当没设过：不能因为读不到设置让页面报错
    private fun saved(): Flow<Saved> = store.data
        .map { Saved(it[PROVIDER], it[MODEL]) }
        .catch { if (it is IOException) emit(Saved(null, null)) else throw it }

    private fun view(): Flow<View> = combine(saved(), dao.observeProviders()) { saved, rows ->
        val providers = rows.map { row -> row.toDomain(needsKey = row.encryptedApiKey != null && plainKey(row) == null) }
        val chosen = saved.providerId?.let { id -> providers.firstOrNull { it.id == id } }
        // 设置里的那一家已经不在了（比如被删掉的时候设置没来得及改）：按剩下第一家算
        val current = chosen ?: providers.firstOrNull()
        val model = chosen?.let { saved.model?.takeIf { m -> m in it.models } ?: it.defaultModel } ?: current?.defaultModel
        View(providers, current, model)
    }.flowOn(computeDispatcher)

    private fun plainKey(row: AiProviderEntity): String? = row.encryptedApiKey?.let { runCatching { cipher.decrypt(it) }.getOrNull() }

    override fun observeProviders(): Flow<List<AiProvider>> = view().map { it.providers }

    override fun observeCurrent(): Flow<CurrentModel?> = view().map { v -> v.current?.let { CurrentModel(it.id, v.model ?: return@map null) } }

    override fun configured(): Flow<Boolean> = view().map { v -> v.current?.let { it.hasKey && !it.needsKey } == true }

    override suspend fun requestConfig(): ProviderConfig? = withContext(computeDispatcher) {
        val v = view().first()
        val provider = v.current ?: return@withContext null
        val model = v.model ?: return@withContext null
        val key = dao.provider(provider.id)?.let(::plainKey) ?: return@withContext null
        ProviderConfig(provider.baseUrl, key, model)
    }

    override suspend fun storedKey(providerId: Long): String? = withContext(computeDispatcher) {
        dao.provider(providerId)?.let(::plainKey)
    }

    override suspend fun saveProvider(provider: AiProvider, apiKey: String?): Long = withContext(computeDispatcher) {
        val name = provider.name.trim()
        val baseUrl = provider.baseUrl.trim()
        val models = provider.models.map(String::trim).filter(String::isNotEmpty)
        require(name.isNotEmpty()) { "请填写名称" }
        require(baseUrl.isNotEmpty()) { "请填写接口地址" }
        require(models.isNotEmpty()) { "至少填一个模型" }
        // 默认模型没写就用第一个
        val defaultModel = provider.defaultModel?.trim()?.takeIf(String::isNotEmpty) ?: models.first()
        require(defaultModel in models) { "默认模型要在模型列表里" }
        val old = if (provider.id == 0L) null else dao.provider(provider.id)
        val typed = apiKey?.trim().orEmpty()
        val encrypted = when {
            typed.isNotEmpty() -> cipher.encrypt(typed)
            old != null -> old.encryptedApiKey // 不改密钥
            else -> throw IllegalArgumentException("请填写 API Key")
        }
        val entity = provider.copy(name = name, baseUrl = baseUrl, models = models, defaultModel = defaultModel)
            .toEntity(encrypted, createdAt = old?.createdAt ?: clock.millis())
        val id = if (old == null) dao.insertProvider(entity) else provider.id.also { dao.updateProvider(entity) }
        val before = saved().first()
        if (before.providerId == null || dao.providers().none { it.id == before.providerId }) {
            // 第一个服务商建好就是当前的服务商；已经有当前的，再建不抢
            store.edit { it[PROVIDER] = id; it[MODEL] = defaultModel }
        } else if (before.providerId == id && before.model !in models) {
            // 在用的那个模型被删了：退到这家的默认模型（决定 25）
            store.edit { it[MODEL] = defaultModel }
        }
        id
    }

    override suspend fun deleteProvider(id: Long) = withContext(computeDispatcher) {
        dao.deleteProvider(id)
        if (saved().first().providerId == id) {
            // 删掉的是正在用的：当前切到剩下第一家（id 最小）的默认模型，一家不剩就没有当前模型
            val first = dao.providers().firstOrNull()?.toDomain()
            store.edit {
                if (first == null) it.remove(PROVIDER) else it[PROVIDER] = first.id
                if (first == null) it.remove(MODEL) else it[MODEL] = first.defaultModel ?: first.models.first()
            }
        }
    }

    override suspend fun selectModel(providerId: Long, model: String) {
        withContext(computeDispatcher) {
            val provider = dao.provider(providerId)?.toDomain() ?: throw IllegalArgumentException("这家服务商已经不在了")
            require(model in provider.models) { "这个模型不在这家的模型列表里" }
            store.edit { it[PROVIDER] = providerId; it[MODEL] = model }
        }
    }

    override fun observeKeywordExtraction(): Flow<Boolean> = flag(KEYWORDS, true)

    override fun observeKeywordConsent(): Flow<Boolean> = flag(CONSENT, false)

    override suspend fun setKeywordExtraction(enabled: Boolean) {
        store.edit { it[KEYWORDS] = enabled }
    }

    override suspend fun agreeKeywordExtraction() {
        store.edit { it[CONSENT] = true }
    }

    private fun flag(key: Preferences.Key<Boolean>, default: Boolean): Flow<Boolean> = store.data
        .map { it[key] ?: default }
        .catch { if (it is IOException) emit(default) else throw it }

    private companion object {
        val PROVIDER = longPreferencesKey("ai_provider")
        val MODEL = stringPreferencesKey("ai_model")
        val KEYWORDS = booleanPreferencesKey("ai_keywords")
        val CONSENT = booleanPreferencesKey("ai_keywords_agreed")
    }
}
