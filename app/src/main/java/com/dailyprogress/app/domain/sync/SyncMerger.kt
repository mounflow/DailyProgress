package com.dailyprogress.app.domain.sync

import com.dailyprogress.app.model.Attachment
import com.dailyprogress.app.model.BackupArtifact
import com.dailyprogress.app.model.BackupConfig
import com.dailyprogress.app.model.BackupConversation
import com.dailyprogress.app.model.BackupData
import com.dailyprogress.app.model.BackupEntry
import com.dailyprogress.app.model.BackupMessage
import com.dailyprogress.app.model.BackupPlan
import com.dailyprogress.app.model.BackupPlanRevision
import com.dailyprogress.app.model.BackupProgressLog
import com.dailyprogress.app.model.BackupTask
import com.dailyprogress.app.model.BackupTombstone

/**
 * 两台手机的数据合并（手机间同步）。只做纯计算，不碰数据库。
 *
 * 身份：计划和它下面的东西、记录、成果、对话、任务用创建时间（epoch 毫秒）认；进度记录用「计划 + 日期」认；
 * 消息用「对话 + 创建时间 + 角色」认。两台手机上同一条记录的 id 可能不同，合并后按创建时间重新编号，
 * 并把互相引用的 id 按新编号改好，所以谁合并都得到同一份（顺序无关），重复合并也不会变。
 *
 * 冲突：同一身份两边都有时，按最近更新时间（updatedAt）新的胜；时间一样时按内容比大小取固定的一边。
 * 删除：硬删除靠 [BackupData.tombstones] 里的标记，删除时间不早于这条记录的最后更新时间就不合并它；
 * 记录和成果进回收站是软删除（deletedAt 跟着行一起走，按 updatedAt 比新旧）。
 */
object SyncMerger {
    private data class NormArtifact(
        val key: Long, val title: String, val content: String, val artifactType: String,
        val sourceEntryKeys: List<Long>, val sourceStart: Long?, val sourceEnd: Long?,
        val conversationKey: Long?, val createdAt: Long, val updatedAt: Long, val deletedAt: Long?,
    )

    private data class NormConversation(
        val key: Long, val kind: String, val title: String, val entryKey: Long?, val refDate: Long?,
        val createdAt: Long, val updatedAt: Long,
    )

    private data class MessageKey(val conversationKey: Long, val createdAt: Long, val role: String)

    /** 一台手机上的数据，引用都换成身份（创建时间）。原始 id 只用来翻译引用 */
    private class Side(raw: BackupData) {
        private val planIdToKey = raw.plans.associate { it.id to it.createdAt }
        private val entryIdToKey = raw.entries.associate { it.id to it.createdAt }
        private val conversationIdToKey = raw.conversations.associate { it.id to it.createdAt }

        val plans: Map<Long, BackupPlan> = raw.plans.associateBy { it.createdAt }
        val revisions: List<Pair<Long, BackupPlanRevision>> = raw.planRevisions.mapNotNull { r ->
            planIdToKey[r.planId]?.let { it to r }
        }
        val logs: List<Pair<Long, BackupProgressLog>> = raw.progressLogs.mapNotNull { l ->
            planIdToKey[l.planId]?.let { it to l }
        }
        val tasks: Map<Long, BackupTask> = raw.tasks.associateBy { it.createdAt }
        val entries: Map<Long, BackupEntry> = raw.entries.associateBy { it.createdAt }
        val artifacts: Map<Long, NormArtifact> = raw.artifacts.associate { a ->
            a.createdAt to NormArtifact(
                key = a.createdAt, title = a.title, content = a.content, artifactType = a.artifactType,
                sourceEntryKeys = a.sourceEntryIds.mapNotNull { entryIdToKey[it] },
                sourceStart = a.sourceStart, sourceEnd = a.sourceEnd,
                conversationKey = a.conversationId?.let { conversationIdToKey[it] },
                createdAt = a.createdAt, updatedAt = a.updatedAt, deletedAt = a.deletedAt,
            )
        }
        val conversations: Map<Long, NormConversation> = raw.conversations.associate { c ->
            c.createdAt to NormConversation(
                key = c.createdAt, kind = c.kind, title = c.title,
                entryKey = c.entryId?.let { entryIdToKey[it] }, refDate = c.refDate,
                createdAt = c.createdAt, updatedAt = c.updatedAt,
            )
        }
        val messages: Map<MessageKey, BackupMessage> = raw.messages.mapNotNull { m ->
            conversationIdToKey[m.conversationId]?.let { conv ->
                MessageKey(conv, m.createdAt, m.role) to m
            }
        }.toMap()
    }

