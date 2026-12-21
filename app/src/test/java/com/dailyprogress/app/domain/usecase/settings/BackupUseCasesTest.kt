package com.dailyprogress.app.domain.usecase.settings

import com.dailyprogress.app.data.export.BackupCodec
import com.dailyprogress.app.domain.repository.BackupFormat
import com.dailyprogress.app.domain.repository.BackupStore
import com.dailyprogress.app.model.BackupData
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

class BackupUseCasesTest {
    private class MemoryStore : BackupStore {
        var data: BackupData? = null
        var replaced = 0
        override suspend fun readAll(): BackupData = data ?: BackupData("DailyProgress", 1, "2026-12-19T22:30:00+08:00")
        override suspend fun replaceAll(data: BackupData) { replaced++; this.data = data }
    }

    private val empty = BackupData("DailyProgress", 1, "2026-12-19T22:30:00+08:00")
    private val codec: BackupFormat = BackupCodec

    private fun padded(limit: Int): InputStream {
        val text = codec.encode(empty)
        return ByteArrayInputStream((text + " ".repeat(limit - text.length)).toByteArray(Charsets.UTF_8))
    }

    @Test fun `a file up to the size limit is read in full`() = runTest {
        val store = MemoryStore()
        val useCases = BackupUseCases(store, codec, maxFileBytes = 200)
        assertEquals(ImportResult.DONE, useCases.importJson(padded(200)))
        assertEquals(1, store.replaced)
    }

    @Test fun `a file past the size limit is refused without touching the data`() = runTest {
        val store = MemoryStore()
        store.data = empty
        val useCases = BackupUseCases(store, codec, maxFileBytes = 200)
        assertEquals(ImportResult.UNRECOGNISED, useCases.importJson(padded(201)))
        assertEquals(0, store.replaced)
        // 默认的上限是个有限数：选错的大文件不会被整个读进内存
        assertTrue(BackupUseCases.MAX_FILE_BYTES in 1_000_000..100_000_000)
    }
}
