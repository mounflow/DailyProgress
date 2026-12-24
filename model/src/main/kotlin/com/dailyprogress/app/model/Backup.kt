package com.dailyprogress.app.model

import kotlinx.serialization.Serializable

/**
 * 全部数据的备份文件（架构 §11）：应用标识、文件格式的版本、导出时间，和八张用户表的行。
 * 日期存 epoch day，时间存 epoch 毫秒。不含 AI 服务商和当前用的模型。
 * 回收站里的记录和成果照常带着（有删除时间）。
 */
@Serializable
data class BackupData(
    val app: String,
    val schemaVersion: Int,
    val exportedAt: String,                          // 例如 2026-12-19T22:30:00+08:00
    val plans: List<BackupPlan> = emptyList(),
    val planRevisions: List<BackupPlanRevision> = emptyList(),
    val progressLogs: List<BackupProgressLog> = emptyList(),
    val tasks: List<BackupTask> = emptyList(),
    val entries: List<BackupEntry> = emptyList(),
    val artifacts: List<BackupArtifact> = emptyList(),
    val conversations: List<BackupConversation> = emptyList(),
    val messages: List<BackupMessage> = emptyList(),
    /** 硬删除的标记（同步用）；老备份文件里没有这一项，当作空的 */
    val tombstones: List<BackupTombstone> = emptyList(),
) {
    companion object {
        const val APP = "DailyProgress"
        const val SCHEMA_VERSION = 1
    }
}

/** 一条删除标记：key 说明删的是哪条（见 SyncKeys），deletedAt 是删除时间（epoch 毫秒） */
@Serializable
data class BackupTombstone(
    val key: String,
    val deletedAt: Long,
)

@Serializable
data class BackupPlan(
    val id: Long,
    val title: String,
    val startDate: Long,                             // epoch day
    val createdAt: Long,                             // epoch 毫秒
    val updatedAt: Long,
    val config: BackupConfig,
)

/** 计划或者它的某个版本的配置。枚举存名字（ScheduleType、ValueType、PlanStatus 的 name） */
@Serializable
data class BackupConfig(
    val scheduleType: String,
    val weekDays: Int,                               // WeekDayBits；不是按星期的排期为 0
    val timesPerWeek: Int? = null,
    val valueType: String,
    val unit: String? = null,
    val targetValue: Double? = null,
    val endDate: Long? = null,                       // epoch day
    val totalTarget: Double? = null,
    val status: String,
)

@Serializable
data class BackupPlanRevision(
    val id: Long,
    val planId: Long,
    val effectiveFrom: Long,                         // epoch day
    val config: BackupConfig,
)

@Serializable
data class BackupProgressLog(
    val planId: Long,
    val date: Long,                                  // epoch day
    val value: Double? = null,                       // 没做的日子是空的
    val updatedAt: Long,
)

@Serializable
data class BackupTask(
    val id: Long,
    val title: String,                               // 临时任务的标题可以是空的
    val date: Long,                                  // epoch day
    val doneAt: Long? = null,
    val createdAt: Long,
    val position: Int,
    val updatedAt: Long = 0,                         // 最近一次改动的时间；老备份文件里没有，当作 0
)

@Serializable
data class BackupEntry(
    val id: Long,
    val title: String? = null,
    val content: String,
    val category: String? = null,
    val tags: List<String> = emptyList(),
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,                     // 在回收站里的才有
)

@Serializable
data class BackupArtifact(
    val id: Long,
    val title: String,
    val content: String,
    val artifactType: String,                        // ArtifactType 的 name
    val sourceEntryIds: List<Long> = emptyList(),    // 只是 ID：记录删了成果还在
    val sourceStart: Long? = null,                   // epoch day
    val sourceEnd: Long? = null,
    val conversationId: Long? = null,                // 不是对话里来的就是空的
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
)

@Serializable
data class BackupConversation(
    val id: Long,
    val kind: String,                                // ConversationKind 的 name
    val title: String,
    val entryId: Long? = null,                       // 记录删了对话还在
    val refDate: Long? = null,                       // epoch day；只用于复盘
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
data class BackupMessage(
    val id: Long,
    val conversationId: Long,
    val role: String,                                // MessageRole 的 name
    val content: String,
    val attachments: List<Attachment> = emptyList(), // 当时附带过的资料的清单，不含正文
    val status: String,                              // MessageStatus 的 name
    val createdAt: Long,
)
