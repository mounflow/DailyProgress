package com.dailyprogress.app.testutil

import com.dailyprogress.app.domain.repository.AppSettingsRepository
import com.dailyprogress.app.model.EntryDraft
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** 内存里的设置仓库：草稿同步可读，记下每一次写 */
class FakeSettingsRepository : AppSettingsRepository {
    val draft = MutableStateFlow(EntryDraft())
    val writes = mutableListOf<EntryDraft>()

    override fun observeDraft(): Flow<EntryDraft> = draft
    override suspend fun setDraft(draft: EntryDraft) {
        writes += draft
        this.draft.value = draft
    }
    override suspend fun clearDraft() {
        writes += EntryDraft()
        draft.value = EntryDraft()
    }
}
