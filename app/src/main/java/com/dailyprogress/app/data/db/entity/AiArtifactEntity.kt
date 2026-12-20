package com.dailyprogress.app.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "ai_artifact",
    foreignKeys = [
        ForeignKey(
            entity = AiConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversation_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index(value = ["artifact_type", "created_at"]), Index(value = ["conversation_id"])],
)
data class AiArtifactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "content") val content: String,
    @ColumnInfo(name = "artifact_type") val artifactType: String,
    @ColumnInfo(name = "source_entry_ids") val sourceEntryIds: String?, // JSON 数组文本
    @ColumnInfo(name = "source_start") val sourceStart: Long?,
    @ColumnInfo(name = "source_end") val sourceEnd: Long?,
    @ColumnInfo(name = "conversation_id") val conversationId: Long?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long?,
)
