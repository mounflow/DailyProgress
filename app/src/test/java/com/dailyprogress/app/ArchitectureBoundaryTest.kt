package com.dailyprogress.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ArchitectureBoundaryTest {
    private val root = File("src/main/java/com/dailyprogress/app")

    private fun sources(pkg: String): List<File> {
        val files = File(root, pkg).walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("$pkg 下没有源码: ${root.absolutePath}", files.isNotEmpty())
        return files
    }

    private fun imports(file: File): List<String> =
        file.readLines().filter { it.startsWith("import ") }.map { it.removePrefix("import ").trim().substringBefore(' ') }

    private fun forbidden(pkg: String, prefixes: List<String>): List<String> =
        sources(pkg).flatMap { file ->
            imports(file).filter { imp -> prefixes.any { imp == it || imp.startsWith("$it.") } }.map { imp -> "${file.name}: $imp" }
        }

    @Test fun `ui does not depend on data`() {
        assertEquals(emptyList<String>(), forbidden("ui", listOf("com.dailyprogress.app.data")))
    }

    @Test fun `domain depends only on the standard library, java time, coroutines and the model module`() {
        val allowed = listOf(
            "kotlin.", "kotlinx.coroutines.", "java.", "javax.", "com.dailyprogress.app.domain.", "com.dailyprogress.app.model.", "com.dailyprogress.app.ai.",
        )
        val violations = sources("domain").flatMap { file ->
            imports(file).filter { imp -> allowed.none { imp.startsWith(it) } }.map { imp -> "${file.name}: $imp" }
        }
        assertEquals(emptyList<String>(), violations)
    }

    @Test fun `data does not depend on ui or di`() {
        assertEquals(emptyList<String>(), forbidden("data", listOf("com.dailyprogress.app.ui", "com.dailyprogress.app.di")))
    }

    private fun violations(pkg: String, allowed: List<String>): List<String> =
        sources(pkg).flatMap { file -> imports(file).filter { imp -> allowed.none { imp.startsWith(it) } }.map { imp -> "${file.name}: $imp" } }

    @Test fun `ai depends on nothing from android or the rest of the app`() {
        val allowed = listOf(
            "kotlin.", "java.", "javax.", "kotlinx.coroutines.", "kotlinx.serialization.", "okhttp3.",
            "com.dailyprogress.app.ai.", "com.dailyprogress.app.model.",
        )
        assertEquals(emptyList<String>(), violations("ai", allowed))
    }

    @Test fun `ui and data take only the model types from ai`() {
        for (pkg in listOf("ui", "data")) {
            val outsideModel = sources(pkg).flatMap { file ->
                imports(file).filter { it.startsWith("com.dailyprogress.app.ai.") && !it.startsWith("com.dailyprogress.app.ai.model.") }.map { "${file.name}: $it" }
            }
            assertEquals("$pkg 用了 ai 里不该它用的类型", emptyList<String>(), outsideModel)
        }
    }
}
