package com.dailyprogress.app.domain.usecase.today

import com.dailyprogress.app.domain.model.ValueType
import com.dailyprogress.app.domain.repository.ProgressRepository
import com.dailyprogress.app.domain.stats.ProgressInput
import com.dailyprogress.app.domain.stats.ProgressValue
import kotlinx.coroutines.CancellationException
import java.time.LocalDate

class RecordProgress(private val progressRepository: ProgressRepository) {
    /** 有记录就清除，没有就打卡 */
    suspend fun toggleCheckIn(planId: Long, date: LocalDate): Result<Unit> = attempt {
        if (progressRepository.get(planId, date) != null) progressRepository.delete(planId, date)
        else progressRepository.save(planId, date, null)
    }

    suspend fun saveText(planId: Long, date: LocalDate, text: String, valueType: ValueType): Result<Unit> =
        when (val parsed = ProgressValue.parse(text, valueType)) {
            is ProgressInput.Valid -> saveNumber(planId, date, parsed.value)
            is ProgressInput.Invalid -> Result.failure(IllegalArgumentException(parsed.message))
        }

    suspend fun saveNumber(planId: Long, date: LocalDate, value: Double): Result<Unit> = attempt {
        progressRepository.save(planId, date, value)
    }

    suspend fun clear(planId: Long, date: LocalDate): Result<Unit> = attempt {
        progressRepository.delete(planId, date)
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
