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

import android.app.Activity
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.ajichama.citrusbrowser.bookmark.view.BookmarkActivity
import io.github.ajichama.citrusbrowser.history.presenter.BrowserHistoryActivity
import io.github.ajichama.citrusbrowser.legacy.browser.BrowserManager
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * スピードダイヤルの右下の History・Bookmarks は、画面を開くだけのリンク。
 * 「スピードダイアルのリンクを新しいタブで開く」設定やナビゲートロックでも、その画面が開き、
 * 空のタブが増えないことを、タブの数で確かめる（#76）。
 */
@RunWith(AndroidJUnit4::class)
class SpeedDialScreenLinkTest {
    private class Case(val label: String, val perform: Int, val navLock: Boolean, val link: String, val screen: Class<out Activity>)

    @Test(timeout = 120_000)
    fun screenLinksDoNotLeaveEmptyTabs() {
        // 保存はせず、このプロセスの中の値だけを変える（終わったら戻す）。
        val newTabSpeedDial = AppPrefs.newtab_speeddial.get()
        try {
            withEngineNavigationFixture { fixture ->
                val id = fixture.newTab()
                val cases = listOf(
                    Case("今のタブで開く設定でナビゲートロック", BrowserManager.LOAD_URL_TAB_CURRENT, navLock = true, link = "citrus:bookmarks", screen = BookmarkActivity::class.java),
                    Case("新しいタブで開く設定", BrowserManager.LOAD_URL_TAB_NEW_RIGHT, navLock = false, link = "citrus:history", screen = BrowserHistoryActivity::class.java),
                )
                for (case in cases) {
                    AppPrefs.newtab_speeddial.set(case.perform)
                    fixture.loadInternal(id, "citrus:speeddial")
                    fixture.ui { fixture.tab(id).isNavLock = case.navLock }
                    val before = fixture.ids()
                    // 利用者がリンクを押したときと同じく、ページの中のリンクをたどる。
                    fixture.eval(id, "document.querySelector('footer a[href=\"${case.link}\"]').click();1")
                    fixture.awaitScreenAndReturn(case.screen)
                    Thread.sleep(500)
                    val added = fixture.adoptNewTabs(before)
                    fixture.ui { fixture.tab(id).isNavLock = false }
                    assertEquals("${case.label}: ${case.link} を押した後に、タブが増えています", emptyList<Long>(), added)
                }
            }
        } finally {
            AppPrefs.newtab_speeddial.set(newTabSpeedDial)
        }
    }
}
