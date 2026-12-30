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
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 「引っ張って更新」を使う設定で、縦にはじいて次へ進むページの操作が取り消されないことと、
 * 縦に長いページの一番上で下へ引けば読み込み直すことを、実際に画面を触って確かめる（#117）。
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

    private fun withPage(name: String, script: String, test: (WebViewEngineNavigationFixture, Long, EngineNavigationServer.Page) -> Unit) =
        withEngineNavigationFixture { fixture ->
            fixture.reapplyPreferences()
            val id = fixture.newTab()
            val page = fixture.server.page(name)
            fixture.load(id, page)
            fixture.eval(id, script)
            Thread.sleep(400)
            test(fixture, id, page)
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

        const val TALL_PAGE = "var d=document.createElement('div');d.style.height='6000px';document.body.appendChild(d);document.body.offsetHeight"
    }
}
