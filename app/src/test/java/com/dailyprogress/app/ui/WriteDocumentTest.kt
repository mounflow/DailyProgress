package com.dailyprogress.app.ui

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream

@RunWith(RobolectricTestRunner::class)
class WriteDocumentTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun `the content lands in the file the user picked`() = runTest {
        val file = File.createTempFile("export", ".md")
        try {
            assertTrue(writeDocument(context, Uri.fromFile(file)) { it.write("你好，markdown".toByteArray()) })
            assertEquals("你好，markdown", file.readText())
            // 再导出一次到同一个文件：从头写，不接在旧内容后面
            assertTrue(writeDocument(context, Uri.fromFile(file)) { it.write("短".toByteArray()) })
            assertEquals("短", file.readText())
        } finally {
            file.delete()
        }
    }

    @Test fun `a place that cannot be opened is reported as not exported`() = runTest {
        var writes = 0
        assertFalse(writeDocument(context, Uri.parse("content://no.such.provider.example/x")) { it.write(ByteArray(4)); writes++ })
        assertFalse(writeDocument(context, Uri.EMPTY, open = { null }) { it.write(ByteArray(4)); writes++ })
        assertEquals(0, writes)
    }

    @Test fun `a write that fails half way leaves an empty file, not half of one`() = runTest {
        var opened = 0
        val second = ByteArrayOutputStream()
        val failing = object : OutputStream() {
            override fun write(b: Int) = throw IOException("磁盘满了")
        }
        val ok = writeDocument(context, Uri.EMPTY, open = { if (opened++ == 0) failing else second }) { it.write(ByteArray(64)) }
        assertFalse(ok)
        assertEquals(2, opened)
        assertEquals(0, second.size())
    }
}
