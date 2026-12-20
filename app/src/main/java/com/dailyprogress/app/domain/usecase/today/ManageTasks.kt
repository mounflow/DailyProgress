package com.dailyprogress.app.domain.usecase.today

import com.dailyprogress.app.domain.model.Task
import com.dailyprogress.app.domain.repository.TaskRepository
import kotlinx.coroutines.CancellationException
import java.time.LocalDate

class ManageTasks(private val taskRepository: TaskRepository) {
    suspend fun add(title: String, date: LocalDate): Result<Long> = try {
        Result.success(taskRepository.add(title, date))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun update(taskId: Long, title: String, date: LocalDate): Result<Unit> = attempt {
        taskRepository.update(taskId, title, date)
    }

    suspend fun setDone(taskId: Long, done: Boolean, today: LocalDate): Result<Unit> = attempt {
        val task = taskRepository.get(taskId) ?: throw IllegalArgumentException("任务不存在")
        if (done && task.date.isAfter(today)) throw IllegalArgumentException("还没到这一天，暂时不能完成")
        taskRepository.setDone(taskId, done)
    }

    suspend fun delete(taskId: Long): Result<Unit> = attempt {
        taskRepository.delete(taskId)
    }

    suspend fun restore(task: Task): Result<Unit> = attempt {
        taskRepository.restore(task)
    }

    private suspend fun attempt(block: suspend () -> Unit): Result<Unit> = try {
        block()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
