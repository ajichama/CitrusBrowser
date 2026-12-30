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

import android.graphics.Color
import android.os.SystemClock
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.core.utility.utils.PageColorMode
import io.github.ajichama.citrusbrowser.legacy.webkit.TabType
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import io.github.ajichama.citrusbrowser.ui.theme.ThemeData
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

/**
 * 背景の色を指定していないページでも、文字が背景に沈まないことを、画面の色で確かめる（#115）。
 * アプリのテーマ・「ブラウザの背景を白にする」・ページの配色の、すべての組み合わせで見る。
 * 新しいタブで最初に開くページ・次に開くページ・中身を書き込まれるポップアップ・復元したタブを見る。
 */
@RunWith(AndroidJUnit4::class)
class PageBackgroundContrastTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test(timeout = 120_000) fun lightTheme() = check(ThemeData.THEME_LIGHT)
    @Test(timeout = 120_000) fun darkTheme() = check("")

    private fun check(theme: String) {
        val app = instrumentation.targetContext.applicationContext
        val savedTheme = AppPrefs.theme_setting.get()
        val savedWhite = AppPrefs.whiteBackground.get()
        val savedMode = AppPrefs.webTheme.get()
        val wrong = ArrayList<String>()
        fun apply(newTheme: String, white: Boolean, mode: Int) {
            AppPrefs.theme_setting.set(newTheme)
            AppPrefs.whiteBackground.set(white)
            AppPrefs.webTheme.set(mode)
            ThemeData.createInstance(app, newTheme)
        }
        try {
            for (white in listOf(true, false)) withEngineNavigationFixture { fixture ->
                fixture.onActivity { apply(theme, white, PageColorMode.LIGHT) }
                fixture.recreate()
                for (mode in listOf(PageColorMode.LIGHT, PageColorMode.SITE_DARK, PageColorMode.AUTO_DARK)) {
                    AppPrefs.webTheme.set(mode)
                    fixture.reapplyPreferences()
                    for ((name, style) in listOf("指定なし" to "", "暗い配色に対応" to "<style>:root{color-scheme:light dark}</style>")) {
                        val page = "data:text/html,<meta name=viewport content=width=device-width>$style<title>contrast</title><p>text"
                        // タブで最初に開くページは、後から開くページと別に用意した表示の部品を使う。ほかのアプリのリンクもこの形で開く。
                        val id = openPage(fixture, page)
                        val case = "背景を白にする=$white 配色=$mode ページ=$name"
                        contrastError(fixture, id)?.let { wrong += "$case 最初のページ: $it" }
                        fixture.loadInternal(id, page)
                        contrastError(fixture, id)?.let { wrong += "$case 次のページ: $it" }
                    }
                }
                fixture.onActivity { apply(theme, white, PageColorMode.LIGHT) }
                fixture.reapplyPreferences()
                val page = "data:text/html,<meta name=viewport content=width=device-width><title>contrast</title><p>text"
                val parent = openPage(fixture, page)
                fixture.recreate()
                fixture.await("復元したページの表示") { fixture.eval(parent, "document.title+document.readyState") == "\"contrastcomplete\"" }
                contrastError(fixture, parent)?.let { wrong += "背景を白にする=$white 復元したタブ: $it" }
                val before = fixture.onActivity { fixture.ids() }
                fixture.eval(parent, "document.documentElement.style.height='100%';document.documentElement.onclick=function(){window.citrusPopup=window.open('')};1")
                tap(fixture, parent)
                fixture.await("ポップアップのタブ") { fixture.onActivity { fixture.ids().size } > before.size }
                val popup = fixture.adoptNewTabs(before).single()
                fixture.await("ポップアップの中身") {
                    fixture.eval(parent, "citrusPopup.document.body.innerHTML='<p>text';1")
                    fixture.eval(popup, "document.body.innerText").contains("text")
                }
                contrastError(fixture, popup)?.let { wrong += "背景を白にする=$white ポップアップ: $it" }
                fixture.onActivity { apply(savedTheme, savedWhite, savedMode) }
                fixture.recreate()
            }
            assertEquals("文字が背景に沈む組み合わせがあります", emptyList<String>(), wrong)
        } finally {
            apply(savedTheme, savedWhite, savedMode)
        }
    }

    private fun openPage(fixture: WebViewEngineNavigationFixture, page: String): Long {
        val before = fixture.onActivity { fixture.ids() }
        fixture.onActivity { it.openInNewTab(page, TabType.WINDOW) }
        val id = fixture.adoptNewTabs(before).single()
        fixture.await("最初のページの表示") { fixture.eval(id, "document.title+document.readyState") == "\"contrastcomplete\"" }
        return id
    }

    /** 文字と背景の明るさの差が小さいままなら、その値を返す。画面に出るまでは待つ。 */
    private fun contrastError(fixture: WebViewEngineNavigationFixture, id: Long): String? {
        val text = luminance(fixture.eval(id, "getComputedStyle(document.body).color"))
        var background = 0
        val visible = runCatching {
            fixture.await("文字と背景の差", timeout = 3_000) { background = pageLuminance(fixture, id); abs(background - text) >= 120 }
        }.isSuccess
        // 途中の一瞬の色を拾わないように、少し置いて測り直す。
        Thread.sleep(300)
        background = pageLuminance(fixture, id)
        return if (visible && abs(background - text) >= 120) null else "文字 $text 背景 $background"
    }

    private fun center(fixture: WebViewEngineNavigationFixture, id: Long): Pair<Int, Int> = fixture.ui {
        val view = fixture.tab(id).mWebView.webView
        val location = IntArray(2).also { view.getLocationOnScreen(it) }
        location[0] + view.width / 2 to location[1] + view.height / 2
    }

    private fun tap(fixture: WebViewEngineNavigationFixture, id: Long) {
        fixture.await("画面が操作を受け取れる") { fixture.onActivity { it.hasWindowFocus() } }
        val (x, y) = center(fixture, id)
        val down = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x.toFloat(), y.toFloat(), 0)
            instrumentation.sendPointerSync(event)
            event.recycle()
            if (action == MotionEvent.ACTION_DOWN) Thread.sleep(60)
        }
    }

    /** 文字の無い、ページの下のほうの色の明るさ（0〜255）。 */
    private fun pageLuminance(fixture: WebViewEngineNavigationFixture, id: Long): Int {
        val (x, y) = center(fixture, id)
        val image = instrumentation.uiAutomation.takeScreenshot()
        val color = image.getPixel(x, y)
        image.recycle()
        return (Color.red(color) + Color.green(color) + Color.blue(color)) / 3
    }

    /** `rgb(0, 0, 0)` の形の色の明るさ（0〜255）。 */
    private fun luminance(css: String): Int = Regex("\\d+").findAll(css).take(3).map { it.value.toInt() }.average().toInt()
}
