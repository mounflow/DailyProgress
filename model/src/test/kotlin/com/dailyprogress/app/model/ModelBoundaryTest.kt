package com.dailyprogress.app.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** 这个模块只依赖标准库和序列化库：它被 ai 和 domain 引用，不能反过来牵扯应用 */
class ModelBoundaryTest {
    @Test fun `the model module has no dependencies on the app`() {
        val allowed = listOf("kotlin.", "kotlinx.serialization.", "java.", "javax.", "com.dailyprogress.app.model.")
        val files = File("src/main/kotlin").walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertEquals(true, files.isNotEmpty())
        val violations = files.flatMap { file ->
            file.readLines().filter { it.startsWith("import ") }.map { it.removePrefix("import ").trim() }
                .filter { imp -> allowed.none { imp.startsWith(it) } }.map { "${file.name}: $it" }
        }
        assertEquals(emptyList<String>(), violations)
    }
}
