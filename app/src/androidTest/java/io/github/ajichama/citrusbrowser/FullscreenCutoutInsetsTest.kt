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
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.browser.BrowserActivity
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

/**
 * 全画面でステータスバーを隠したときは、画面の切り欠き（カメラの穴など）があってもページが画面の上端から表示され、
 * ステータスバーを表示しているときはページがその下に潜らないことを、画面の色と WebView の位置で確かめる（#75）。
 * 全画面の設定と種類の組み合わせに関係なく成り立つべき条件として書く。
 *
 * エミュレーターでは、切り欠きを模擬する表示の設定（overlay）があれば一時的に有効にし、終わったら戻す。
 * 上に切り欠きの無い端末では、確かめる意味がないので飛ばす。
 */
@RunWith(AndroidJUnit4::class)
class FullscreenCutoutInsetsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test(timeout = 180_000)
    fun pageTopFollowsStatusBarVisibility() {
        assumeTrue("画面の切り欠きは Android 9 以降", Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
        val enabledOverlay = enableCutoutOverlayIfAvailable()
        val saved = Saved()
        try {
            withEngineNavigationFixture { fixture ->
                val cutoutTop = fixture.onActivity { activity ->
                    activity.window.decorView.rootWindowInsets?.displayCutout?.safeInsetTop ?: 0
                }
                assumeTrue("上に切り欠きのある画面で確かめる", cutoutTop > 0)
                val id = fixture.newTab()

                // 保存はせず、このプロセスの中の値だけを変える（終わったら戻す）。
                // ツールバーは「全画面で隠す」にして、全画面のときはページだけが見えるようにする。
                saved.toolbars.forEach { (container, _) -> container.visibility.set(0x01 or 0x02) }
                // 全画面の設定と種類（0: ステータスバーを隠す、1: ナビゲーションを隠す、2: 両方を隠す）。
                // 報告ではページを移動した後に帯が出たので、各場合で新しいページを開いてから確かめる。
                val cases = listOf(false to 0, true to 2, false to 0, true to 0, true to 1, true to 2)
                cases.forEachIndexed { index, (fullscreen, hideMode) ->
                    val name = "case_" + "abcdef"[index]
                    val label = if (fullscreen) "全画面（種類 $hideMode）" else "全画面でない"
                    AppPrefs.fullscreen.set(fullscreen)
                    AppPrefs.fullscreen_hide_mode.set(hideMode)
                    fixture.reapplyPreferences()
                    // 設定の画面から戻ったときと同じく、画面の前面に戻るときの全画面の当て直しを行う。
                    fixture.onActivity { activity ->
                        BrowserActivity::class.java.getDeclaredMethod("setFullscreenIfEnable").apply { isAccessible = true }.invoke(activity)
                    }
                    fixture.load(id, fixture.server.page(name))
                    // ページの上端にだけ、背景と違う色の帯を置く。アプリがページの色に合わせて塗る部分（ステータスバーの裏など）と見分けるため。
                    fixture.eval(id, "document.body.style.background='#00ff00';var d=document.createElement('div');" +
                        "d.style.cssText='position:fixed;left:0;top:0;width:100%;height:400px;background:#ff00ff;z-index:9999';" +
                        "document.body.appendChild(d);1")
                    val statusHidden = fullscreen && hideMode != 1
                    fixture.await("$label: ステータスバーの表示が設定どおり") {
                        fixture.onActivity { activity ->
                            ViewCompat.getRootWindowInsets(activity.window.decorView)
                                ?.isVisible(WindowInsetsCompat.Type.statusBars()) == !statusHidden
                        }
                    }
                    Thread.sleep(1_000)

                    // WebView の画面の上での上端と、そのときの余白（失敗したときの手がかり）。
                    val webTop = fixture.ui { IntArray(2).also { fixture.tab(id).mWebView.view.getLocationOnScreen(it) }[1] }
                    val state = fixture.onActivity { activity ->
                        val root = activity.findViewById<android.view.View>(androidx.appcompat.R.id.action_bar_root)
                        val insets = ViewCompat.getRootWindowInsets(activity.window.decorView)
                        "ページの上端=$webTop, 余白の上=${root?.paddingTop}, ステータスバー=${insets?.getInsets(WindowInsetsCompat.Type.statusBars())}, 切り欠き=$cutoutTop"
                    }
                    // 描画の遅い環境では、帯を描き終わる前に撮ることがあるので、隠す場合は帯が見えるまで撮り直す（最大10秒）。
                    val deadline = android.os.SystemClock.uptimeMillis() + 10_000
                    var shot = requireNotNull(instrumentation.uiAutomation.takeScreenshot()) { "画面を撮れません" }
                    while (statusHidden && android.os.SystemClock.uptimeMillis() < deadline &&
                        !(isMarker(shot.getPixel(shot.width / 8, cutoutTop + 20)) && isMarker(shot.getPixel(shot.width / 8, cutoutTop / 2)))
                    ) {
                        shot.recycle()
                        Thread.sleep(500)
                        shot = requireNotNull(instrumentation.uiAutomation.takeScreenshot()) { "画面を撮れません" }
                    }
                    try {
                        // 切り欠きの横（穴の無い位置）で、切り欠きの高さの中ほどを見る。
                        val inBand = shot.getPixel(shot.width / 8, cutoutTop / 2)
                        if (statusHidden) {
                            val below = shot.getPixel(shot.width / 8, cutoutTop + 20)
                            if (!isMarker(below)) saveDiagnostics(index, shot)
                            assertTrue("$label: 切り欠きの下にページが見えていません（${hex(below)}、$state）", isMarker(below))
                            assertTrue("$label: ステータスバーを隠したのに、画面の上に切り欠きの高さの帯が出ています（${hex(inBand)}、$state）",
                                isMarker(inBand) && webTop == 0)
                        } else {
                            // ステータスバーの裏は、アプリがページの色で塗ることがあるので、色ではなく位置で確かめる。
                            assertTrue("$label: ページがステータスバー・切り欠きの下に潜っています（$state）", webTop >= cutoutTop)
                        }
                    } finally {
                        shot.recycle()
                    }
                }
                saved.restore()
                fixture.reapplyPreferences()
            }
        } finally {
            saved.restore()
            if (enabledOverlay) shell("cmd overlay disable $CUTOUT_OVERLAY")
        }
    }

    /** 変えた設定の元の値（保存はしていないので、プロセスの中の値を戻すだけ）。 */
    private class Saved {
        val fullscreen = AppPrefs.fullscreen.get()
        val hideMode = AppPrefs.fullscreen_hide_mode.get()
        val toolbars = listOf(AppPrefs.toolbar_tab, AppPrefs.toolbar_url, AppPrefs.toolbar_progress, AppPrefs.toolbar_custom1)
            .map { it to it.visibility.get() }

        fun restore() {
            AppPrefs.fullscreen.set(fullscreen)
            AppPrefs.fullscreen_hide_mode.set(hideMode)
            toolbars.forEach { (container, value) -> container.visibility.set(value) }
        }
    }

    /** ページの上端に置いた帯の色（マゼンタ）か。 */
    private fun isMarker(color: Int) =
        Color.red(color) > 215 && Color.green(color) < 40 && Color.blue(color) > 215

    private fun hex(color: Int) = String.format("#%06X", color and 0xFFFFFF)

    /** エミュレーターの切り欠きの模擬が無効なら有効にし、有効にしたかを返す。 */
    private fun enableCutoutOverlayIfAvailable(): Boolean {
        val line = shell("cmd overlay list android").lineSequence().firstOrNull { it.contains(CUTOUT_OVERLAY) } ?: return false
        if (line.contains("[x]")) return false
        shell("cmd overlay enable $CUTOUT_OVERLAY")
        Thread.sleep(3_000)
        return true
    }

    /** 調べ物用（一時）: テストで撮った画面と、端末の標準の撮影の画面を保存する。CI の成果物として取り出す。 */
    private fun saveDiagnostics(index: Int, shot: android.graphics.Bitmap) {
        val dir = java.io.File(instrumentation.targetContext.filesDir, "diagnostics").apply { mkdirs() }
        java.io.File(dir, "cutout-$index-uiautomation.png").outputStream().use { shot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        shell("screencap -p /data/local/tmp/cutout-$index-screencap.png")
        shell("uiautomator dump /data/local/tmp/cutout-$index-ui.xml")
        shell("dumpsys SurfaceFlinger --list")
            .let { java.io.File(dir, "cutout-$index-layers.txt").writeText(it) }
    }

    private fun shell(command: String): String {
        val pfd = instrumentation.uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes().toString(Charsets.UTF_8) }
    }

    private companion object {
        const val CUTOUT_OVERLAY = "com.android.internal.emulation.pixel_7"
    }
}
