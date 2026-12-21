package com.dailyprogress.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.dailyprogress.app.data.db.dao.AiDao
import com.dailyprogress.app.data.db.dao.PlanDao
import com.dailyprogress.app.data.db.dao.ProgressDao
import com.dailyprogress.app.data.db.dao.TaskDao
import com.dailyprogress.app.data.db.dao.WorkspaceDao
import com.dailyprogress.app.data.db.entity.AiArtifactEntity
import com.dailyprogress.app.data.db.entity.AiConversationEntity
import com.dailyprogress.app.data.db.entity.AiMessageEntity
import com.dailyprogress.app.data.db.entity.AiProviderEntity
import com.dailyprogress.app.data.db.entity.PlanEntity
import com.dailyprogress.app.data.db.entity.PlanRevisionEntity
import com.dailyprogress.app.data.db.entity.ProgressLogEntity
import com.dailyprogress.app.data.db.entity.TaskEntity
import com.dailyprogress.app.data.db.entity.WorkspaceEntryEntity

@Database(
    entities = [
        PlanEntity::class, PlanRevisionEntity::class, ProgressLogEntity::class, TaskEntity::class, WorkspaceEntryEntity::class,
        AiConversationEntity::class, AiMessageEntity::class, AiArtifactEntity::class, AiProviderEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun planDao(): PlanDao
    abstract fun progressDao(): ProgressDao
    abstract fun taskDao(): TaskDao
    abstract fun workspaceDao(): WorkspaceDao
    abstract fun aiDao(): AiDao
}
