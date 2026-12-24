package com.dailyprogress.app.data.export

import androidx.room.withTransaction
import com.dailyprogress.app.data.db.AppDatabase
import com.dailyprogress.app.domain.repository.BackupStore
import com.dailyprogress.app.model.BackupData
import com.dailyprogress.app.model.BackupTombstone
import java.time.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter

/** 备份的读和整体替换：直接对数据库的八张用户表做。不碰 ai_provider */
class BackupStoreImpl(private val database: AppDatabase, private val clock: Clock) : BackupStore {
    override suspend fun readAll(): BackupData {
        val plan = database.planDao()
        val progress = database.progressDao()
        val task = database.taskDao()
        val workspace = database.workspaceDao()
        val ai = database.aiDao()
        val sync = database.syncDao()
        return BackupData(
            app = BackupData.APP,
            schemaVersion = BackupData.SCHEMA_VERSION,
            exportedAt = DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(Instant.now(clock).atZone(clock.zone).truncatedTo(ChronoUnit.SECONDS)),
            plans = plan.all().map { it.toBackup() },
            planRevisions = plan.allRevisions().map { it.toBackup() },
            progressLogs = progress.all().map { it.toBackup() },
            tasks = task.all().map { it.toBackup() },
            entries = workspace.all().map { it.toBackup() },
            artifacts = ai.allArtifacts().map { it.toBackup() },
            conversations = ai.allConversations().map { it.toBackup() },
            messages = ai.allMessages().map { it.toBackup() },
            tombstones = sync.all().map { BackupTombstone(it.key, it.deletedAt) },
        )
    }

    /** 一个事务：先清空（孩子在前，父在后），再按依赖顺序写回去。中途任何一步出错，整个事务回滚 */
    override suspend fun replaceAll(data: BackupData) = database.withTransaction {
        val plan = database.planDao()
        val progress = database.progressDao()
        val task = database.taskDao()
        val workspace = database.workspaceDao()
        val ai = database.aiDao()
        val sync = database.syncDao()
        sync.deleteAll()
        ai.deleteAllMessages()
        ai.deleteAllArtifacts()
        ai.deleteAllConversations()
        workspace.deleteAll()
        task.deleteAll()
        progress.deleteAll()
        plan.deleteAllRevisions()
        plan.deleteAll()

        plan.insertAll(data.plans.map { it.toEntity() })
        plan.insertRevisions(data.planRevisions.map { it.toEntity() })
        progress.insertAll(data.progressLogs.map { it.toEntity() })
        task.insertAll(data.tasks.map { it.toEntity() })
        ai.insertConversations(data.conversations.map { it.toEntity() })
        ai.insertMessages(data.messages.map { it.toEntity() })
        workspace.insertAll(data.entries.map { it.toEntity() })
        ai.insertArtifacts(data.artifacts.map { it.toEntity() })
        sync.insertAll(data.tombstones.map { com.dailyprogress.app.data.db.entity.SyncTombstoneEntity(it.key, it.deletedAt) })
    }
}