    fun merge(local: BackupData, remote: BackupData, exportedAt: String): BackupData {
        val l = Side(local)
        val r = Side(remote)
        val tombstones = (local.tombstones + remote.tombstones)
            .groupBy { it.key }
            .map { (key, list) -> BackupTombstone(key, list.maxOf { it.deletedAt }) }
            .sortedBy { it.key }
        val deadAt = tombstones.associate { it.key to it.deletedAt }
        fun deleted(key: String, updatedAt: Long): Boolean = deadAt[key]?.let { it >= updatedAt } ?: false

        // ---- 计划 ----
        val planKeys = (l.plans.keys + r.plans.keys).sorted()
        val plansByKey = LinkedHashMap<Long, BackupPlan>()
        for (key in planKeys) {
            val chosen = pickPlan(l.plans[key], r.plans[key]) ?: continue
            if (deleted(SyncKeys.plan(key), chosen.updatedAt)) continue
            plansByKey[key] = chosen
        }
        val planIdByKey = LinkedHashMap<Long, Long>()
        val outPlans = ArrayList<BackupPlan>()
        for ((key, plan) in plansByKey) {
            val id = outPlans.size + 1L
            planIdByKey[key] = id
            outPlans += plan.copy(id = id)
        }

        // ---- 计划版本：同一计划下按生效日期排；同一天里和当前配置一致的那条放最后，保证今天生效的就是当前配置 ----
        val revisionCandidates = LinkedHashMap<Long, MutableList<BackupPlanRevision>>()
        for ((planKey, rev) in l.revisions + r.revisions) {
            if (planKey !in plansByKey) continue
            revisionCandidates.getOrPut(planKey) { arrayListOf() }.add(rev)
        }
        val outRevisions = ArrayList<BackupPlanRevision>()
        var nextRevisionId = 1L
        for (planKey in plansByKey.keys) {
            val list = revisionCandidates[planKey].orEmpty()
            val current = configText(plansByKey.getValue(planKey).config)
            val distinct = LinkedHashMap<Pair<Long, String>, Pair<BackupPlanRevision, Boolean>>()
            for (rev in list) {
                val text = configText(rev.config)
                distinct.putIfAbsent(rev.effectiveFrom to text, rev to (text == current))
            }
            val ordered = distinct.values.sortedWith(
                compareBy<Pair<BackupPlanRevision, Boolean>> { it.first.effectiveFrom }
                    .thenBy { it.second }
                    .thenBy { configText(it.first.config) },
            )
            for ((rev, _) in ordered) {
                outRevisions += rev.copy(id = nextRevisionId++, planId = planIdByKey.getValue(planKey))
            }
        }

        // ---- 进度记录 ----
        val logCandidates = LinkedHashMap<Pair<Long, Long>, BackupProgressLog>()
        for ((planKey, log) in l.logs + r.logs) {
            if (planKey !in plansByKey) continue
            val slot = planKey to log.date
            val existing = logCandidates[slot]
            logCandidates[slot] = when {
                existing == null -> log
                log.updatedAt > existing.updatedAt -> log
                log.updatedAt < existing.updatedAt -> existing
                else -> if (compareValuesBy(log, existing, { it.value?.toString() ?: "null" }) >= 0) log else existing
            }
        }
        val outLogs = logCandidates.entries
            .filter { (slot, log) -> !deleted(SyncKeys.progress(slot.first, slot.second), log.updatedAt) }
            .sortedWith(compareBy({ planIdByKey.getValue(it.key.first) }, { it.key.second }))
            .map { (slot, log) -> log.copy(planId = planIdByKey.getValue(slot.first)) }

        // ---- 临时任务 ----
        val taskCandidates = LinkedHashMap<Long, BackupTask>()
        for ((key, task) in l.tasks.entries + r.tasks.entries) {
            val existing = taskCandidates[key]
            taskCandidates[key] = pick(existing, task, { it.updatedAt }) { a, b ->
                compareValuesBy(a, b, { it.title }, { it.date }, { it.doneAt ?: Long.MIN_VALUE }, { it.position })
            }!!
        }
        val outTasks = taskCandidates.entries
            .filter { (key, task) -> !deleted(SyncKeys.task(key), task.updatedAt) }
            .sortedWith(compareBy({ it.value.date }, { it.value.position }, { it.key }))
            .mapIndexed { index, (_, task) -> task.copy(id = index + 1L) }

        // ---- 记录 ----
        val entryCandidates = LinkedHashMap<Long, BackupEntry>()
        for ((key, entry) in l.entries.entries + r.entries.entries) {
            val existing = entryCandidates[key]
            entryCandidates[key] = pick(existing, entry, { it.updatedAt }) { a, b ->
                compareValuesBy(a, b, { it.title ?: "" }, { it.content }, { it.category ?: "" }, { it.tags.joinToString(",") }, { it.deletedAt ?: Long.MIN_VALUE })
            }!!
        }
        val entryIdByKey = LinkedHashMap<Long, Long>()
        val outEntries = ArrayList<BackupEntry>()
        for ((key, entry) in entryCandidates.filter { (key, e) -> !deleted(SyncKeys.entry(key), e.updatedAt) }.entries.sortedBy { it.key }) {
            val id = outEntries.size + 1L
            entryIdByKey[key] = id
            outEntries += entry.copy(id = id)
        }

        // ---- 对话 ----
        val conversationCandidates = LinkedHashMap<Long, NormConversation>()
        for ((key, conv) in l.conversations.entries + r.conversations.entries) {
            val existing = conversationCandidates[key]
            conversationCandidates[key] = pick(existing, conv, { it.updatedAt }) { a, b ->
                compareValuesBy(a, b, { it.kind }, { it.title }, { it.entryKey ?: Long.MIN_VALUE }, { it.refDate ?: Long.MIN_VALUE })
            }!!
        }
        val conversationIdByKey = LinkedHashMap<Long, Long>()
        val outConversations = ArrayList<BackupConversation>()
        for ((key, conv) in conversationCandidates.filter { (key, c) -> !deleted(SyncKeys.conversation(key), c.updatedAt) }.entries.sortedBy { it.key }) {
            val id = outConversations.size + 1L
            conversationIdByKey[key] = id
            outConversations += BackupConversation(
                id = id, kind = conv.kind, title = conv.title,
                entryId = conv.entryKey?.let { entryIdByKey[it] },
                refDate = conv.refDate, createdAt = conv.createdAt, updatedAt = conv.updatedAt,
            )
        }

        // ---- 消息 ----
        val messageCandidates = LinkedHashMap<MessageKey, BackupMessage>()
        for ((key, message) in l.messages.entries + r.messages.entries) {
            if (key.conversationKey !in conversationIdByKey) continue
            val existing = messageCandidates[key]
            messageCandidates[key] = if (existing == null) message else pickMessage(existing, message)
        }
        val outMessages = messageCandidates.entries
            .sortedWith(compareBy({ conversationIdByKey.getValue(it.key.conversationKey) }, { it.key.createdAt }, { it.key.role }, { it.value.content }))
            .mapIndexed { index, (key, message) ->
                message.copy(id = index + 1L, conversationId = conversationIdByKey.getValue(key.conversationKey))
            }

        // ---- 成果 ----
        val artifactCandidates = LinkedHashMap<Long, NormArtifact>()
        for ((key, artifact) in l.artifacts.entries + r.artifacts.entries) {
            val existing = artifactCandidates[key]
            artifactCandidates[key] = pick(existing, artifact, { it.updatedAt }) { a, b ->
                compareValuesBy(a, b, { it.title }, { it.content }, { it.artifactType }, { it.sourceEntryKeys.joinToString(",") }, { it.deletedAt ?: Long.MIN_VALUE })
            }!!
        }
        val outArtifacts = artifactCandidates.entries
            .filter { (key, artifact) -> !deleted(SyncKeys.artifact(key), artifact.updatedAt) }
            .sortedBy { it.key }
            .mapIndexed { index, (_, artifact) ->
                BackupArtifact(
                    id = index + 1L, title = artifact.title, content = artifact.content, artifactType = artifact.artifactType,
                    sourceEntryIds = artifact.sourceEntryKeys.mapNotNull { entryIdByKey[it] },
                    sourceStart = artifact.sourceStart, sourceEnd = artifact.sourceEnd,
                    conversationId = artifact.conversationKey?.let { conversationIdByKey[it] },
                    createdAt = artifact.createdAt, updatedAt = artifact.updatedAt, deletedAt = artifact.deletedAt,
                )
            }

        return BackupData(
            app = BackupData.APP,
            schemaVersion = BackupData.SCHEMA_VERSION,
            exportedAt = exportedAt,
            plans = outPlans,
            planRevisions = outRevisions,
            progressLogs = outLogs,
            tasks = outTasks,
            entries = outEntries,
            artifacts = outArtifacts,
            conversations = outConversations,
            messages = outMessages,
            tombstones = tombstones,
        )
    }

