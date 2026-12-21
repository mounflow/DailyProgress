package com.dailyprogress.app.domain.usecase.settings

import com.dailyprogress.app.domain.repository.BackupFormat
import com.dailyprogress.app.domain.repository.BackupStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import kotlin.coroutines.cancellation.CancellationException

enum class ImportResult { DONE, UNRECOGNISED, FAILED }

/** 导出全部数据（JSON）、导入（PRD 8.1） */
class BackupUseCases(private val store: BackupStore, private val format: BackupFormat, private val maxFileBytes: Int = MAX_FILE_BYTES) {
    companion object {
        /** 备份文件最多多大。选错的大文件不整个读进内存：超过就当“文件无法识别” */
        const val MAX_FILE_BYTES = 32 * 1024 * 1024
    }

    /** 把全部数据写成一个 JSON 文件。写不出去会抛 IOException，由调用的一方决定怎么办 */
    suspend fun exportJson(out: OutputStream) {
        val text = format.encode(store.readAll())
        withContext(Dispatchers.IO) { out.write(text.toByteArray(Charsets.UTF_8)) }
    }

    /**
     * 导入四步：读文件并解析；校验（见 [problems]）；换掉全部数据。
     * 文件不是这个格式、或者校验不过：UNRECOGNISED，数据一点没动。写入中途出错：FAILED，事务已经回滚，数据也没动。
     */
    suspend fun importJson(input: InputStream): ImportResult {
        val data = try {
            withContext(Dispatchers.IO) { readBounded(input, maxFileBytes)?.toString(Charsets.UTF_8)?.let { format.decode(it) } }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return ImportResult.UNRECOGNISED
        if (data.problems().isNotEmpty()) return ImportResult.UNRECOGNISED
        return try {
            store.replaceAll(data)
            ImportResult.DONE
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ImportResult.FAILED
        }
    }

    /** 最多读 [limit] 个字节，再多就是 null（选错的文件不整个读进内存）。不关这个流 */
    private fun readBounded(input: InputStream, limit: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            if (out.size() + n > limit) return null
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }
}
