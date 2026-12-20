package com.dailyprogress.app.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "ai_provider")
data class AiProviderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "protocol") val protocol: String,
    @ColumnInfo(name = "base_url") val baseUrl: String,
    @ColumnInfo(name = "encrypted_api_key") val encryptedApiKey: String?,
    @ColumnInfo(name = "models") val models: String, // JSON 数组文本
    @ColumnInfo(name = "default_model") val defaultModel: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)
