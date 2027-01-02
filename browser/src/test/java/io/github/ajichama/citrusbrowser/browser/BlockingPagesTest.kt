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

    private val allowed = { url: String -> !url.contains("/excluded") }
    private fun enabledFor(source: String, closed: Any? = null) = pages.isEnabledFor(source, { it !== closed }, allowed)

    /** 同じサイトを開いているタブに除外ページが1つでもあれば、どのタブの通信か分からないので止めない。 */
    @Test
    fun workerIsJudgedByTheOpenPagesOfItsSite() {
        val other = Any()
        pages.open(tab, "https://example.com/a")
        assertTrue(enabledFor("https://example.com/"))
        pages.open(other, "https://example.com/excluded")
        assertFalse(enabledFor("https://example.com/"))
        assertTrue("閉じたページは見ない", enabledFor("https://example.com/", closed = other))
        pages.open(other, "https://example.net/excluded")
        assertTrue("ほかのサイトの除外ページは関係ない", enabledFor("https://example.com/"))
    }

    /** スキームやポートが違えば、別の Service Worker になる。 */
    @Test
    fun workerSiteIncludesTheSchemeAndPort() {
        val other = Any()
        pages.open(tab, "https://example.com/a")
        for (url in listOf("http://example.com/excluded", "https://example.com:8443/excluded", "https://www.example.com/excluded")) {
            pages.open(other, url)
            assertTrue(url, enabledFor("https://example.com:443/x"))
        }
    }

    /** ほかのサイトのページに埋め込まれた枠の Service Worker は、開いているすべてのページで見る。ページがなければ止めない。 */
    @Test
    fun workerOfAnEmbeddedSiteIsJudgedByAllOpenPages() {
        assertFalse(enabledFor("https://frame.example/"))
        pages.open(tab, "https://example.com/a")
        assertTrue(enabledFor("https://frame.example/"))
        pages.open(Any().also { others += it }, "https://example.com/excluded")
        assertFalse(enabledFor("https://frame.example/"))
    }

    private val others = mutableListOf<Any>()

    /** 遮断数を0に戻すのは、要求の通知で戻していないページの始まりだけ。 */
    @Test
    fun startOfAnUnannouncedPageIsNew() {
        val url = "https://example.com/"
        pages.open(tab, url)
        pages.show(tab, url)
        assertFalse("要求の通知で始まったページ", pages.start(tab, url))
        // Service Worker が返したページ。画面への通知は、文書の始まりより後にも先にも届く。
        assertTrue("再読み込み", pages.start(tab, url))
        pages.reopen(tab, url)
        pages.invalidate()
        assertTrue("もう一度の再読み込み", pages.start(tab, url))
        assertTrue("別のページ", pages.start(tab, "https://example.com/b"))
        assertFalse(pages.start(tab, "about:blank"))
    }
}
