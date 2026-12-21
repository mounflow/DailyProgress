package com.dailyprogress.app.data.prefs

import com.dailyprogress.app.domain.repository.AppSettingsRepository
import com.dailyprogress.app.model.EntryDraft
import com.dailyprogress.app.testutil.testDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.Assert.assertTrue
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class AppSettingsRepositoryImplTest {
    @Test fun `the draft survives being written and read again, and can be cleared`() = runTest {
        val t = testDataStore()
        val repo: AppSettingsRepository = AppSettingsRepositoryImpl(t.store)
        try {
            assertEquals(EntryDraft(), repo.observeDraft().first())
            val draft = EntryDraft(title = "标题", content = "没写完的话", category = "技术", tags = listOf("a", "b"))
            repo.setDraft(draft)
            assertEquals(draft, repo.observeDraft().first())
            repo.clearDraft()
            assertEquals(EntryDraft(), repo.observeDraft().first())
        } finally {
            t.close()
        }
    }

    @Test fun `a damaged settings file reads as empty and can be written again`() = runTest {
        val file = File.createTempFile("settings", ".preferences_pb")
        file.writeBytes(byteArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9))
        val t = testDataStore(file)
        val repo: AppSettingsRepository = AppSettingsRepositoryImpl(t.store)
        try {
            assertEquals(EntryDraft(), repo.observeDraft().first())
            repo.setDraft(EntryDraft(content = "新的"))
            assertEquals("新的", repo.observeDraft().first().content)
        } finally {
            t.close()
        }
    }

    @Test fun `a settings file that cannot be written does not break anything`() = runTest {
        val dir = File.createTempFile("settings-dir", "").apply { delete(); mkdirs() }
        val t = testDataStore(File(dir, "settings.preferences_pb"))
        val repo: AppSettingsRepository = AppSettingsRepositoryImpl(t.store)
        try {
            repo.setDraft(EntryDraft(content = "旧的"))
            assertTrue(dir.setWritable(false, false))
            // 存不下去就算了，不往上抛：草稿不值得让“记一条”失败
            repo.setDraft(EntryDraft(content = "新的"))
            repo.clearDraft()
            assertEquals("旧的", repo.observeDraft().first().content)
        } finally {
            dir.setWritable(true, true)
            t.close()
            dir.deleteRecursively()
        }
    }
}
