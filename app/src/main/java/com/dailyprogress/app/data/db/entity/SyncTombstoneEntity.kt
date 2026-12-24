package com.dailyprogress.app.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 删除标记（同步用）：硬删除的记录在这里留一条，另一台手机合并时才知道它被删了。
 * key 的结构见 [com.dailyprogress.app.domain.sync.SyncKeys]；deleted_at 是删除时的毫秒时间。
 */
@Entity(tableName = "sync_tombstone")
data class SyncTombstoneEntity(
    @PrimaryKey @ColumnInfo(name = "key") val key: String,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long,
)
