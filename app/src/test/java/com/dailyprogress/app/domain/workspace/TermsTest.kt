package com.dailyprogress.app.domain.workspace

import org.junit.Assert.assertEquals
import org.junit.Test

class TermsTest {
    @Test fun `technical terms are lower-cased identifiers with punctuation trimmed`() {
        assertEquals(
            listOf("rt-thread", "valgrind", "malloc", "_ptr1"),
            Terms.technicalTerms("用 valgrind 和 RT-Thread 跟踪 malloc. 还有 _ptr1"),
        )
    }

    @Test fun `stop words and single letters are dropped`() {
        assertEquals(listOf("language", "runtime", "module"), Terms.technicalTerms("The C language and the runtime of this module"))
        assertEquals(emptyList<String>(), Terms.technicalTerms("这是一个没有技术词的句子。"))
        assertEquals(emptyList<String>(), Terms.technicalTerms("x __ 12 34 . -"))
        assertEquals(listOf("abc", "a1"), Terms.technicalTerms("a1 1abc"))
    }

    @Test fun `a record keeps at most twelve terms, the most frequent first`() {
        val text = (1..15).joinToString(" ") { "word$it" } + " word7 word7 word7"
        val terms = Terms.technicalTerms(text)
        assertEquals(12, terms.size)
        assertEquals("word7", terms.first())
        assertEquals(12, terms.toSet().size)
    }

    @Test fun `the order breaks ties by length and then by first appearance`() {
        // 出现多的在最前；同样出现一次时长的在前；一样长的先出现的在前
        assertEquals(listOf("beta", "gamma_long", "alpha_long"), Terms.technicalTerms("beta gamma_long alpha_long beta"))
        // zz 和 zz_long 是两个不同的词，各出现一次
        assertEquals(listOf("aa_long", "zz_long", "zz"), Terms.technicalTerms("zz aa_long zz_long"))
    }
}
