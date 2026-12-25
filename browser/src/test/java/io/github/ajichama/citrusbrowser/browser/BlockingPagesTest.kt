package io.github.ajichama.citrusbrowser.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockingPagesTest {
    private val pages = BlockingPages<Any>()
    private val tab = Any()

    @Test
    fun emptyPageDoesNotReplaceTheRequestedPage() {
        pages.open(tab, "https://example.com/")
        pages.show(tab, "about:blank")
        pages.open(tab, "data:text/html,x")
        assertEquals("https://example.com/", pages.url(tab))
        assertTrue(pages.isEnabled(tab) { true })
    }

    @Test
    fun unknownPageIsNotJudged() {
        assertNull(pages.url(tab))
        assertFalse(pages.isEnabled(tab) { error("判定しない") })
    }

    @Test
    fun judgesOncePerPage() {
        val judged = mutableListOf<String>()
        fun enabled() = pages.isEnabled(tab) { judged += it; it.endsWith("/a") }
        pages.open(tab, "https://example.com/a")
        assertTrue(enabled())
        pages.show(tab, "https://example.com/a")
        assertTrue(enabled())
        // 転送で、要求と違うページが表示された。
        pages.show(tab, "https://example.com/b")
        assertFalse(enabled())
        // 再読み込みでは、除外ページの設定が変わっているかもしれないので決め直す。
        pages.open(tab, "https://example.com/b")
        assertFalse(enabled())
        assertEquals(listOf("https://example.com/a", "https://example.com/b", "https://example.com/b"), judged)
    }

    @Test
    fun tabsAreIndependent() {
        val other = Any()
        pages.open(tab, "https://example.com/")
        pages.open(other, "https://example.net/")
        assertTrue(pages.isEnabled(tab) { it.contains("example.com") })
        assertFalse(pages.isEnabled(other) { it.contains("example.com") })
    }
}
