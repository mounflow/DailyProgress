package com.dailyprogress.app.domain.repository

import com.dailyprogress.app.ai.model.ProviderConfig
import com.dailyprogress.app.domain.model.AiProvider
import com.dailyprogress.app.domain.model.CurrentModel
import kotlinx.coroutines.flow.Flow

/** 界面只关心一件事：现在算不算配置好了 */
fun interface AiAvailability { fun configured(): Flow<Boolean> }

interface AiConfigRepository : AiAvailability {
    /** 创建早的在前 */
    fun observeProviders(): Flow<List<AiProvider>>
    fun observeCurrent(): Flow<CurrentModel?>
    /** 关键词提取开关，默认开 */
    fun observeKeywordExtraction(): Flow<Boolean>
    /** 第一次用“AI 找相关记录”前要说明一次 */
    fun observeKeywordConsent(): Flow<Boolean>
    suspend fun setKeywordExtraction(enabled: Boolean)
    suspend fun agreeKeywordExtraction()

    /** 新建（id 是 0）或修改。[apiKey] 是 null 表示不改密钥；不是空白就换成它。不合规矩抛 IllegalArgumentException。交回 id */
    suspend fun saveProvider(provider: AiProvider, apiKey: String?): Long
    suspend fun deleteProvider(id: Long)
    suspend fun selectModel(providerId: Long, model: String)

    /** 这一次请求用的明文配置。没有当前服务商、没有模型、密钥解不开，都是 null */
    suspend fun requestConfig(): ProviderConfig?

    /** 这一家存着的密钥（明文），给“测试连接”用。没有这一家、没有密钥、密钥解不开，都是 null */
    suspend fun storedKey(providerId: Long): String?
}
