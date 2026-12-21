package com.dailyprogress.app.domain.repository

import com.dailyprogress.app.model.EntryDraft
import kotlinx.coroutines.flow.Flow

/** 本机的设置，不进备份：现在只有快速记录页的那一份草稿 */
interface AppSettingsRepository {
    fun observeDraft(): Flow<EntryDraft>
    suspend fun setDraft(draft: EntryDraft)
    suspend fun clearDraft()
}
