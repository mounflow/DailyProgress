package com.dailyprogress.app.data.db

import com.dailyprogress.app.data.db.entity.WorkspaceEntryEntity
import com.dailyprogress.app.domain.model.WorkspaceEntry
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.time.Instant

/** 存在文本列里的 JSON 数组。:app 里不能出现 @Serializable，所以只用运行库 */
internal object JsonLists {
    private val strings = ListSerializer(String.serializer())
    fun read(text: String?): List<String> = if (text.isNullOrBlank()) emptyList() else Json.decodeFromString(strings, text)
    fun write(list: List<String>): String = Json.encodeToString(strings, list)
}

fun WorkspaceEntryEntity.toDomain(): WorkspaceEntry = WorkspaceEntry(
    id = id,
    title = title,
    content = content,
    category = category,
    tags = JsonLists.read(tags),
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
    deletedAt = deletedAt?.let(Instant::ofEpochMilli),
)

fun WorkspaceEntry.toEntity(): WorkspaceEntryEntity = WorkspaceEntryEntity(
    id = id,
    title = title,
    content = content,
    category = category,
    tags = JsonLists.write(tags),
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
    deletedAt = deletedAt?.toEpochMilli(),
)
