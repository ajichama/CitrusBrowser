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
import android.content.Intent
import android.os.SystemClock
import android.view.KeyEvent
import android.view.ViewConfiguration
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import io.github.ajichama.citrusbrowser.bookmark.item.BookmarkFolder
import io.github.ajichama.citrusbrowser.bookmark.repository.BookmarkManager
import io.github.ajichama.citrusbrowser.bookmark.util.BookmarkIdGenerator
import io.github.ajichama.citrusbrowser.bookmark.view.BookmarkActivity
import io.github.ajichama.citrusbrowser.legacy.action.SingleAction
import io.github.ajichama.citrusbrowser.legacy.action.manager.HardButtonActionManager
import io.github.ajichama.citrusbrowser.legacy.settings.activity.MainSettingsActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 「戻る」のキーを1回押したときに、1つのことだけが起きるのを、表示しているページで確かめる（#175）。
 * OS の版によって、戻る通知（OnBackPressedCallback）だけが届く場合、キーだけが届く場合、両方が届く場合がある。
 */
@RunWith(AndroidJUnit4::class)
class BackKeyTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test(timeout = 60_000)
    fun eachPressGoesBackOnePage() = withThreePages { fixture, id, titles ->
        press(fixture, holdMillis = 50)
        assertEquals("1回目の「戻る」で、1つ前のページになりません", titles[1], settledTitle(fixture, id))
        press(fixture, holdMillis = 50)
        assertEquals("2回目の「戻る」で、最初のページになりません", titles[0], settledTitle(fixture, id))
    }

    /** 長押しに割り当てた操作が動いたときは、キーを離してもページを戻さない。 */
    @Test(timeout = 60_000)
    fun longPressDoesNotAlsoGoBack() = withThreePages { fixture, id, titles ->
        val before = fixture.onActivity { it.isEnableUserScript }
        try {
            // 動いたことが、ページを変えずに分かる操作にする。
            withLongPressAction(fixture, SingleAction.TOGGLE_USERJS) {
                longPress(fixture)
                val title = settledTitle(fixture, id)
                val ran = fixture.onActivity { it.isEnableUserScript } != before
                // 長押しがアプリに届かない OS では、操作の代わりに1つ戻る。どちらか1つだけが起きる。
                assertEquals("長押しの操作の実行=$ran のときのページが違います", if (ran) titles[2] else titles[1], title)
            }
        } finally {
            if (fixture.onActivity { it.isEnableUserScript } != before) {
                fixture.run(id, SingleAction.makeInstance(SingleAction.TOGGLE_USERJS))
            }
        }
    }

    /** 長押しの操作で別の画面が開き、キーを離したことがその画面へ届いても、戻った後の「戻る」がすぐ効く。 */
    @Test(timeout = 60_000)
    fun pressWorksAfterLongPressOpenedAnotherScreen() = withThreePages { fixture, id, titles ->
        withLongPressAction(fixture, SingleAction.SHOW_SETTINGS) {
            longPress(fixture)
            Thread.sleep(1_500)
            val opened = isInFront(MainSettingsActivity::class.java)
            if (opened) fixture.awaitScreenAndReturn(MainSettingsActivity::class.java)
            val shown = if (opened) 2 else titles.indexOf(settledTitle(fixture, id))
            assertEquals("長押しの後のページが違います", titles[shown], settledTitle(fixture, id))
            press(fixture, holdMillis = 50)
            assertEquals("長押しの後の「戻る」で、1つ前のページになりません", titles[shown - 1], settledTitle(fixture, id))
        }
    }

    /** ブックマークの画面では、フォルダの階層を1つずつ戻り、いちばん上で閉じる。 */
    @Test(timeout = 60_000)
    fun eachPressGoesUpOneBookmarkFolder() = withEngineNavigationFixture { fixture ->
        val context = instrumentation.targetContext
        val manager = BookmarkManager.getInstance(context)
        // 保存はせず、プロセスの中の一覧にだけ足して、最後に外す。
        val outer = BookmarkFolder("back-key-outer", manager.root, BookmarkIdGenerator.getNewId())
        val inner = BookmarkFolder("back-key-inner", outer, BookmarkIdGenerator.getNewId())
        try {
            fixture.ui {
                outer.add(inner)
                manager.root.add(outer)
            }
            fixture.onActivity { it.startActivity(Intent(it, BookmarkActivity::class.java).putExtra("id", inner.id)) }
            fixture.await("ブックマークの画面が前面") { isInFront(BookmarkActivity::class.java) }
            repeat(2) {
                fixture.pressBack()
                Thread.sleep(1_500)
                assertTrue("${it + 1}回目の「戻る」で、ブックマークの画面が閉じました", isInFront(BookmarkActivity::class.java))
            }
            fixture.awaitScreenAndReturn(BookmarkActivity::class.java)
        } finally {
            fixture.ui { manager.remove(manager.root, outer) }
        }
    }

    /** OS が取り消した入力（押している間に画面が切り替わったときなど）では戻らない。 */
    @Test(timeout = 60_000)
    fun canceledPressDoesNotGoBack() = withThreePages { fixture, id, titles ->
        press(fixture, holdMillis = 50, canceled = true)
        assertEquals("取り消された「戻る」で、ページが戻りました", titles[2], settledTitle(fixture, id))
        press(fixture, holdMillis = 50)
        assertEquals("取り消しの後の「戻る」で、1つ前のページになりません", titles[1], settledTitle(fixture, id))
    }

    private fun withThreePages(test: (WebViewEngineNavigationFixture, Long, List<String>) -> Unit) = withEngineNavigationFixture { fixture ->
        val id = fixture.newTab()
        val pages = listOf("back_one", "back_two", "back_three").map { fixture.server.page(it) }
        pages.forEach { fixture.load(id, it) }
        test(fixture, id, pages.map { it.title })
    }

    /** 保存はせず、プロセスの中の割り当てだけを変えて、最後に戻す。 */
    private fun withLongPressAction(fixture: WebViewEngineNavigationFixture, id: Int, test: () -> Unit) {
        val action = HardButtonActionManager.getInstance(instrumentation.targetContext.applicationContext).back_lpress.action
        val saved = action.toList()
        try {
            fixture.ui { action.clear(); action.add(SingleAction.makeInstance(id)) }
            test()
        } finally {
            fixture.ui { action.clear(); action.addAll(saved) }
        }
    }

    private fun isInFront(screen: Class<out Activity>): Boolean {
        var found = false
        instrumentation.runOnMainSync {
            found = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).any { screen.isInstance(it) }
        }
        return found
    }

    private fun longPress(fixture: WebViewEngineNavigationFixture) = press(fixture, ViewConfiguration.getLongPressTimeout() + 600L)

    private fun press(fixture: WebViewEngineNavigationFixture, holdMillis: Long, canceled: Boolean = false) {
        fixture.await("窓がフォーカスを得る") { fixture.onActivity { it.hasWindowFocus() } }
        val down = SystemClock.uptimeMillis()
        instrumentation.sendKeySync(KeyEvent(down, down, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK, 0))
        Thread.sleep(holdMillis)
        val up = KeyEvent(down, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK, 0)
        instrumentation.sendKeySync(if (canceled) KeyEvent.changeFlags(up, up.flags or KeyEvent.FLAG_CANCELED) else up)
    }

    /** 余分に戻る動きも済むまで待ってから、表示しているページの題を読む。 */
    private fun settledTitle(fixture: WebViewEngineNavigationFixture, id: Long): String {
        Thread.sleep(1_500)
        fixture.await("ページの読み込みの終わり") { fixture.ui { !fixture.tab(id).isInPageLoad } }
        return fixture.eval(id, "document.title").trim('"')
    }
}
