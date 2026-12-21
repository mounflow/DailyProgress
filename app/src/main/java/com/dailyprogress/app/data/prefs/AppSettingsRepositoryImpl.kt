package com.dailyprogress.app.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.dailyprogress.app.domain.repository.AppSettingsRepository
import com.dailyprogress.app.model.EntryDraft
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.io.IOException

class AppSettingsRepositoryImpl(private val store: DataStore<Preferences>) : AppSettingsRepository {
    private val json = Json { encodeDefaults = false; ignoreUnknownKeys = true }

    override fun observeDraft(): Flow<EntryDraft> = store.data
        .map { it[DRAFT]?.let(::decode) ?: EntryDraft() }
        // 读不出来（磁盘正忙等）就当没有草稿：读草稿不该让页面报错
        .catch { if (it is IOException) emit(EntryDraft()) else throw it }

    // 写不下去也一样不往上抛：存不下草稿不该让“记一条”失败
    override suspend fun setDraft(draft: EntryDraft) {
        try {
            store.edit { it[DRAFT] = json.encodeToString(EntryDraft.serializer(), draft) }
        } catch (_: IOException) {
        }
    }

    override suspend fun clearDraft() {
        try {
            store.edit { it.remove(DRAFT) }
        } catch (_: IOException) {
        }
    }

    /** 以前的版本留下的、或者认不出来的内容：当没有草稿 */
    private fun decode(text: String): EntryDraft = runCatching { json.decodeFromString(EntryDraft.serializer(), text) }.getOrDefault(EntryDraft())

    private companion object {
        val DRAFT = stringPreferencesKey("entry_draft")
    }
}
