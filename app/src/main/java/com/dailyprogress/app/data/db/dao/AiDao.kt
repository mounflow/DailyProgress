package com.dailyprogress.app.data.db.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.dailyprogress.app.data.db.entity.AiArtifactEntity
import com.dailyprogress.app.data.db.entity.AiConversationEntity
import com.dailyprogress.app.data.db.entity.AiMessageEntity
import com.dailyprogress.app.data.db.entity.AiProviderEntity
import kotlinx.coroutines.flow.Flow

/** 成果、对话、消息、服务商。计划（二）只用到成果的全部和对话的读；对话和消息的写、服务商，在计划（三）里补 */
/** 一次对话，连同它有几条消息（列表用） */
data class ConversationCount(
    @Embedded val conversation: AiConversationEntity,
    @ColumnInfo(name = "message_count") val messageCount: Int,
)

@Dao
interface AiDao {
    @Insert suspend fun insertArtifact(artifact: AiArtifactEntity): Long
    @Update suspend fun updateArtifact(artifact: AiArtifactEntity)
    @Query("SELECT * FROM ai_artifact WHERE id = :id") suspend fun getArtifact(id: Long): AiArtifactEntity?
    @Query("SELECT * FROM ai_artifact WHERE id = :id AND deleted_at IS NULL") fun observeArtifact(id: Long): Flow<AiArtifactEntity?>
    @Query("SELECT * FROM ai_artifact WHERE deleted_at IS NULL ORDER BY created_at DESC, id DESC") fun observeArtifacts(): Flow<List<AiArtifactEntity>>
    @Query("SELECT * FROM ai_artifact WHERE deleted_at IS NOT NULL ORDER BY deleted_at DESC") fun observeArtifactTrash(): Flow<List<AiArtifactEntity>>
    @Query("UPDATE ai_artifact SET deleted_at = :at, updated_at = :at WHERE id = :id AND deleted_at IS NULL") suspend fun moveToTrash(id: Long, at: Long)
    @Query("UPDATE ai_artifact SET deleted_at = NULL, updated_at = :at WHERE id = :id") suspend fun restoreArtifact(id: Long, at: Long)
    @Query("SELECT * FROM ai_artifact WHERE deleted_at IS NOT NULL AND deleted_at < :before") suspend fun artifactTrashOlderThan(before: Long): List<AiArtifactEntity>
    @Query("SELECT * FROM ai_artifact WHERE deleted_at IS NOT NULL") suspend fun allArtifactTrash(): List<AiArtifactEntity>
    @Query("DELETE FROM ai_artifact WHERE id = :id") suspend fun deleteArtifact(id: Long)
    @Query("DELETE FROM ai_artifact WHERE deleted_at IS NOT NULL AND deleted_at < :before") suspend fun deleteArtifactsOlderThan(before: Long): Int
    @Query("DELETE FROM ai_artifact WHERE deleted_at IS NOT NULL") suspend fun deleteAllArtifactTrash(): Int

    @Insert suspend fun insertConversation(conversation: AiConversationEntity): Long
    @Insert suspend fun insertMessage(message: AiMessageEntity): Long
    // 对话的列表只数条数，不把消息读出来（更新时间新的在前）
    @Query("SELECT c.*, (SELECT COUNT(*) FROM ai_message m WHERE m.conversation_id = c.id) AS message_count FROM ai_conversation c WHERE c.entry_id = :entryId ORDER BY c.updated_at DESC, c.id DESC")
    fun observeConversationCountsOf(entryId: Long): Flow<List<ConversationCount>>
    @Query("SELECT c.*, (SELECT COUNT(*) FROM ai_message m WHERE m.conversation_id = c.id) AS message_count FROM ai_conversation c ORDER BY c.updated_at DESC, c.id DESC")
    fun observeConversationCounts(): Flow<List<ConversationCount>>
    @Query("SELECT * FROM ai_conversation WHERE id = :id") fun observeConversation(id: Long): Flow<AiConversationEntity?>
    @Query("SELECT * FROM ai_conversation WHERE id = :id") suspend fun conversation(id: Long): AiConversationEntity?
    @Query("SELECT * FROM ai_message WHERE conversation_id = :id ORDER BY id") fun observeMessages(id: Long): Flow<List<AiMessageEntity>>
    @Query("UPDATE ai_message SET content = :content, status = :status WHERE id = :id") suspend fun updateContent(id: Long, content: String, status: String)
    @Query("UPDATE ai_conversation SET updated_at = :at WHERE id = :id") suspend fun touchConversation(id: Long, at: Long)
    @Query("DELETE FROM ai_conversation WHERE id = :id") suspend fun deleteConversation(id: Long)

    /** 写一条消息，并把对话的更新时间改成这条消息的时间 */
    @Transaction
    suspend fun appendMessage(message: AiMessageEntity): Long = insertMessage(message).also { touchConversation(message.conversationId, message.createdAt) }

    // 备份用的：整表读（成果含回收站里的）、整表删、整表写；还有按 id 取一条消息
    @Query("SELECT * FROM ai_message WHERE id = :id") suspend fun message(id: Long): AiMessageEntity?

    // 服务商：创建早的在前
    @Insert suspend fun insertProvider(provider: AiProviderEntity): Long
    @Update suspend fun updateProvider(provider: AiProviderEntity)
    @Query("DELETE FROM ai_provider WHERE id = :id") suspend fun deleteProvider(id: Long)
    @Query("SELECT * FROM ai_provider WHERE id = :id") suspend fun provider(id: Long): AiProviderEntity?
    @Query("SELECT * FROM ai_provider ORDER BY id") suspend fun providers(): List<AiProviderEntity>
    @Query("SELECT * FROM ai_provider ORDER BY id") fun observeProviders(): Flow<List<AiProviderEntity>>
    @Query("SELECT * FROM ai_artifact ORDER BY id") suspend fun allArtifacts(): List<AiArtifactEntity>
    @Query("SELECT * FROM ai_conversation ORDER BY id") suspend fun allConversations(): List<AiConversationEntity>
    @Query("SELECT * FROM ai_message ORDER BY id") suspend fun allMessages(): List<AiMessageEntity>
    @Query("DELETE FROM ai_artifact") suspend fun deleteAllArtifacts()
    @Query("DELETE FROM ai_conversation") suspend fun deleteAllConversations()
    @Query("DELETE FROM ai_message") suspend fun deleteAllMessages()
    @Insert suspend fun insertArtifacts(artifacts: List<AiArtifactEntity>)
    @Insert suspend fun insertConversations(conversations: List<AiConversationEntity>)
    @Insert suspend fun insertMessages(messages: List<AiMessageEntity>)
}
