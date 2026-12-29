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
import android.os.Build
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
import io.github.ajichama.citrusbrowser.browser.BrowserActivity
import io.github.ajichama.citrusbrowser.legacy.action.SingleAction
import io.github.ajichama.citrusbrowser.legacy.action.manager.HardButtonActionManager
import io.github.ajichama.citrusbrowser.legacy.settings.activity.MainSettingsActivity
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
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
                // Android 13 は押し始めがアプリに届かないので、操作の代わりに1つ戻る。
                assertEquals("長押しに割り当てた操作の実行", Build.VERSION.SDK_INT != Build.VERSION_CODES.TIRAMISU, ran)
                assertEquals("長押しの操作の実行=$ran のときのページが違います", if (ran) titles[2] else titles[1], title)
            }
        } finally {
            if (fixture.onActivity { it.isEnableUserScript } != before) {
                fixture.run(id, SingleAction.makeInstance(SingleAction.TOGGLE_USERJS))
            }
        }
    }

    /** 長押しに何も割り当てていなければ、長く押しても、離したときに1つ戻る（#190）。 */
    @Test(timeout = 60_000)
    fun longPressWithoutActionGoesBackOnePage() = withThreePages { fixture, id, titles ->
        withLongPressAction(fixture, null) {
            longPress(fixture)
            assertEquals("割り当てのない長押しで、1つ前のページになりません", titles[1], settledTitle(fixture, id))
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
        withInnerBookmarkFolder(fixture) {
            repeat(2) {
                fixture.pressBack()
                Thread.sleep(1_500)
                assertTrue("${it + 1}回目の「戻る」で、ブックマークの画面が閉じました", isInFront(BookmarkActivity::class.java))
            }
            fixture.awaitScreenAndReturn(BookmarkActivity::class.java)
        }
    }

    /** ブックマークの画面の長押しは、フォルダの階層によらず画面を閉じる（#190）。離しても、下のブラウザのページは戻らない。 */
    @Test(timeout = 60_000)
    fun longPressClosesOnlyBookmarkScreen() = withThreePages { fixture, id, titles ->
        withInnerBookmarkFolder(fixture) {
            longPress(fixture, BookmarkActivity::class.java)
            Thread.sleep(1_500)
            assertEquals("長押しの後に、ブックマークの画面が前面にあるか",
                Build.VERSION.SDK_INT == Build.VERSION_CODES.TIRAMISU, isInFront(BookmarkActivity::class.java))
            if (isInFront(BookmarkActivity::class.java)) fixture.awaitScreenAndReturn(BookmarkActivity::class.java)
            assertEquals("ブックマークの画面を閉じた長押しで、ページも戻りました", titles[2], settledTitle(fixture, id))
            press(fixture, holdMillis = 50)
            assertEquals("画面を閉じた後の「戻る」で、1つ前のページになりません", titles[1], settledTitle(fixture, id))
        }
    }

    /** 長押しの操作で開いた画面は、キーを離しても閉じない。次の「戻る」では閉じる。 */
    @Test(timeout = 60_000)
    fun screenOpenedByLongPressStaysAfterRelease() = withThreePages { fixture, id, titles ->
        val screens = mapOf(
            SingleAction.SHOW_BOOKMARK to BookmarkActivity::class.java,
            SingleAction.SHOW_SETTINGS to MainSettingsActivity::class.java,
        )
        for ((action, screen) in screens) withLongPressAction(fixture, action) {
            longPress(fixture)
            Thread.sleep(1_500)
            // Android 13 は押し始めがアプリに届かないので、操作の代わりに1つ戻る。
            if (Build.VERSION.SDK_INT == Build.VERSION_CODES.TIRAMISU) return@withLongPressAction
            assertTrue("長押しで開いた ${screen.simpleName} が、離したときに閉じました", isInFront(screen))
            fixture.awaitScreenAndReturn(screen)
            assertEquals("${screen.simpleName} から戻ったときに、ページも戻りました", titles[2], settledTitle(fixture, id))
        }
    }

    /** 2階層のフォルダの中を開いた、ブックマークの画面を前面に出す。 */
    private fun withInnerBookmarkFolder(fixture: WebViewEngineNavigationFixture, test: () -> Unit) {
        val context = instrumentation.targetContext
        val manager = BookmarkManager.getInstance(context)
        // 保存はせず、プロセスの中の一覧にだけ足して、最後に外す。
        val outer = BookmarkFolder("back-key-outer", manager.root, BookmarkIdGenerator.getNewId())
        val inner = BookmarkFolder("back-key-inner", outer, BookmarkIdGenerator.getNewId())
        val saveFolder = AppPrefs.saveBookmarkFolder.get()
        try {
            fixture.ui {
                // 開いていたフォルダを覚える設定が入だと、保存の値が変わる。
                AppPrefs.saveBookmarkFolder.set(false)
                outer.add(inner)
                manager.root.add(outer)
            }
            fixture.onActivity { it.startActivity(Intent(it, BookmarkActivity::class.java).putExtra("id", inner.id)) }
            fixture.await("ブックマークの画面が前面") { isInFront(BookmarkActivity::class.java) }
            test()
        } finally {
            fixture.ui {
                manager.remove(manager.root, outer)
                AppPrefs.saveBookmarkFolder.set(saveFolder)
            }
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
    private fun withLongPressAction(fixture: WebViewEngineNavigationFixture, id: Int?, test: () -> Unit) {
        val action = HardButtonActionManager.getInstance(instrumentation.targetContext.applicationContext).back_lpress.action
        val saved = action.toList()
        try {
            fixture.ui { action.clear(); if (id != null) action.add(SingleAction.makeInstance(id)) }
            test()
        } finally {
            fixture.ui { action.clear(); action.addAll(saved) }
        }
    }

    private fun isInFront(screen: Class<out Activity>, condition: (Activity) -> Boolean = { true }): Boolean {
        var found = false
        instrumentation.runOnMainSync {
            found = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).any { screen.isInstance(it) && condition(it) }
        }
        return found
    }

    private fun longPress(fixture: WebViewEngineNavigationFixture, screen: Class<out Activity> = BrowserActivity::class.java) =
        press(fixture, ViewConfiguration.getLongPressTimeout() + 600L, screen = screen)

    private fun press(fixture: WebViewEngineNavigationFixture, holdMillis: Long, canceled: Boolean = false, screen: Class<out Activity> = BrowserActivity::class.java) {
        fixture.await("${screen.simpleName} の窓がフォーカスを得る") { isInFront(screen) { it.hasWindowFocus() } }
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
