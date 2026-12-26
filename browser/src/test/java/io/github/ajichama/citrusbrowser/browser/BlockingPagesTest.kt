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
        assertEquals(true, pages.isEnabled(tab) { true })
    }

    @Test
    fun unknownPageIsNotJudged() {
        assertNull(pages.url(tab))
        assertEquals(false, pages.isEnabled(tab) { error("判定しない") })
    }

    @Test
    fun judgesOncePerPage() {
        val judged = mutableListOf<String>()
        fun enabled() = pages.isEnabled(tab) { judged += it; it.endsWith("/a") } == true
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
        assertEquals(true, pages.isEnabled(tab) { it.contains("example.com") })
        assertEquals(false, pages.isEnabled(other) { it.contains("example.com") })
    }

    /** フィルタの読み込みに間に合わなかったときは、決めたことにしない。 */
    @Test
    fun undecidedIsNotRemembered() {
        pages.open(tab, "https://example.com/")
        assertNull(pages.isEnabled(tab) { null })
        assertEquals(true, pages.isEnabled(tab) { true })
    }

    /** 除外ページやフィルタが変わったら、開いているページも決め直す。変わる前から決めている途中の結果も残さない。 */
    @Test
    fun judgesAgainAfterTheSettingsChange() {
        pages.open(tab, "https://example.com/")
        assertEquals(true, pages.isEnabled(tab) { true })
        pages.invalidate()
        assertEquals("https://example.com/", pages.url(tab))
        assertEquals(true, pages.isEnabled(tab) { pages.invalidate(); true })
        assertEquals(false, pages.isEnabled(tab) { false })
    }
}
