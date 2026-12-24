package io.github.ajichama.citrusbrowser

import android.graphics.Color
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.browser.BrowserActivity
import io.github.ajichama.citrusbrowser.legacy.action.SingleAction
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 操作で切り替えた全画面とツールバーの表示が、利用者の設定どおりに続くこと（#145・#107）と、ページの動画などの
 * 全画面の間はシステムのバーが出ないこと（#146）を、画面に出ている部品とシステムのバーの表示で確かめる。
 */
@RunWith(AndroidJUnit4::class)
class FullscreenBarsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val toggles = listOf(
        "タブバー" to SingleAction.TOGGLE_VISIBLE_TAB,
        "URL バー" to SingleAction.TOGGLE_VISIBLE_URL,
        "プログレスバー" to SingleAction.TOGGLE_VISIBLE_PROGRESS,
        "カスタムバー" to SingleAction.TOGGLE_VISIBLE_CUSTOM,
    )

    /** 「フルスクリーン時に隠す」にしたバーを、操作で消して出し直しても、全画面では隠れる（#145）。 */
    @Test(timeout = 90_000)
    fun toolbarsToggledByActionsStillHideInFullscreen() = withSettings { fixture ->
        hideToolbarsInFullscreen(fixture)
        val id = fixture.newTab()
        fixture.load(id, fixture.server.page("toggle"))
        for ((name, action) in toggles) {
            fixture.run(id, SingleAction.makeInstance(action))
            fixture.await("$name を消す") { !shown(fixture, name) }
            fixture.run(id, SingleAction.makeInstance(action))
            fixture.await("$name を出し直す") { shown(fixture, name) }
        }
        toggleFullscreen(fixture, id, hidden = true)
        Thread.sleep(500)
        assertEquals("全画面で隠れないバーがあります", emptyList<String>(), toggles.map { it.first }.filter { shown(fixture, it) })
        toggleFullscreen(fixture, id, hidden = false)
        fixture.await("全画面をやめたときに、バーが戻る") { toggles.all { shown(fixture, it.first) } }
    }

    /** 全画面で隠れているバーを操作で出したときは、ページを移っても出したままにし、次の全画面ではまた隠す。 */
    @Test(timeout = 90_000)
    fun toolbarShownByTheActionInFullscreenStaysUntilFullscreenEnds() = withSettings { fixture ->
        hideToolbarsInFullscreen(fixture)
        val id = fixture.newTab()
        fixture.load(id, fixture.server.page("shown"))
        toggleFullscreen(fixture, id, hidden = true)
        fixture.await("全画面で URL バーが隠れる") { !shown(fixture, "URL バー") }
        fixture.run(id, SingleAction.makeInstance(SingleAction.TOGGLE_VISIBLE_URL))
        fixture.await("操作で URL バーを出す") { shown(fixture, "URL バー") }
        fixture.load(id, fixture.server.page("next"))
        Thread.sleep(500)
        assertTrue("ページを移ると、操作で出した URL バーが消えています", shown(fixture, "URL バー"))
        toggleFullscreen(fixture, id, hidden = false)
        toggleFullscreen(fixture, id, hidden = true)
        Thread.sleep(500)
        assertTrue("次の全画面で、URL バーが隠れていません", !shown(fixture, "URL バー"))
    }

    /** 操作で全画面にした後に設定の画面を開いて戻っても、全画面が続く（#107）。 */
    @Test(timeout = 90_000)
    fun fullscreenByTheActionContinuesAfterSettings() = withSettings { fixture ->
        // 設定の画面から戻ると保存した値を読み直すので、保存した値が切の環境で確かめる。
        assumeTrue("「フルスクリーン」の設定が切の環境で確かめる", !AppPrefs.fullscreen.get() && AppPrefs.fullscreen_hide_mode.get() != 1)
        val id = fixture.newTab()
        fixture.load(id, fixture.server.page("settings"))
        toggleFullscreen(fixture, id, hidden = true)
        fixture.openSettingsAndReturn()
        Thread.sleep(1_500)
        assertTrue("設定の画面から戻ると、全画面が解除されています", !visible(fixture, WindowInsetsCompat.Type.statusBars()))
        toggleFullscreen(fixture, id, hidden = false)
    }

    /**
     * ページの全画面（動画など）の間は、通知領域を開いて閉じた後も、上下のバーを隠したままにする（#146）。
     * ブラウザの全画面の設定と種類の組み合わせに関係なく成り立ち、閉じた後は元の表示へ戻る。
     */
    @Test(timeout = 240_000)
    fun systemBarsStayHiddenDuringPageFullscreen() = withSettings { fixture ->
        val id = fixture.newTab()
        val problems = mutableListOf<String>()
        listOf(false to 2, true to 0, true to 1, true to 2).forEachIndexed { index, (fullscreen, hideMode) ->
            val label = if (fullscreen) "全画面（種類 $hideMode）" else "全画面でない"
            AppPrefs.fullscreen.set(fullscreen)
            AppPrefs.fullscreen_hide_mode.set(hideMode)
            fixture.reapplyPreferences()
            fixture.onActivity { activity ->
                BrowserActivity::class.java.getDeclaredMethod("setFullscreenIfEnable").apply { isAccessible = true }.invoke(activity)
            }
            fixture.load(id, fixture.server.page("video_" + "abcd"[index]))
            fixture.eval(id, "document.body.innerHTML='<div id=v style=\"position:fixed;inset:0;background:#ff00ff\"></div>';" +
                "document.getElementById('v').onclick=function(){this.requestFullscreen()};1")
            Thread.sleep(500)
            tapCenter(fixture, id)
            fixture.await("$label: ページの全画面") { pageFullscreen(fixture) != null }
            Thread.sleep(2_500)
            problems += check(fixture, "$label: 入った直後")

            shell("cmd statusbar expand-notifications")
            fixture.await("通知領域を開く") { !fixture.onActivity { it.hasWindowFocus() } }
            Thread.sleep(500)
            shell("cmd statusbar collapse")
            fixture.await("通知領域を閉じる") { fixture.onActivity { it.hasWindowFocus() } }
            Thread.sleep(2_000)
            problems += check(fixture, "$label: 通知領域を閉じた後")

            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            fixture.await("$label: ページの全画面を閉じる") { pageFullscreen(fixture) == null }
            Thread.sleep(2_000)
            val status = !fullscreen || hideMode == 1
            val navigation = !fullscreen || hideMode == 0
            val actual = visible(fixture, WindowInsetsCompat.Type.statusBars()) to visible(fixture, WindowInsetsCompat.Type.navigationBars())
            if (actual != status to navigation) problems += "$label: 閉じた後のバー（上・下）が $actual、期待は ${status to navigation}"
        }
        assertEquals("ページの全画面でのバーの表示", emptyList<String>(), problems)
    }

    /** 全画面の部分が窓いっぱいに広がり、バーが出ておらず、画面の下の端までページの色かを見る。 */
    private fun check(fixture: WebViewEngineNavigationFixture, label: String): List<String> {
        val problems = mutableListOf<String>()
        if (visible(fixture, WindowInsetsCompat.Type.statusBars())) problems += "$label: ステータスバーが出ている"
        if (visible(fixture, WindowInsetsCompat.Type.navigationBars())) problems += "$label: ナビゲーションバーが出ている"
        val window = fixture.onActivity { it.window.decorView.height }
        val area = pageFullscreen(fixture)
        if (area != 0 to window) problems += "$label: 全画面の部分の上下が $area、窓の高さは $window"
        val shot = requireNotNull(instrumentation.uiAutomation.takeScreenshot()) { "画面を撮れません" }
        try {
            for ((place, y) in listOf("上" to 3, "下" to shot.height - 4)) {
                val color = shot.getPixel(shot.width / 2, y)
                val page = Color.red(color) > 215 && Color.green(color) < 40 && Color.blue(color) > 215
                if (!page) problems += "$label: 画面の${place}の端が、ページの色ではない（${String.format("#%06X", color and 0xFFFFFF)}）"
            }
        } finally {
            shot.recycle()
        }
        return problems
    }

    /** ページの全画面の部分の、画面での上端と下端。全画面でなければ null。 */
    private fun pageFullscreen(fixture: WebViewEngineNavigationFixture): Pair<Int, Int>? = fixture.onActivity { activity ->
        val id = activity.resources.getIdentifier("fullscreenLayout", "id", activity.packageName)
        val layout = activity.findViewById<View>(id)
        if (!layout.isShown) null else {
            val location = IntArray(2).also { layout.getLocationOnScreen(it) }
            location[1] to location[1] + layout.height
        }
    }

    private fun hideToolbarsInFullscreen(fixture: WebViewEngineNavigationFixture) {
        AppPrefs.fullscreen.set(false)
        AppPrefs.fullscreen_hide_mode.set(0)
        toolbars.forEach { it.visibility.set(0x01 or 0x02) }
        fixture.reapplyPreferences()
    }

    private fun toggleFullscreen(fixture: WebViewEngineNavigationFixture, id: Long, hidden: Boolean) {
        fixture.run(id, SingleAction.makeInstance(SingleAction.TOGGLE_FULL_SCREEN))
        fixture.await(if (hidden) "全画面でステータスバーが隠れる" else "全画面をやめる") {
            visible(fixture, WindowInsetsCompat.Type.statusBars()) != hidden
        }
    }

    private fun shown(fixture: WebViewEngineNavigationFixture, name: String): Boolean = fixture.onActivity { activity ->
        activity.toolbarManager.run {
            when (name) {
                "タブバー" -> tabBar
                "URL バー" -> urlBar
                "プログレスバー" -> progressBar
                else -> customBar
            }.isShown
        }
    }

    private fun visible(fixture: WebViewEngineNavigationFixture, type: Int): Boolean = fixture.onActivity { activity ->
        ViewCompat.getRootWindowInsets(activity.window.decorView)?.isVisible(type) == true
    }

    /** ページの全画面は、利用者の操作でだけ始められるので、画面を実際に押す。 */
    private fun tapCenter(fixture: WebViewEngineNavigationFixture, id: Long) {
        val (x, y) = fixture.ui {
            val view = fixture.tab(id).mWebView.webView
            val location = IntArray(2).also { view.getLocationOnScreen(it) }
            location[0] + view.width / 2f to location[1] + view.height / 2f
        }
        val down = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0)
            instrumentation.sendPointerSync(event)
            event.recycle()
            if (action == MotionEvent.ACTION_DOWN) Thread.sleep(60)
        }
    }

    private val toolbars get() = listOf(AppPrefs.toolbar_tab, AppPrefs.toolbar_url, AppPrefs.toolbar_progress, AppPrefs.toolbar_custom1)

    /** 設定は保存せず、このプロセスの中の値だけを変えて、最後に戻す。 */
    private fun withSettings(test: (WebViewEngineNavigationFixture) -> Unit) {
        val fullscreen = AppPrefs.fullscreen.get()
        val hideMode = AppPrefs.fullscreen_hide_mode.get()
        val visibilities = toolbars.map { it to it.visibility.get() }
        fun restore() {
            AppPrefs.fullscreen.set(fullscreen)
            AppPrefs.fullscreen_hide_mode.set(hideMode)
            visibilities.forEach { (toolbar, value) -> toolbar.visibility.set(value) }
        }
        try {
            withEngineNavigationFixture { fixture ->
                try {
                    test(fixture)
                } finally {
                    restore()
                    fixture.reapplyPreferences()
                }
            }
        } finally {
            restore()
        }
    }

    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes() }
    }
}
