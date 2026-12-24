package com.dailyprogress.app.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "task", indices = [Index(value = ["date", "position"])])
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "date") val date: Long,
    @ColumnInfo(name = "done_at") val doneAt: Long?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "position") val position: Int,
    /** 最近一次改动（改标题、改日期、完成/取消、恢复）的时间；同步时用来判断哪边新 */
    @ColumnInfo(name = "updated_at") val updatedAt: Long = 0,
)