    /** 两边都有就取 updatedAt 新的；一样新时用 [tie] 比大小定胜负，保证谁先合并结果都一样 */
    private fun <T> pick(a: T?, b: T?, updatedAt: (T) -> Long, tie: (T, T) -> Int): T? {
        if (a == null) return b
        if (b == null) return a
        val cmp = updatedAt(a).compareTo(updatedAt(b))
        if (cmp != 0) return if (cmp > 0) a else b
        return if (tie(a, b) >= 0) a else b
    }

    private fun pickPlan(a: BackupPlan?, b: BackupPlan?): BackupPlan? = pick(a, b, { it.updatedAt }) { x, y ->
        compareValuesBy(x, y, { it.title }, { it.startDate }, { configText(it.config) })
    }

    private fun pickMessage(a: BackupMessage, b: BackupMessage): BackupMessage {
        val rank = { m: BackupMessage -> if (m.status == "OK") 1 else 0 }
        val r = rank(a).compareTo(rank(b))
        if (r != 0) return if (r > 0) a else b
        return if (a.content >= b.content) a else b
    }

    private fun configText(c: BackupConfig): String =
        listOf(c.scheduleType, c.weekDays, c.timesPerWeek, c.valueType, c.unit, c.targetValue, c.endDate, c.totalTarget, c.status).joinToString("|")
}
