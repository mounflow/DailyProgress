package com.dailyprogress.app.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(
    tableName = "progress_log",
    primaryKeys = ["plan_id", "date"],
    foreignKeys = [
        ForeignKey(
            entity = PlanEntity::class,
            parentColumns = ["id"],
            childColumns = ["plan_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["date"])],
)
data class ProgressLogEntity(
    @ColumnInfo(name = "plan_id") val planId: Long,
    @ColumnInfo(name = "date") val date: Long,
    @ColumnInfo(name = "value") val value: Double?,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)
