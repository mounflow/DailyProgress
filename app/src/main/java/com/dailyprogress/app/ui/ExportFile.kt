package com.dailyprogress.app.ui

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.OutputStream

/**
 * 把内容写进用户在系统文件选择器里新建（或者选中）的那个文件，从头写。
 * 打不开、写到一半失败：都当没导出，不往上抛（设计文档 5.4：“文件创建失败：什么都不做”）。
 * 写了一半的那个文件清成空的，免得留下一份看着完整、其实缺了后面的东西。
 * 返回有没有写完。
 */
suspend fun writeDocument(
    context: Context,
    uri: Uri,
    open: (Uri) -> OutputStream? = { context.contentResolver.openOutputStream(uri, "wt") },
    write: suspend (OutputStream) -> Unit,
): Boolean = withContext(Dispatchers.IO) {
    try {
        val stream = open(uri) ?: return@withContext false
        stream.use { write(it) }
        true
    } catch (_: IOException) {
        try {
            open(uri)?.use { it.write(ByteArray(0)) }
        } catch (_: IOException) {
        }
        false
    }
}
