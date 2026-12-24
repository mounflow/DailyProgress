package com.dailyprogress.app.data.export

import com.dailyprogress.app.data.db.JsonLists
import com.dailyprogress.app.data.db.entity.AiArtifactEntity
import com.dailyprogress.app.data.db.entity.AiConversationEntity
import com.dailyprogress.app.data.db.entity.AiMessageEntity
import com.dailyprogress.app.data.db.entity.PlanConfigColumns
import com.dailyprogress.app.data.db.entity.PlanEntity
import com.dailyprogress.app.data.db.entity.PlanRevisionEntity
import com.dailyprogress.app.data.db.entity.ProgressLogEntity
import com.dailyprogress.app.data.db.entity.TaskEntity
import com.dailyprogress.app.data.db.entity.WorkspaceEntryEntity
import com.dailyprogress.app.model.Attachment
import com.dailyprogress.app.model.BackupArtifact
import com.dailyprogress.app.model.BackupConfig
import com.dailyprogress.app.model.BackupConversation
import com.dailyprogress.app.model.BackupEntry
import com.dailyprogress.app.model.BackupMessage
import com.dailyprogress.app.model.BackupPlan
import com.dailyprogress.app.model.BackupPlanRevision
import com.dailyprogress.app.model.BackupProgressLog
import com.dailyprogress.app.model.BackupTask
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

// 备份里的行和数据库里的行互相比着抄一遍。枚举两头都是名字，日期两头都是 epoch day，时间两头都是 epoch 毫秒

private fun PlanConfigColumns.toBackup() = BackupConfig(scheduleType, weekDays, timesPerWeek, valueType, unit, targetValue, endDate, totalTarget, status)
private fun BackupConfig.toColumns() = PlanConfigColumns(scheduleType, weekDays, timesPerWeek, valueType, unit, targetValue, endDate, totalTarget, status)

fun PlanEntity.toBackup() = BackupPlan(id, title, startDate, createdAt, updatedAt, config.toBackup())
fun BackupPlan.toEntity() = PlanEntity(id, title, startDate, config.toColumns(), createdAt, updatedAt)

fun PlanRevisionEntity.toBackup() = BackupPlanRevision(id, planId, effectiveFrom, config.toBackup())
fun BackupPlanRevision.toEntity() = PlanRevisionEntity(id, planId, effectiveFrom, config.toColumns())

fun ProgressLogEntity.toBackup() = BackupProgressLog(planId, date, value, updatedAt)
fun BackupProgressLog.toEntity() = ProgressLogEntity(planId, date, value, updatedAt)

fun TaskEntity.toBackup() = BackupTask(id, title, date, doneAt, createdAt, position, updatedAt)
fun BackupTask.toEntity() = TaskEntity(id, title, date, doneAt, createdAt, position, updatedAt)

fun WorkspaceEntryEntity.toBackup() = BackupEntry(id, title, content, category, JsonLists.read(tags), createdAt, updatedAt, deletedAt)
fun BackupEntry.toEntity() = WorkspaceEntryEntity(id, title, content, category, JsonLists.write(tags), createdAt, updatedAt, deletedAt)

private val attachmentsFormat = ListSerializer(Attachment.serializer())
private val attachmentsJson = Json { ignoreUnknownKeys = true }

fun AiArtifactEntity.toBackup() = BackupArtifact(
    id, title, content, artifactType, JsonLists.readLongs(sourceEntryIds), sourceStart, sourceEnd, conversationId, createdAt, updatedAt, deletedAt,
)
fun BackupArtifact.toEntity() = AiArtifactEntity(
    id, title, content, artifactType, JsonLists.writeLongs(sourceEntryIds), sourceStart, sourceEnd, conversationId, createdAt, updatedAt, deletedAt,
)

fun AiConversationEntity.toBackup() = BackupConversation(id, kind, title, entryId, refDate, createdAt, updatedAt)
fun BackupConversation.toEntity() = AiConversationEntity(id, kind, title, entryId, refDate, createdAt, updatedAt)

fun AiMessageEntity.toBackup() = BackupMessage(
    id, conversationId, role, content, attachments?.let { attachmentsJson.decodeFromString(attachmentsFormat, it) } ?: emptyList(), status, createdAt,
)
fun BackupMessage.toEntity() = AiMessageEntity(id, conversationId, role, content, attachmentsJson.encodeToString(attachmentsFormat, attachments), status, createdAt)
