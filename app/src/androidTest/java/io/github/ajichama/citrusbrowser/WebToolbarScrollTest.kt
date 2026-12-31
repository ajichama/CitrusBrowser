/*
 * Copyright (C) 2026 CitrusBrowser contributors
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
 * Unless required by applicable law or agreed to in writing, software distributed
 * under the License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR
 * CONDITIONS OF ANY KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations under the License.
 */

package io.github.ajichama.citrusbrowser

import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import io.github.ajichama.citrusbrowser.ui.settings.container.ToolbarContainer
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 「Webバー」「Webバー (固定)」に置いたツールバーが、ページの先頭に重ならず、読み進めると隠れ、
 * ページの一番上でだけ現れることを、実際に画面を触って確かめる（#154）。
 *
 * 設定は保存せずにこのプロセスの中の値だけを変え、最後に戻す。
 */
@RunWith(AndroidJUnit4::class)
class WebToolbarScrollTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val containers = listOf(AppPrefs.toolbar_url, AppPrefs.toolbar_tab, AppPrefs.toolbar_progress, AppPrefs.toolbar_custom1)
    private lateinit var saved: List<List<Int>>
    private var pullToRefresh = false

    @Before
    fun save() {
        saved = containers.map { listOf(it.location.get(), it.location_landscape.get(), it.visibility.get()) }
        pullToRefresh = AppPrefs.pull_to_refresh.get()
        // 一番上でさらに引いたときに、ページを読み込み直さないようにする。
        AppPrefs.pull_to_refresh.set(false)
    }

    @After
    fun restore() {
        containers.zip(saved).forEach { (container, values) ->
            container.location.set(values[0])
            container.location_landscape.set(values[1])
            container.visibility.set(values[2])
        }
        AppPrefs.pull_to_refresh.set(pullToRefresh)
    }

    @Test
    fun webBarDoesNotCoverPageAndReturnsOnlyAtTop() = barReturnsOnlyAtTop(WEB)

    @Test
    fun fixedWebBarDoesNotCoverPageAndReturnsOnlyAtTop() = barReturnsOnlyAtTop(WEB_FIXED)

    private fun barReturnsOnlyAtTop(location: Int) = withBars(url = location, tab = BOTTOM_ALWAYS) { fixture ->
        val id = fixture.newTab()
        loadTallPage(fixture, id, "webbar_top")
        fixture.await("開いた直後は、バーがページの上に重ならずに見える") { fixture.urlBar() != null && fixture.barsAbovePage(id) }

        swipe(1700, 700)
        fixture.await("読み進めると、バーが隠れる") { fixture.scrollY(id) > 300 && fixture.urlBar() == null }

        swipe(900, 1100)
        Thread.sleep(700)
        assertTrue("ページの途中のまま: ${fixture.scrollY(id)}", fixture.scrollY(id) > 50)
        assertTrue("ページの途中で少し戻しても、バーは現れない", fixture.urlBar() == null)

        // ページの側が先頭へ移したとき（ページの中の「先頭へ」のリンクなど）。
        fixture.eval(id, "window.scrollTo(0,0)")
        fixture.await("ページが先頭へ移ると、バーが現れる") { fixture.urlBar() != null && fixture.barsAbovePage(id) }

        swipe(1700, 900)
        fixture.await("もう一度隠れる") { fixture.urlBar() == null }
        repeat(3) { swipe(700, 1700) }
        fixture.await("指で一番上まで戻すと、バーが現れる") {
            fixture.scrollY(id) == 0 && fixture.urlBar() != null && fixture.barsAbovePage(id)
        }
    }

    @Test
    fun topBarStillReturnsInTheMiddleOfPageWhileWebBarStaysHidden() = withBars(url = WEB, tab = TOP) { fixture ->
        val id = fixture.newTab()
        loadTallPage(fixture, id, "webbar_with_top")
        fixture.await("どちらも、ページに重ならずに見える") {
            fixture.urlBar() != null && fixture.tabBar() != null && fixture.barsAbovePage(id)
        }
        swipe(1700, 700)
        fixture.await("読み進めると、どちらも隠れる") { fixture.urlBar() == null && fixture.tabBar() == null }

        swipe(900, 1300)
        fixture.await("ページの途中で戻すと、上部のバーだけが現れる") { fixture.tabBar() != null }
        Thread.sleep(700)
        assertTrue("ページの途中のまま", fixture.scrollY(id) > 50)
        assertTrue("Webバーは、ページの途中では現れない", fixture.urlBar() == null)
    }

    /** 1画面に収まるページの動きは「引っ張って更新」に届くが、ツールバーには伝わらない（#220）。 */
    @Test
    fun barsStayOnShortPageWithPullToRefresh() {
        AppPrefs.pull_to_refresh.set(true)
        withBars(url = WEB, tab = TOP) { fixture ->
            val id = fixture.newTab()
            fixture.load(id, fixture.server.page("webbar_short"))
            // 読み込みの途中は、隠れたバーが自動では戻らないので、伝わったかどうかがそのまま見える。
            val loading = fixture.server.page("webbar_short_loading", gated = true)
            fixture.onActivity { it.loadUrl(fixture.tab(id), loading.url, false) }
            fixture.await("読み込みの途中で、1画面に収まるページが見える") {
                fixture.server.requests(loading) == 1 && fixture.eval(id, "!!document.getElementById('fixtureText')") == "true" &&
                    fixture.onActivity { fixture.tab(id).run { !isFinished && mWebView.swipeEnable && !mWebView.isScrollable } }
            }
            swipe(1700, 700)
            assertTrue("読み込みの途中で上へ動かしても、どちらのバーも隠れない", fixture.urlBar() != null && fixture.tabBar() != null)
            fixture.server.releaseAndAwait(loading)
            fixture.awaitPage(id, loading)
            swipe(1700, 700)
            assertTrue("読み込みが終わった後も、どちらのバーも隠れない", fixture.urlBar() != null && fixture.tabBar() != null)
        }
    }

    @Test
    fun webBarIsShownAfterMovingToTabAtTop() = withBars(url = WEB_FIXED, tab = BOTTOM_ALWAYS) { fixture ->
        val top = fixture.newTab()
        loadTallPage(fixture, top, "webbar_tab_top")
        val scrolled = fixture.newTab()
        loadTallPage(fixture, scrolled, "webbar_tab_scrolled")
        swipe(1700, 700)
        fixture.await("バーが隠れる") { fixture.urlBar() == null }

        fixture.onActivity { it.setCurrentTab(it.indexOf(top)) }
        fixture.await("一番上を表示しているタブへ移ると、バーが現れる") { fixture.urlBar() != null && fixture.barsAbovePage(top) }
        assertFalse("移った先のページは動かない", fixture.scrollY(top) != 0)
    }

    @Test
    fun bottomBarReturnsTogetherWithWebBarAtTop() = bottomBarReturnsAtTop(progress = BOTTOM_ALWAYS)

    /** 「上部」にもバーがあるときは、下部のバーは「上部」のバーに合わせて動く。 */
    @Test
    fun bottomBarReturnsTogetherWithWebBarAndTopBarAtTop() = bottomBarReturnsAtTop(progress = TOP)

    private fun bottomBarReturnsAtTop(progress: Int) = withBars(url = WEB, tab = BOTTOM, progress = progress) { fixture ->
        val top = fixture.newTab()
        loadTallPage(fixture, top, "webbar_bottom_top")
        val id = fixture.newTab()
        loadTallPage(fixture, id, "webbar_bottom")
        fixture.await("開いた直後は、上下のバーが見える") { fixture.urlBar() != null && fixture.tabBar() != null }

        swipe(1700, 700)
        fixture.await("読み進めると、上下とも隠れる") { fixture.urlBar() == null && fixture.tabBar() == null }
        fixture.eval(id, "window.scrollTo(0,0)")
        fixture.await("ページが先頭へ移ると、Webバーが現れる") { fixture.urlBar() != null }
        fixture.await("ページが先頭へ移ると、下部のバーも現れる") { fixture.tabBar() != null }

        swipe(1700, 700)
        fixture.await("もう一度、上下とも隠れる") { fixture.urlBar() == null && fixture.tabBar() == null }
        fixture.onActivity { it.setCurrentTab(it.indexOf(top)) }
        fixture.await("一番上を表示しているタブへ移ると、Webバーが現れる") { fixture.urlBar() != null }
        fixture.await("一番上を表示しているタブへ移ると、下部のバーも現れる") { fixture.tabBar() != null }
    }

    private fun withBars(url: Int, tab: Int, progress: Int = BOTTOM_ALWAYS, test: (WebViewEngineNavigationFixture) -> Unit) = withEngineNavigationFixture { fixture ->
        place(AppPrefs.toolbar_url, url)
        place(AppPrefs.toolbar_tab, tab)
        place(AppPrefs.toolbar_progress, progress)
        place(AppPrefs.toolbar_custom1, BOTTOM_ALWAYS)
        fixture.recreate()
        fixture.reapplyPreferences()
        try {
            test(fixture)
        } finally {
            restore()
            fixture.recreate()
            fixture.reapplyPreferences()
        }
    }

    private fun place(container: ToolbarContainer, location: Int) {
        container.location.set(location)
        container.location_landscape.set(-1)
        container.visibility.set(0x01)
    }

    private fun loadTallPage(fixture: WebViewEngineNavigationFixture, id: Long, name: String) {
        fixture.load(id, fixture.server.page(name))
        fixture.eval(id, "var d=document.createElement('div');d.style.height='6000px';document.body.appendChild(d);document.body.offsetHeight")
        // スクロールできるかは、範囲を計算したときに更新される。ページの中身を後から足したので、ここで計算を促す。
        fixture.await("縦に長いページになる") {
            fixture.onActivity { fixture.tab(id).mWebView.run { computeVerticalScrollRangeMethod(); isScrollable } }
        }
    }

    private fun WebViewEngineNavigationFixture.scrollY(id: Long): Int = onActivity { tab(id).mWebView.webScrollY }

    private fun WebViewEngineNavigationFixture.urlBar(): Rect? = onActivity { visibleOnScreen(it.toolbarManager.urlBar) }

    private fun WebViewEngineNavigationFixture.tabBar(): Rect? = onActivity { visibleOnScreen(it.toolbarManager.tabBar) }

    /** 見えている上のバーの下の端が、ページの表示の上の端より上にあるか。 */
    private fun WebViewEngineNavigationFixture.barsAbovePage(id: Long): Boolean = onActivity { activity ->
        val page = IntArray(2).also { tab(id).mWebView.view.getLocationOnScreen(it) }[1]
        listOf(activity.toolbarManager.urlBar, activity.toolbarManager.tabBar)
            .mapNotNull { visibleOnScreen(it) }
            .filter { it.top < activity.window.decorView.height / 2 }
            .all { it.bottom <= page + 1 }
    }

    /** 画面に見えている部分。半分より多く隠れていれば null。 */
    private fun visibleOnScreen(view: View): Rect? {
        val rect = Rect()
        if (!view.isShown || view.height <= 0 || !view.getGlobalVisibleRect(rect)) return null
        return rect.takeIf { it.height() * 2 > view.height }
    }

    /** 画面の中ほどを、縦に指でなぞる。 */
    private fun swipe(fromY: Int, toY: Int) {
        val metrics = instrumentation.targetContext.resources.displayMetrics
        // 座標は高さ 2400 の画面でのもの。端末の大きさに合わせて直す。
        fun y(value: Int) = value * metrics.heightPixels / 2400
        val command = "input swipe ${metrics.widthPixels / 2} ${y(fromY)} ${metrics.widthPixels / 2} ${y(toY)} 600"
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes() }
        Thread.sleep(400)
    }

    private companion object {
        /** ツールバーの位置の値（ToolbarManager の LOCATION_*）。 */
        const val TOP = 0
        const val BOTTOM = 1
        const val WEB = 2
        const val WEB_FIXED = 3
        const val BOTTOM_ALWAYS = 8
    }
}
