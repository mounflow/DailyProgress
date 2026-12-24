package com.dailyprogress.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.dailyprogress.app.data.db.dao.AiDao
import com.dailyprogress.app.data.db.dao.PlanDao
import com.dailyprogress.app.data.db.dao.ProgressDao
import com.dailyprogress.app.data.db.dao.SyncDao
import com.dailyprogress.app.data.db.dao.TaskDao
import com.dailyprogress.app.data.db.dao.WorkspaceDao
import com.dailyprogress.app.data.db.entity.AiArtifactEntity
import com.dailyprogress.app.data.db.entity.AiConversationEntity
import com.dailyprogress.app.data.db.entity.AiMessageEntity
import com.dailyprogress.app.data.db.entity.AiProviderEntity
import com.dailyprogress.app.data.db.entity.PlanEntity
import com.dailyprogress.app.data.db.entity.PlanRevisionEntity
import com.dailyprogress.app.data.db.entity.ProgressLogEntity
import com.dailyprogress.app.data.db.entity.SyncTombstoneEntity
import com.dailyprogress.app.data.db.entity.TaskEntity
import com.dailyprogress.app.data.db.entity.WorkspaceEntryEntity

@Database(
    entities = [
        PlanEntity::class, PlanRevisionEntity::class, ProgressLogEntity::class, TaskEntity::class, WorkspaceEntryEntity::class,
        AiConversationEntity::class, AiMessageEntity::class, AiArtifactEntity::class, AiProviderEntity::class, SyncTombstoneEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun planDao(): PlanDao
    abstract fun progressDao(): ProgressDao
    abstract fun taskDao(): TaskDao
    abstract fun workspaceDao(): WorkspaceDao
    abstract fun aiDao(): AiDao
    abstract fun syncDao(): SyncDao

    companion object {
        /** 1 → 2：手机间同步用的删除标记表；临时任务加 updated_at（老数据用 done_at 或 created_at 补） */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `sync_tombstone` (`key` TEXT NOT NULL, `deleted_at` INTEGER NOT NULL, PRIMARY KEY(`key`))")
                db.execSQL("ALTER TABLE `task` ADD COLUMN `updated_at` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE `task` SET `updated_at` = COALESCE(`done_at`, `created_at`)")
            }
        }
    }
}
