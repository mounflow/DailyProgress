package com.dailyprogress.app.domain.sync

/**
 * 手机间同步用的稳定身份和删除标记的 key。
 * 记录本身用创建时间（毫秒）区分：同一条记录在两台手机上创建时间相同，id 可以不一样。
 * 硬删除（计划、任务、清空的进度、彻底删掉的记录和成果、删掉的对话）在 sync_tombstone 里留一条，key 用这里的格式。
 */
object SyncKeys {
    fun plan(createdAt: Long): String = "plan:$createdAt"
    fun task(createdAt: Long): String = "task:$createdAt"
    fun entry(createdAt: Long): String = "entry:$createdAt"
    fun artifact(createdAt: Long): String = "artifact:$createdAt"
    fun conversation(createdAt: Long): String = "conversation:$createdAt"
    fun progress(planCreatedAt: Long, date: Long): String = "progress:$planCreatedAt:$date"
}
