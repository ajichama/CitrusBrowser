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

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.webkit.WebView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 「引っ張って更新」を使う設定で、縦にはじいて次へ進むページの操作が取り消されないことと、
 * 一番上で下へ引けば読み込み直すことを、実際に画面を触って確かめる（#117・#220）。
 * 1画面に収まるページでも、縦に長いページと同じように読み込み直す。ページ全体のスクロールを止めているページ
 * （overflow）と、サイトが止めているページ（overscroll-behavior）では、読み込み直さない。
 *
 * 設定は保存せずにこのプロセスの中の値だけを変え、最後に戻す。
 */
@RunWith(AndroidJUnit4::class)
class PullToRefreshSwipeTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private var saved = false

    @Before
    fun enable() {
        saved = AppPrefs.pull_to_refresh.get()
        AppPrefs.pull_to_refresh.set(true)
    }

    @After
    fun restore() = AppPrefs.pull_to_refresh.set(saved)

    @Test(timeout = 60_000)
    fun swipeUpThatStartsWithSmallDownwardDriftReachesPage() = withPage("swipe_page", SWIPE_PAGE) { fixture, id, page ->
        repeat(2) { flick(1700, 1000) }
        fixture.await("まっすぐ上へはじくと、次へ進む") { fixture.eval(id, "window.__count") == "2" }
        // 押した直後に、指が少しだけ下へぶれてから上へはじく。
        repeat(3) { flick(1700, 1000, drift = 60) }
        Thread.sleep(300)
        assertEquals("取り消された操作の数", "0", fixture.eval(id, "window.__cancelled"))
        assertEquals("下へぶれてから上へはじいても、次へ進む", "5", fixture.eval(id, "window.__count"))
        repeat(2) { flick(1000, 1700) }
        fixture.await("下へはじくと、前へ戻る") { fixture.eval(id, "window.__count") == "3" }
        assertEquals("取り消された操作の数", "0", fixture.eval(id, "window.__cancelled"))
        assertEquals("読み込み直していない", 1, fixture.server.requests(page))
    }

    @Test(timeout = 60_000)
    fun swipeUpWithDownwardDriftScrollsTallPageFromTop() = withPage("drift_page", TALL_PAGE) { fixture, id, page ->
        flick(1700, 1000, drift = 60)
        fixture.await("一番上で下へぶれてから上へはじいても、読み進む") { fixture.onActivity { fixture.tab(id).mWebView.webScrollY > 100 } }
        assertEquals("読み込み直していない", 1, fixture.server.requests(page))
    }

    @Test(timeout = 60_000)
    fun pullingDownReloadsTallPage() = withPage("pull_page", TALL_PAGE) { fixture, _, page ->
        drag(700, 1900)
        fixture.await("一番上で下へ引くと、読み込み直す") { fixture.server.requests(page) == 2 }
        Thread.sleep(500)
        assertEquals("読み込み直すのは1回だけ", 2, fixture.server.requests(page))
    }

    @Test(timeout = 90_000)
    fun pullingDownReloadsShortPages() = withPages { fixture, open ->
        val pages = listOf("short_plain" to SHORT_PAGE, "short_inner_top" to SHORT_PAGE + INNER)
        for ((name, script) in pages) {
            val (_, page) = open(name, script)
            drag(700, 1900)
            fixture.await("$name: ゆっくり下へ引くと、読み込み直す") { fixture.server.requests(page) == 2 }
        }
        val (_, page) = open("short_flick", SHORT_PAGE)
        flick(700, 1900)
        fixture.await("すばやく下へ引いても、読み込み直す") { fixture.server.requests(page) == 2 }
        Thread.sleep(500)
        assertEquals("読み込み直すのは1回だけ", 2, fixture.server.requests(page))
    }

    /** ページのスクリプトを使わない設定では、ページの指定を読めない。引けば読み込み直す。 */
    @Test(timeout = 60_000)
    fun pullingDownReloadsShortPageWithoutJavaScript() = withPage("short_no_script", SHORT_PAGE) { fixture, id, page ->
        fun useScript(use: Boolean) = fixture.onActivity { fixture.tab(id).mWebView.webSettings.javaScriptEnabled = use }
        useScript(false)
        drag(700, 1900)
        Thread.sleep(1_000)
        useScript(true)
        assertEquals("下へ引くと、読み込み直して元の中身に戻る", "true", fixture.eval(id, "!document.getElementById('s')"))
        assertEquals("読み込み直したページのスクリプトは動いていない", 1, fixture.server.requests(page))
    }

    @Test(timeout = 150_000)
    fun pullingDownDoesNotReloadPagesThatStopIt() = withPages { fixture, open ->
        val pages = listOf(
            "body_hidden" to SHORT_PAGE + "document.body.style.overflow='hidden';",
            "html_hidden" to SHORT_PAGE + "document.documentElement.style.overflowY='hidden';",
            "html_clip" to SHORT_PAGE + "document.documentElement.style.overflow='clip';",
            "body_contain" to SHORT_PAGE + "document.body.style.overscrollBehaviorY='contain';",
            "html_none" to SHORT_PAGE + "document.documentElement.style.overscrollBehavior='none';",
            "tall_hidden" to TALL_PAGE + ";document.body.style.overflow='hidden';",
            "tall_contain" to TALL_PAGE + ";document.body.style.overscrollBehaviorY='contain';",
            "inner_contain" to SHORT_PAGE + INNER + "document.getElementById('i').style.overscrollBehavior='contain';",
            "inner_short_contain" to SHORT_PAGE + "document.getElementById('s').style.cssText+=';overflow-y:auto;overscroll-behavior:contain';",
            "inner_shadow" to SHORT_PAGE + "document.body.innerHTML='<div id=h style=\"height:100%\"></div>';" +
                "document.getElementById('h').attachShadow({mode:'open'}).innerHTML='<div style=\"height:100%;overflow-y:auto;overscroll-behavior:contain\">" +
                "<div style=\"height:6000px;background:#cfc\">x</div></div>';",
            "inner_middle" to SHORT_PAGE + INNER + "document.getElementById('i').scrollTop=3000;",
            "touch_action" to SHORT_PAGE + "document.getElementById('s').style.touchAction='none';",
            "prevented" to SHORT_PAGE + "document.addEventListener('touchmove',function(v){v.preventDefault()},{passive:false});"
        )
        val reloaded = pages.filter { (name, script) ->
            val (_, page) = open(name, script + "1")
            flick(700, 1900)
            drag(700, 1900)
            fixture.server.requests(page) != 1
        }.map { it.first }
        assertEquals("読み込み直したページ", emptyList<String>(), reloaded)
    }

    /** 指定が何もないページでも、少し下へぶれてから上へはじく操作は、読み込み直しにも取り消しにもしない。 */
    @Test(timeout = 60_000)
    fun swipeUpWithDownwardDriftDoesNotReloadShortPage() = withPage("short_drift", SHORT_PAGE + COUNT_CANCELLED) { fixture, id, page ->
        repeat(3) { flick(1700, 1000, drift = 60) }
        assertEquals("取り消された操作の数", "0", fixture.eval(id, "window.__cancelled"))
        assertEquals("読み込み直していない", 1, fixture.server.requests(page))
    }

    /** 変えたページの中身が、画面に出るまで待つ。その前に触ると、どの要素への操作かが正しく決まらないことがある。 */
    private fun WebViewEngineNavigationFixture.awaitDrawn(id: Long) {
        val drawn = CountDownLatch(1)
        onActivity {
            tab(id).mWebView.webView.postVisualStateCallback(0, object : WebView.VisualStateCallback() {
                override fun onComplete(requestId: Long) = drawn.countDown()
            })
        }
        assertTrue("ページの中身が画面に出る", drawn.await(10, TimeUnit.SECONDS))
        Thread.sleep(400)
    }

    private fun withPage(name: String, script: String, test: (WebViewEngineNavigationFixture, Long, EngineNavigationServer.Page) -> Unit) =
        withPages { fixture, open -> open(name, script).let { (id, page) -> test(fixture, id, page) } }

    /** 1つの画面の中で、ページごとに新しいタブで開いて確かめる。渡す関数は、名前とスクリプトを受け取ってページを作る。 */
    private fun withPages(test: (WebViewEngineNavigationFixture, (String, String) -> Pair<Long, EngineNavigationServer.Page>) -> Unit) =
        withEngineNavigationFixture { fixture ->
            fixture.reapplyPreferences()
            test(fixture) { name, script ->
                val id = fixture.newTab()
                val page = fixture.server.page(name)
                fixture.load(id, page)
                fixture.eval(id, script)
                fixture.awaitDrawn(id)
                id to page
            }
        }

    /** 指ですばやくはじく。[drift] があれば、押した直後にその分だけ下へ動いてから上へ動く。 */
    private fun flick(fromY: Int, toY: Int, drift: Int = 0) {
        val start = fromY + drift
        val head = if (drift == 0) emptyList() else (1..5).map { fromY + drift * it / 5 }
        touch(listOf(fromY) + head + (1..18).map { start + (toY - start) * it / 18 })
    }

    /** 指でゆっくり引く。 */
    private fun drag(fromY: Int, toY: Int) = touch((0..60).map { fromY + (toY - fromY) * it / 60 })

    /** 8 ミリ秒ごとの指の位置を送り、最後の位置で離す。縦の位置は高さ 2400 の画面でのもの。 */
    private fun touch(path: List<Int>) {
        val metrics = instrumentation.targetContext.resources.displayMetrics
        val down = SystemClock.uptimeMillis()
        fun send(index: Int, action: Int, y: Int) {
            val at = down + 8L * index
            Thread.sleep((at - SystemClock.uptimeMillis()).coerceAtLeast(0))
            val event = MotionEvent.obtain(down, at, action, metrics.widthPixels / 2f, y * metrics.heightPixels / 2400f, 0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            check(instrumentation.uiAutomation.injectInputEvent(event, false)) { "指の動きを送れません" }
            event.recycle()
        }
        path.forEachIndexed { index, y -> send(index, if (index == 0) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_MOVE, y) }
        send(path.size, MotionEvent.ACTION_UP, path.last())
        Thread.sleep(500)
    }

    private companion object {
        /** 1画面に収まり、縦にはじいた数をスクリプトで数えるページ。 */
        const val SWIPE_PAGE = "document.head.insertAdjacentHTML('beforeend','<meta name=viewport content=\"width=device-width,initial-scale=1\">');" +
            "document.documentElement.style.cssText='height:100%;margin:0';document.body.style.cssText='height:100%;margin:0;overflow:hidden';" +
            "document.body.innerHTML='<div id=s style=\"height:100%;background:#8cf\">0</div>';" +
            "(function(){var e=document.getElementById('s'),y=0,m=0;window.__count=0;window.__cancelled=0;" +
            "e.addEventListener('touchstart',function(v){y=m=v.touches[0].clientY},{passive:true});" +
            "e.addEventListener('touchmove',function(v){m=v.touches[0].clientY},{passive:true});" +
            "e.addEventListener('touchcancel',function(){window.__cancelled++});" +
            "e.addEventListener('touchend',function(){if(y-m>50)window.__count++;else if(m-y>50)window.__count--;e.textContent=window.__count})})()"

        /** 1画面に収まるページ。スクロールについての指定はない。 */
        const val SHORT_PAGE = "document.head.insertAdjacentHTML('beforeend','<meta name=viewport content=\"width=device-width,initial-scale=1\">');" +
            "document.documentElement.style.cssText='height:100%;margin:0';document.body.style.cssText='height:100%;margin:0';" +
            "document.body.innerHTML='<div id=s style=\"height:90%;background:#8cf\">0</div>';"

        /** [SHORT_PAGE] の中に、見出しと、中だけがスクロールする一覧を置く。 */
        const val INNER = "document.body.innerHTML='<div style=\"height:56px;background:#ccc\">h</div>" +
            "<div id=i style=\"height:calc(100% - 56px);overflow-y:auto\"><div style=\"height:6000px;background:#cfc\">x</div></div>';"

        const val COUNT_CANCELLED = "window.__cancelled=0;document.addEventListener('touchcancel',function(){window.__cancelled++},{passive:true});"

        const val TALL_PAGE = "var d=document.createElement('div');d.style.height='6000px';document.body.appendChild(d);document.body.offsetHeight"
    }
}
