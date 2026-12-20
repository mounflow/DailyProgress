package com.dailyprogress.app.domain.repository

import com.dailyprogress.app.domain.model.Task
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface TaskRepository {
    fun observeTasks(): Flow<List<Task>>                              // 按 (date, position, id) 升序
    suspend fun get(taskId: Long): Task?
    suspend fun add(title: String, date: LocalDate, done: Boolean = false): Long
    suspend fun update(taskId: Long, title: String, date: LocalDate)
    suspend fun setDone(taskId: Long, done: Boolean)
    suspend fun delete(taskId: Long)
    suspend fun restore(task: Task)                                  // 把删掉的任务按原 id、位置、完成时间放回去
}
