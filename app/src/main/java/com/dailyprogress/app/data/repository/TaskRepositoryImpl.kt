package com.dailyprogress.app.data.repository

import com.dailyprogress.app.data.db.dao.TaskDao
import com.dailyprogress.app.data.db.entity.TaskEntity
import com.dailyprogress.app.data.db.toDomain
import com.dailyprogress.app.data.db.toEntity
import com.dailyprogress.app.domain.model.Task
import com.dailyprogress.app.domain.model.charCount
import com.dailyprogress.app.domain.repository.TaskRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.LocalDate

class TaskRepositoryImpl(private val dao: TaskDao, private val clock: Clock) : TaskRepository {
    override fun observeTasks(): Flow<List<Task>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun get(taskId: Long): Task? = dao.get(taskId)?.toDomain()

    override suspend fun add(title: String, date: LocalDate, done: Boolean): Long {
        val clean = validateTitle(title)
        val now = clock.millis()
        val position = dao.maxPosition(date.toEpochDay()) + 1
        return dao.insert(
            TaskEntity(
                title = clean,
                date = date.toEpochDay(),
                doneAt = if (done) now else null,
                createdAt = now,
                position = position,
            ),
        )
    }

    override suspend fun update(taskId: Long, title: String, date: LocalDate) {
        val clean = validateTitle(title)
        val existing = existing(taskId)
        dao.update(existing.copy(title = clean, date = date.toEpochDay()))
    }

    override suspend fun setDone(taskId: Long, done: Boolean) {
        val existing = existing(taskId)
        dao.update(existing.copy(doneAt = if (done) clock.millis() else null))
    }

    override suspend fun delete(taskId: Long) = dao.delete(taskId)

    override suspend fun restore(task: Task) {
        dao.insertIgnore(task.toEntity())
    }

    private suspend fun existing(taskId: Long): TaskEntity =
        dao.get(taskId) ?: throw IllegalArgumentException("任务不存在")

    private fun validateTitle(title: String): String {
        val clean = title.trim()
        if (clean.isEmpty()) throw IllegalArgumentException("任务标题不能为空")
        if (clean.charCount() > 100) throw IllegalArgumentException("任务标题最多 100 字")
        return clean
    }
}
