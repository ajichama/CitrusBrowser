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

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.ajichama.citrusbrowser.legacy.utils.view.swipebutton.SwipeTextButton
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs
import io.github.ajichama.citrusbrowser.legacy.R as LegacyR

/**
 * プライベートタブの印が、URL 欄とタブで、文字と同じ色で描かれることを、描いた画像の画素で確かめる（#68）。
 * 印が決まった色のままだと、暗いテーマか明るいテーマのどちらかで背景に沈む。
 *
 * 設定は保存せずにこのプロセスの中の値だけを変え、最後に戻す。
 */
@RunWith(AndroidJUnit4::class)
class PrivateTabMarkTest {
    @Test(timeout = 60_000)
    fun markIsDrawnInTextColorInUrlBarAndTab() {
        val alwaysUrl = AppPrefs.toolbar_always_show_url.get()
        val tabBar = AppPrefs.toolbar_tab
        val savedTabBar = listOf(tabBar.location.get(), tabBar.location_landscape.get(), tabBar.visibility.get())
        fun restore() {
            AppPrefs.toolbar_always_show_url.set(alwaysUrl)
            tabBar.location.set(savedTabBar[0])
            tabBar.location_landscape.set(savedTabBar[1])
            tabBar.visibility.set(savedTabBar[2])
        }
        try {
            withEngineNavigationFixture { fixture ->
                // タブの見出しを、画面の上にいつも出す。
                tabBar.location.set(0)
                tabBar.location_landscape.set(-1)
                tabBar.visibility.set(0x01)
                fixture.recreate()
                fixture.reapplyPreferences()
                val before = fixture.onActivity { fixture.ids() }
                fixture.onActivity { it.openInNewPrivateTab("about:blank") }
                val id = fixture.adoptNewTabs(before).single()
                assertTrue("プライベートタブとして開いていません", fixture.ui { fixture.tab(id).mWebView.isPrivate })

                // 題を表示するときと、URL を表示するとき（長い URL は途中で切られる）の両方を見る。
                for (showUrl in listOf(false, true)) {
                    AppPrefs.toolbar_always_show_url.set(showUrl)
                    // 長い URL のページ。中身の無い data: の文書なので、通信はしない。
                    fixture.loadInternal(id, "data:text/html,<title>private-mark</title>" + "x".repeat(300))
                    fixture.onActivity { it.toolbarManager.notifyChangeWebState(fixture.tab(id)) }
                    fixture.await("URL 欄に印が付く") { fixture.onActivity { urlText(it.toolbarManager.urlBar).showsMark() } }
                    fixture.onActivity { assertFollowsTextColor("URL 欄（URL を表示: $showUrl）", urlText(it.toolbarManager.urlBar)) }
                }
                fixture.await("タブに印が付く") { fixture.onActivity { titles(it.toolbarManager.tabBar).any { title -> title.showsMark() } } }
                fixture.onActivity { assertFollowsTextColor("タブ", titles(it.toolbarManager.tabBar).single { title -> title.showsMark() }) }
                restore()
                fixture.recreate()
                fixture.reapplyPreferences()
            }
        } finally {
            restore()
        }
    }

    private fun assertFollowsTextColor(label: String, view: TextView) {
        val colors = view.textColors
        try {
            for (color in listOf(Color.WHITE, Color.BLACK)) {
                view.setTextColor(color)
                val share = shareOfColorInMark(view, color)
                assertTrue("$label の印が、文字の色（${if (color == Color.WHITE) "白" else "黒"}）で描かれていません（$share%）", share >= 10)
            }
        } finally {
            view.setTextColor(colors)
        }
    }

    /** 灰色の上に文字だけを描き、印の部分で、文字の色に近い画素の割合（%）を数える。 */
    private fun shareOfColorInMark(view: TextView, color: Int): Int {
        val layout = view.layout
        val left = layout.getPrimaryHorizontal(0).toInt()
        val right = layout.getPrimaryHorizontal(MARK.length).toInt()
        val top = layout.getLineTop(0)
        val bottom = layout.getLineBottom(0)
        assertTrue("印の幅がありません", right > left)
        val image = Bitmap.createBitmap(right, bottom, Bitmap.Config.ARGB_8888)
        image.eraseColor(Color.GRAY)
        layout.paint.color = color
        layout.draw(Canvas(image))
        var near = 0
        for (x in left until right) for (y in top until bottom) {
            val pixel = image.getPixel(x, y)
            if (abs(Color.red(pixel) - Color.red(color)) < 40 && abs(Color.green(pixel) - Color.green(color)) < 40 &&
                abs(Color.blue(pixel) - Color.blue(color)) < 40) near++
        }
        image.recycle()
        return near * 100 / ((right - left) * (bottom - top))
    }

    /** 印の付いた文字が、画面に置かれているか（文字を替えた直後は、まだ置かれていない）。 */
    private fun TextView.showsMark(): Boolean = layout?.text?.startsWith(MARK) == true

    private fun urlText(bar: View): SwipeTextButton = bar.findViewById(LegacyR.id.centerUrlButton)

    private fun titles(view: View): List<TextView> = when {
        view.id == LegacyR.id.textView && view is TextView -> listOf(view)
        view is ViewGroup -> (0 until view.childCount).flatMap { titles(view.getChildAt(it)) }
        else -> emptyList()
    }

    private companion object {
        const val MARK = "🕶"
    }
}
