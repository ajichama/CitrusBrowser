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

import android.view.View
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.ajichama.citrusbrowser.browser.BrowserActivity
import io.github.ajichama.citrusbrowser.legacy.R
import io.github.ajichama.citrusbrowser.ui.theme.ThemeData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * ナビゲートロック・ピン留めしたタブの見出しの文字の色が、ブラウザを起動し直した後も、
 * 選んでいないタブで保たれることを確かめる（#77）。起動し直したときは、選んでいないタブはまだ読み込まず、
 * 保存した一覧から見出しだけを作るので、その見出しの色を見る。
 */
@RunWith(AndroidJUnit4::class)
class TabColorsAfterRestartTest {
    @Test(timeout = 120_000)
    fun lockedAndPinnedColorsSurviveRestart() {
        withEngineNavigationFixture { fixture ->
            val locked = fixture.newTab()
            val pinned = fixture.newTab()
            val plain = fixture.newTab()
            fixture.ui {
                fixture.tab(locked).isNavLock = true
                fixture.tab(pinned).isPinning = true
            }
            fixture.onActivity { it.setCurrentTab(it.indexOf(plain)) }

            fixture.recreate()

            val colors = fixture.onActivity { activity ->
                listOf(locked, pinned, plain).associateWith { id -> titleView(activity, activity.indexOf(id)).currentTextColor }
            }
            val expected = fixture.onActivity { activity ->
                val theme = ThemeData.getInstance()
                fun color(res: Int, themed: Int?) = themed?.takeIf { it != 0 }
                    ?: ResourcesCompat.getColor(activity.resources, res, activity.theme)
                mapOf(
                    "locked" to color(R.color.tab_text_color_locked, theme?.tabTextColorLock),
                    "pinned" to color(R.color.tab_text_color_pinning, theme?.tabTextColorPin),
                    "normal" to color(R.color.tab_text_color_normal, theme?.tabTextColorNormal),
                )
            }
            assertNotEquals("試験の前提: ロックの色と通常の色が違う", expected["normal"], expected["locked"])
            assertEquals("起動し直した後、ナビゲートロックしたタブの見出しがロックの色ではありません", hex(expected.getValue("locked")), hex(colors.getValue(locked)))
            assertEquals("起動し直した後、ピン留めしたタブの見出しがピン留めの色ではありません", hex(expected.getValue("pinned")), hex(colors.getValue(pinned)))

            fixture.ui {
                fixture.tab(locked).isNavLock = false
                fixture.tab(pinned).isPinning = false
            }
        }
    }

    /** タブのバーにある見出しの文字（タブの一覧の index 番目）。 */
    private fun titleView(activity: BrowserActivity, index: Int): TextView {
        // 公開の tabManager は包みなので、中のタブの管理（見出しの一覧を持つ）を取り出す。
        val wrapper = activity.tabManager
        val manager = wrapper.javaClass.getDeclaredField("tabManager").apply { isAccessible = true }.get(wrapper)
        @Suppress("UNCHECKED_CAST")
        val views = manager.javaClass.getDeclaredField("mTabView").apply { isAccessible = true }.get(manager) as List<View>
        return views[index].findViewById(R.id.textView)
    }

    private fun hex(color: Int) = String.format("#%08X", color)
}
