package com.dailyprogress.app.data.db

import com.dailyprogress.app.data.db.entity.WorkspaceEntryEntity
import com.dailyprogress.app.data.db.entity.AiArtifactEntity
import com.dailyprogress.app.data.db.entity.AiConversationEntity
import com.dailyprogress.app.data.db.entity.AiMessageEntity
import com.dailyprogress.app.domain.model.Artifact
import com.dailyprogress.app.domain.model.ArtifactType
import com.dailyprogress.app.domain.model.ChatMessage
import com.dailyprogress.app.domain.model.Conversation
import com.dailyprogress.app.domain.model.ConversationKind
import com.dailyprogress.app.domain.model.MessageRole
import com.dailyprogress.app.domain.model.MessageStatus
import com.dailyprogress.app.domain.model.WorkspaceEntry
import com.dailyprogress.app.model.Attachment
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate

/** 存在文本列里的 JSON 数组。:app 里不能出现 @Serializable，所以只用运行库 */
internal object JsonLists {
    private val strings = ListSerializer(String.serializer())
    fun read(text: String?): List<String> = if (text.isNullOrBlank()) emptyList() else Json.decodeFromString(strings, text)
    fun write(list: List<String>): String = Json.encodeToString(strings, list)

    private val longs = ListSerializer(Long.serializer())
    fun readLongs(text: String?): List<Long> = if (text.isNullOrBlank()) emptyList() else Json.decodeFromString(longs, text)
    fun writeLongs(list: List<Long>): String = Json.encodeToString(longs, list)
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

private val attachmentsFormat = ListSerializer(Attachment.serializer())
private val lenientJson = Json { ignoreUnknownKeys = true }

fun AiArtifactEntity.toDomain(): Artifact = Artifact(
    id = id,
    title = title,
    content = content,
    type = ArtifactType.valueOf(artifactType),
    sourceEntryIds = JsonLists.readLongs(sourceEntryIds),
    sourceStart = sourceStart?.let(LocalDate::ofEpochDay),
    sourceEnd = sourceEnd?.let(LocalDate::ofEpochDay),
    conversationId = conversationId,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
    deletedAt = deletedAt?.let(Instant::ofEpochMilli),
)

fun Artifact.toEntity(): AiArtifactEntity = AiArtifactEntity(
    id = id,
    title = title,
    content = content,
    artifactType = type.name,
    sourceEntryIds = JsonLists.writeLongs(sourceEntryIds),
    sourceStart = sourceStart?.toEpochDay(),
    sourceEnd = sourceEnd?.toEpochDay(),
    conversationId = conversationId,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
    deletedAt = deletedAt?.toEpochMilli(),
)

fun AiConversationEntity.toDomain(): Conversation = Conversation(
    id = id,
    kind = ConversationKind.valueOf(kind),
    title = title,
    entryId = entryId,
    refDate = refDate?.let(LocalDate::ofEpochDay),
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
)

fun Conversation.toEntity() = AiConversationEntity(
    id = id, kind = kind.name, title = title, entryId = entryId, refDate = refDate?.toEpochDay(),
    createdAt = createdAt.toEpochMilli(), updatedAt = updatedAt.toEpochMilli(),
)

fun ChatMessage.toEntity() = AiMessageEntity(
    id = id, conversationId = conversationId, role = role.name, content = content,
    attachments = if (attachments.isEmpty()) null else lenientJson.encodeToString(attachmentsFormat, attachments),
    status = status.name, createdAt = createdAt.toEpochMilli(),
)

fun AiMessageEntity.toDomain(): ChatMessage = ChatMessage(
    id = id,
    conversationId = conversationId,
    role = MessageRole.valueOf(role),
    content = content,
    attachments = attachments?.let { lenientJson.decodeFromString(attachmentsFormat, it) } ?: emptyList(),
    status = MessageStatus.valueOf(status),
    createdAt = Instant.ofEpochMilli(createdAt),
)
