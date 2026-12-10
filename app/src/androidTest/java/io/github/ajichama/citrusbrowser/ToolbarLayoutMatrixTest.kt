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

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.browser.BrowserActivity
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import io.github.ajichama.citrusbrowser.ui.settings.container.ToolbarContainer
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

/**
 * ツールバーの位置・表示の条件、全画面の種類、画面の切り欠き、ナビゲーションの種類、画面の向きを組み合わせても、
 * 次の性質が成り立つことを確かめる（設定の組み合わせの試験）。
 *
 * 1. 表示するはずのツールバー（URL バー・タブのバー・カスタムバー）は画面の中にあり、ステータスバー・ナビゲーションバー・
 *    切り欠きの穴と重ならず、ページに覆われずに描かれている。
 * 2. 隠すはずのツールバーは見えない。
 * 3. ページの先頭が、ツールバーやシステムのバーに隠れずに見えている。
 *
 * 置き場所を変えたときは画面を作り直した直後（起動し直したときと同じく、前のタブが戻った状態）に 1・2 を確かめ、
 * どの組み合わせでも、新しいページを開いた後に 1〜3 を確かめる。位置は、設定の画面で選べる値だけを試す。組み合わせは全部ではなく、
 * どの2つの設定の値の組も少なくとも1回は現れるように選ぶ（ペアワイズ）。期待する表示は、アプリの判定を使わずにここで計算する。
 * 失敗しても残りの組み合わせを続け、最後にすべての失敗をまとめて報告する。登録済みの不具合（KNOWN_ISSUES）に当たる失敗は、
 * 落とさずにログへ残す。失敗した組み合わせの画面は、アプリの外部の保存先に残す（saveScreenshot）。
 *
 * 設定は保存せずにこのプロセスの中の値だけを変え、端末の状態（切り欠きの模擬・ナビゲーション・向き）とあわせて最後に戻す。
 */
@RunWith(AndroidJUnit4::class)
class ToolbarLayoutMatrixTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    /** 組み合わせる設定と、その値の名前。 */
    private enum class Dimension { URL_LOCATION, URL_VISIBILITY, FULLSCREEN, TAB_LOCATION, CUSTOM_LOCATION, ORIENTATION, CUTOUT, NAVIGATION }

    private class Row(val values: Map<Dimension, Int>) {
        operator fun get(dimension: Dimension) = values.getValue(dimension)
        val urlLocation get() = URL_LOCATIONS[this[Dimension.URL_LOCATION]]
        val fullscreenMode get() = FULLSCREEN_MODES[this[Dimension.FULLSCREEN]]
        /** 置き場所（変わったら画面を作り直す）。 */
        val placement get() = listOf(urlLocation, TAB_LOCATIONS[this[Dimension.TAB_LOCATION]], CUSTOM_LOCATIONS[this[Dimension.CUSTOM_LOCATION]])
    }

    /** 登録済みの不具合。その組み合わせで出る失敗は、新しい崩れと分けて扱う（直したら、ここから外す）。 */
    private class KnownIssue(val number: Int, val matches: (Row, String) -> Boolean)

    @Test(timeout = 1_500_000)
    fun toolbarsStayUsableInEveryCombination() {
        val cutoutAvailable = overlayLine(CUTOUT_OVERLAY) != null
        val initialNavigation = NAVIGATION_OVERLAYS.firstOrNull { overlayLine(it)?.contains("[x]") == true }
        val navigationAvailable = initialNavigation != null && NAVIGATION_OVERLAYS.all { overlayLine(it) != null }
        val initialCutout = overlayLine(CUTOUT_OVERLAY)?.contains("[x]") == true
        val initialRotation = shell("wm user-rotation").trim()

        val sizes = linkedMapOf(
            Dimension.URL_LOCATION to URL_LOCATIONS.size,
            Dimension.FULLSCREEN to FULLSCREEN_NAMES.size,
            Dimension.URL_VISIBILITY to VISIBILITY_NAMES.size,
            Dimension.TAB_LOCATION to TAB_LOCATIONS.size,
            Dimension.CUSTOM_LOCATION to CUSTOM_LOCATIONS.size,
            Dimension.ORIENTATION to 2,
            Dimension.CUTOUT to if (cutoutAvailable) 2 else 1,
            Dimension.NAVIGATION to if (navigationAvailable) 2 else 1,
        )
        val rows = pairwise(sizes)
        // 引数 matrixPart（(切り欠き×2＋ナビ)×2＋向き。0〜7）を渡すと、その端末の状態と向きの組み合わせだけを動かす。
        // 画面を何度も作り直すのでメモリを使う。CI では別々のプロセスで動かす（引数が無ければ全部）。
        val part = InstrumentationRegistry.getArguments().getString("matrixPart")?.toInt()
        val failures = mutableListOf<String>()
        val known = mutableListOf<String>()
        var checked = 0
        val saved = Saved()
        // 画面を作るたびに広告ブロックのフィルタの読み込みと更新が始まり、入れた直後の端末では、作り直しを重ねると
        // メモリが積み上がって落ちる（CI で確認。アプリ側の問題として別に調べる）。この試験はツールバーの配置を見るので、
        // 試験の間だけ広告ブロックを止める（保存はしない）。
        AppPrefs.ad_block.set(false)
        try {
            // 端末の状態（切り欠き・ナビゲーション）を変えると画面が作り直されることがあるので、その組ごとにブラウザを開き直す。
            rows.groupBy { it[Dimension.CUTOUT] to it[Dimension.NAVIGATION] }
                .filterKeys { part == null || it.first * 2 + it.second == part / 2 }
                .forEach { (device, group) ->
                    setCutout(device.first == 1)
                    if (navigationAvailable) setNavigation(NAVIGATION_OVERLAYS[device.second])
                    withEngineNavigationFixture { fixture ->
                        val id = fixture.newTab()
                        var placed: List<Int>? = null
                        group.filter { part == null || it[Dimension.ORIENTATION] == part % 2 }
                            .sortedWith(compareBy({ it[Dimension.ORIENTATION] }, { it.placement.joinToString() }))
                            .forEach { row ->
                                checked++
                                checkRow(fixture, id, row, rows.indexOf(row), placed).forEach { message ->
                                    val issue = KNOWN_ISSUES.firstOrNull { it.matches(row, message) }
                                    if (issue == null) failures += message else known += "（#${issue.number}）$message"
                                }
                                placed = row.placement
                            }
                        // 位置を元に戻して作り直し、後のテストに今の配置を残さない。
                        saved.restore()
                        setRotation(portrait = true)
                        fixture.recreate()
                        fixture.reapplyPreferences()
                    }
                }
        } finally {
            saved.restore()
            restoreRotation(initialRotation)
            setCutout(initialCutout)
            initialNavigation?.takeIf { navigationAvailable }?.let { setNavigation(it) }
        }
        // 登録済みの不具合は、落とさずにログへ残す（直ったかどうかの手がかり）。
        known.forEach { Log.w(TAG, "登録済みの不具合: $it") }
        Log.i(TAG, "全 ${rows.size} 通りのうち $checked 通りを確かめた。新しい失敗 ${failures.size} 件、登録済みの不具合 ${known.size} 件")
        // 引数の誤りなどで1通りも確かめなかったときは、成功にしない。
        assertTrue("確かめた組み合わせが0通り（matrixPart=$part、全 ${rows.size} 通り）", checked > 0)
        if (failures.isNotEmpty()) {
            fail("確かめた $checked 通り（全 ${rows.size} 通り）の組み合わせのうち、次の条件が成り立ちませんでした（${failures.size} 件。登録済みの不具合の ${known.size} 件は除く）:\n" +
                failures.joinToString("\n"))
        }
    }

    /** 1つの組み合わせを当てて新しいページを開き、性質を確かめる。成り立たなかったことの一覧を返す。 */
    private fun checkRow(fixture: WebViewEngineNavigationFixture, id: Long, row: Row, index: Int, placed: List<Int>?): List<String> {
        val urlLocation = row.urlLocation
        val urlVisibility = VISIBILITIES[row[Dimension.URL_VISIBILITY]]
        val fullscreenMode = row.fullscreenMode
        val tabLocation = TAB_LOCATIONS[row[Dimension.TAB_LOCATION]]
        val portrait = row[Dimension.ORIENTATION] == 0
        val label = "row-$index " + describe(row)
        // 落ちたとき（メモリ不足など）に、どの組み合わせの最中だったかを端末のログで分かるようにする。
        val runtime = Runtime.getRuntime()
        Log.i(TAG, "開始: $label（使っているメモリ ${(runtime.totalMemory() - runtime.freeMemory()) / 1_048_576}MB）")

        // 4つのツールバーの置き場所と表示の条件を決める（端末に残っている設定に左右されないよう、すべて指定する）。
        place(AppPrefs.toolbar_tab, tabLocation, 0x01)
        place(AppPrefs.toolbar_url, urlLocation, urlVisibility)
        place(AppPrefs.toolbar_progress, LOCATION_TOP, 0x01)
        place(AppPrefs.toolbar_custom1, CUSTOM_LOCATIONS[row[Dimension.CUSTOM_LOCATION]], 0x01)
        AppPrefs.fullscreen.set(fullscreenMode != null)
        AppPrefs.fullscreen_hide_mode.set(fullscreenMode ?: 0)

        setRotation(portrait)
        fixture.await("$label: 画面の向き", 15_000) {
            fixture.onActivity { it.resources.configuration.orientation } ==
                if (portrait) Configuration.ORIENTATION_PORTRAIT else Configuration.ORIENTATION_LANDSCAPE
        }
        val statusHidden = fullscreenMode != null && fullscreenMode != 1
        val navigationHidden = fullscreenMode != null && fullscreenMode != 0
        // 読み込みの後に隠す条件は、読み込みの終わりの通知で効く（確かめるのは、どれも読み込みが終わった後）。
        val urlExpected = (urlVisibility and 0x01) != 0 &&
            !(fullscreenMode != null && (urlVisibility and 0x02) != 0) &&
            (urlVisibility and 0x04) == 0
        val problems = mutableListOf<String>()

        // 置き場所は画面を作るときに決まるので、変わったときだけ作り直す。
        val recreated = placed != row.placement
        if (recreated) fixture.recreate()
        fixture.reapplyPreferences()
        fixture.onActivity { activity ->
            BrowserActivity::class.java.getDeclaredMethod("setFullscreenIfEnable").apply { isAccessible = true }.invoke(activity)
        }
        if (recreated) {
            // 起動し直したときと同じ流れ（前のタブが戻り、そのページを読み込み直す）の直後にも、ツールバーを確かめる。
            // 試験用のタブで新しいページを開いた後だけでは、起動の直後にだけ起きる不具合を見落とす。
            fixture.await("$label: 作り直した後の読み込み", 15_000) {
                fixture.onActivity { activity -> activity.tabManager.currentTabData?.isInPageLoad == false }
            }
            problems += settle(fixture, row, "$label（作り直した直後）", index, statusHidden, navigationHidden, urlExpected, bandPx = null)
        }

        fixture.load(id, fixture.server.page(pageName(index)))
        // 帯の高さは、ページの拡大率（viewport の指定が無いページは縮めて表示される）を含めた画面の上の画素で測る。
        val bandPx = fixture.eval(id, "document.body.style.background='#00ff00';document.body.style.margin='0';" +
            "var d=document.createElement('div');d.style.cssText='position:absolute;left:0;top:0;width:100%;height:${BAND_CSS_PX}px;background:#ff00ff';" +
            "document.body.appendChild(d);window.scrollTo(0,0);" +
            "Math.round(d.getBoundingClientRect().height*window.devicePixelRatio*(window.visualViewport?window.visualViewport.scale:1))")
            .toDoubleOrNull()?.toInt() ?: 0

        problems += settle(fixture, row, label, index, statusHidden, navigationHidden, urlExpected, bandPx)
        return problems
    }

    /**
     * システムのバーが設定どおりになるのを待ち、性質が成り立つまで少し待ってから、最後の結果を返す。
     * [bandPx] が null なら、ページの先頭の帯は確かめない（帯を置いていないとき）。成り立たなければ画面を保存する。
     * 成り立たないことが全部、登録済みの不具合に当たるときは、それ以上待たない（待っても変わらず、時間だけかかるため）。
     */
    private fun settle(
        fixture: WebViewEngineNavigationFixture, row: Row, label: String, index: Int,
        statusHidden: Boolean, navigationHidden: Boolean, urlExpected: Boolean, bandPx: Int?,
    ): List<String> {
        try {
            fixture.await("$label: システムのバーの表示が設定どおり") {
                fixture.onActivity { activity ->
                    val insets = ViewCompat.getRootWindowInsets(activity.window.decorView) ?: return@onActivity false
                    insets.isVisible(WindowInsetsCompat.Type.statusBars()) == !statusHidden &&
                        insets.isVisible(WindowInsetsCompat.Type.navigationBars()) == !navigationHidden
                }
            }
        } catch (error: AssertionError) {
            return listOf("- $label: システムのバーの表示が設定どおりになりません")
        }

        // 描画が落ち着くまで、成り立つのを待ってから最後の結果を使う。
        val deadline = SystemClock.uptimeMillis() + 8_000
        var problems: List<String>
        do {
            Thread.sleep(500)
            problems = inspect(fixture, label, urlExpected, bandPx)
        } while (problems.isNotEmpty() && !allKnown(row, problems) && SystemClock.uptimeMillis() < deadline)
        if (problems.isNotEmpty()) saveScreenshot(if (bandPx == null) "row-$index-recreated" else "row-$index")
        return problems
    }

    private fun allKnown(row: Row, problems: List<String>) =
        problems.all { message -> KNOWN_ISSUES.any { it.matches(row, message) } }

    /** 今の画面で、3つの性質を確かめる。 */
    private fun inspect(fixture: WebViewEngineNavigationFixture, label: String, urlExpected: Boolean, bandPx: Int?): List<String> {
        val problems = mutableListOf<String>()
        val layout = fixture.onActivity { activity -> Layout.of(activity) }
        listOf("URL バー" to (layout.url to urlExpected), "タブのバー" to (layout.tab to true), "カスタムバー" to (layout.custom to true)).forEach { (name, pair) ->
            val (rect, expected) = pair
            if (expected) {
                if (rect == null) {
                    problems += "- $label: $name が表示されていません（${layout.summary}）"
                } else {
                    if (!Rect(0, 0, layout.width, layout.height).contains(rect)) {
                        problems += "- $label: $name が画面からはみ出しています（$rect、${layout.summary}）"
                    }
                    layout.blocked.filter { (_, area) -> Rect.intersects(area, rect) }.forEach { (what, area) ->
                        problems += "- $label: $name が$what と重なっています（$name=$rect、$what=$area、${layout.summary}）"
                    }
                }
            } else if (rect != null) {
                problems += "- $label: $name が隠れていません（$rect、${layout.summary}）"
            }
        }

        // ページの先頭の帯が、システムのバーの外に、ほぼ帯の高さのまま見えているか（上が隠れていると短くなる）。
        if (bandPx == null) return problems
        val shot = requireNotNull(instrumentation.uiAutomation.takeScreenshot()) { "画面を撮れません" }
        try {
            if (shot.width < layout.originX + layout.width || shot.height < layout.originY + layout.height) {
                problems += "- $label: 撮った画面 ${shot.width}x${shot.height} に窓（${layout.originX},${layout.originY} から ${layout.width}x${layout.height}）が収まりません"
            } else {
                // 表示しているはずのツールバーが、ページに覆われずに実際に描かれているか（部品の位置だけでは分からない）。
                listOf("URL バー" to layout.url.takeIf { urlExpected }, "タブのバー" to layout.tab, "カスタムバー" to layout.custom).forEach { (name, rect) ->
                    if (rect != null && pageColorRatio(shot, layout, rect) > 0.8) {
                        problems += "- $label: $name の場所に、ツールバーではなくページが見えています（$rect、${layout.summary}）"
                    }
                }
                val run = longestMarkerRun(shot, layout)
                if (bandPx <= 0 || run < bandPx * 0.9) {
                    problems += "- $label: ページの先頭が隠れています（帯 ${bandPx}px のうち見えるのは ${run}px、${layout.summary}）"
                }
            }
        } finally {
            shot.recycle()
        }
        return problems
    }

    /** 窓の中の [rect] の範囲で、ページの色（背景の緑か先頭の帯のマゼンタ）の画素の割合（格子状に調べる）。 */
    private fun pageColorRatio(shot: Bitmap, layout: Layout, rect: Rect): Double {
        var total = 0
        var page = 0
        for (i in 1..9) for (j in 1..9) {
            val x = layout.originX + rect.left + rect.width() * i / 10
            val y = layout.originY + rect.top + rect.height() * j / 10
            if (x !in 0 until shot.width || y !in 0 until shot.height) continue
            total++
            val color = shot.getPixel(x, y)
            if (isMarker(color) || isPageBackground(color)) page++
        }
        return if (total == 0) 0.0 else page.toDouble() / total
    }

    /** ページの背景の色（緑）か。 */
    private fun isPageBackground(color: Int) =
        Color.red(color) < 40 && Color.green(color) > 215 && Color.blue(color) < 40

    /** 画面の幅の中ほどの列で、システムのバーに当たらない部分に見えるマゼンタの最長の連続（画素）。 */
    private fun longestMarkerRun(shot: Bitmap, layout: Layout): Int {
        var best = 0
        for (x in listOf(layout.width / 2, layout.width / 3, layout.width * 2 / 3)) {
            var run = 0
            for (y in 0 until layout.height) {
                val free = layout.blocked.none { (_, area) -> area.contains(x, y) }
                if (free && isMarker(shot.getPixel(layout.originX + x, layout.originY + y))) {
                    run++
                    if (run > best) best = run
                } else {
                    run = 0
                }
            }
        }
        return best
    }

    /** 窓の中でのツールバーの位置と、ツールバーが重なってはいけない場所（座標は窓の左上から。窓の画面上の位置は origin）。 */
    private class Layout(
        val originX: Int,
        val originY: Int,
        val width: Int,
        val height: Int,
        val url: Rect?,
        val tab: Rect?,
        val custom: Rect?,
        val blocked: List<Pair<String, Rect>>,
        val summary: String,
    ) {
        companion object {
            fun of(activity: BrowserActivity): Layout {
                val decor = activity.window.decorView
                val width = decor.width
                val height = decor.height
                val insets = ViewCompat.getRootWindowInsets(decor)
                val blocked = mutableListOf<Pair<String, Rect>>()
                if (insets != null) {
                    if (insets.isVisible(WindowInsetsCompat.Type.statusBars())) {
                        edges(insets.getInsets(WindowInsetsCompat.Type.statusBars()), width, height).forEach { blocked += "ステータスバー" to it }
                    }
                    if (insets.isVisible(WindowInsetsCompat.Type.navigationBars())) {
                        edges(insets.getInsets(WindowInsetsCompat.Type.navigationBars()), width, height).forEach { blocked += "ナビゲーションバー" to it }
                    }
                    insets.displayCutout?.boundingRects?.forEach { blocked += "切り欠き" to Rect(it) }
                }
                val manager = activity.toolbarManager
                val url = visibleRect(manager.urlBar, decor)
                val tab = visibleRect(manager.tabBar, decor)
                val custom = visibleRect(manager.customBar, decor)
                val origin = IntArray(2).also { decor.getLocationOnScreen(it) }
                val summary = "窓=${width}x$height@${origin[0]},${origin[1]}, URL バー=$url, タブのバー=$tab, カスタムバー=$custom, 避ける場所=${blocked.joinToString { "${it.first}${it.second}" }}"
                return Layout(origin[0], origin[1], width, height, url, tab, custom, blocked, summary)
            }

            /** 余白（Insets）を、窓の四辺の帯に直す。 */
            private fun edges(inset: androidx.core.graphics.Insets, width: Int, height: Int) = buildList {
                if (inset.top > 0) add(Rect(0, 0, width, inset.top))
                if (inset.bottom > 0) add(Rect(0, height - inset.bottom, width, height))
                if (inset.left > 0) add(Rect(0, 0, inset.left, height))
                if (inset.right > 0) add(Rect(width - inset.right, 0, width, height))
            }

            /** 見えているツールバーの、窓の中で見えている部分（見えていなければ null）。 */
            private fun visibleRect(view: View, decor: View): Rect? {
                if (!view.isShown || view.width <= 0 || view.height <= 0) return null
                val local = Rect()
                if (!view.getGlobalVisibleRect(local)) return null
                val decorOnScreen = IntArray(2).also { decor.getLocationOnScreen(it) }
                local.offset(-decorOnScreen[0], -decorOnScreen[1])
                // 窓の外へ完全に押し出されたもの（スクロールで隠れたものなど）は、見えていないものとして扱う。
                return if (local.width() > 0 && local.height() > 0) local else null
            }
        }
    }

    /**
     * 成り立たなかった組み合わせの画面を、アプリの外部の保存先（Android/data/<パッケージ>/files/toolbar-matrix）に残す。
     * 端末から取り出して、見える結果を確かめるため。
     */
    private fun saveScreenshot(name: String) {
        val shot = instrumentation.uiAutomation.takeScreenshot() ?: return
        try {
            val dir = instrumentation.targetContext.getExternalFilesDir("toolbar-matrix") ?: return
            dir.mkdirs()
            java.io.File(dir, "$name.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            shot.recycle()
        }
    }

    private fun place(container: ToolbarContainer, location: Int, visibility: Int) {
        container.location.set(location)
        container.location_landscape.set(-1)
        container.location_priority.set(1)
        container.location_landscape_priority.set(-1)
        container.visibility.set(visibility)
    }

    /** 変えた設定の元の値（保存はしていないので、プロセスの中の値を戻すだけ）。 */
    private class Saved {
        private val fullscreen = AppPrefs.fullscreen.get()
        private val adBlock = AppPrefs.ad_block.get()
        private val hideMode = AppPrefs.fullscreen_hide_mode.get()
        private val toolbars = listOf(AppPrefs.toolbar_tab, AppPrefs.toolbar_url, AppPrefs.toolbar_progress, AppPrefs.toolbar_custom1)
            .map { container ->
                container to listOf(
                    container.location.get(), container.location_landscape.get(), container.location_priority.get(),
                    container.location_landscape_priority.get(), container.visibility.get(),
                )
            }

        fun restore() {
            AppPrefs.ad_block.set(adBlock)
            AppPrefs.fullscreen.set(fullscreen)
            AppPrefs.fullscreen_hide_mode.set(hideMode)
            toolbars.forEach { (container, values) ->
                container.location.set(values[0])
                container.location_landscape.set(values[1])
                container.location_priority.set(values[2])
                container.location_landscape_priority.set(values[3])
                container.visibility.set(values[4])
            }
        }
    }

    private fun describe(row: Row) = buildString {
        append("[URL バー=").append(LOCATION_NAMES.getValue(row.urlLocation))
        append("・").append(VISIBILITY_NAMES[row[Dimension.URL_VISIBILITY]])
        append("、タブのバー=").append(LOCATION_NAMES.getValue(TAB_LOCATIONS[row[Dimension.TAB_LOCATION]]))
        append("、カスタムバー=").append(LOCATION_NAMES.getValue(CUSTOM_LOCATIONS[row[Dimension.CUSTOM_LOCATION]]))
        append("、全画面=").append(FULLSCREEN_NAMES[row[Dimension.FULLSCREEN]])
        append("、向き=").append(if (row[Dimension.ORIENTATION] == 0) "縦" else "横")
        append("、切り欠き=").append(if (row[Dimension.CUTOUT] == 1) "あり" else "なし")
        append("、ナビ=").append(if (row[Dimension.NAVIGATION] == 1) "3ボタン" else "ジェスチャー")
        append("]")
    }

    /**
     * どの2つの設定の値の組も、少なくとも1つの組み合わせに現れるように組み合わせを作る（乱数を使わない貪欲法）。
     * 作った後に、すべての組が現れていることを確かめる。
     */
    private fun pairwise(sizes: Map<Dimension, Int>): List<Row> {
        val dimensions = sizes.keys.toList()
        data class Pair2(val first: Int, val a: Int, val second: Int, val b: Int)
        val uncovered = linkedSetOf<Pair2>()
        for (i in dimensions.indices) for (j in i + 1 until dimensions.size)
            for (a in 0 until sizes.getValue(dimensions[i])) for (b in 0 until sizes.getValue(dimensions[j]))
                uncovered += Pair2(i, a, j, b)
        val all = uncovered.toSet()
        val rows = mutableListOf<IntArray>()
        while (uncovered.isNotEmpty()) {
            val seed = uncovered.first()
            val row = IntArray(dimensions.size) { -1 }
            row[seed.first] = seed.a
            row[seed.second] = seed.b
            for (k in dimensions.indices) {
                if (row[k] >= 0) continue
                row[k] = (0 until sizes.getValue(dimensions[k])).maxByOrNull { value ->
                    dimensions.indices.count { other ->
                        other != k && row[other] >= 0 &&
                            (if (other < k) Pair2(other, row[other], k, value) else Pair2(k, value, other, row[other])) in uncovered
                    }
                } ?: 0
            }
            uncovered.removeAll { row[it.first] == it.a && row[it.second] == it.b }
            rows += row
        }
        val covered = all.filter { pair -> rows.any { it[pair.first] == pair.a && it[pair.second] == pair.b } }
        assertTrue("組み合わせが、すべての値の組を含んでいません", covered.size == all.size)
        return rows.map { row -> Row(dimensions.indices.associate { dimensions[it] to row[it] }) }
    }

    private fun pageName(index: Int): String {
        var n = index
        val letters = StringBuilder()
        do {
            letters.append('a' + n % 26)
            n /= 26
        } while (n > 0)
        return "matrix_$letters"
    }

    /** ページの先頭に置いた帯の色（マゼンタ）か。 */
    private fun isMarker(color: Int) =
        Color.red(color) > 215 && Color.green(color) < 40 && Color.blue(color) > 215

    private fun overlayLine(name: String): String? =
        shell("cmd overlay list").lineSequence().firstOrNull { it.trim().endsWith(name) }

    private fun setCutout(enabled: Boolean) {
        val line = overlayLine(CUTOUT_OVERLAY) ?: return
        if (line.contains("[x]") == enabled) return
        shell("cmd overlay ${if (enabled) "enable" else "disable"} $CUTOUT_OVERLAY")
        Thread.sleep(3_000)
    }

    private fun setNavigation(overlay: String) {
        if (overlayLine(overlay)?.contains("[x]") == true) return
        shell("cmd overlay enable-exclusive --category $overlay")
        Thread.sleep(3_000)
    }

    private fun setRotation(portrait: Boolean) {
        shell("wm user-rotation lock ${if (portrait) 0 else 1}")
    }

    /** 「wm user-rotation」が返した元の状態（free、または lock と向き）に戻す。 */
    private fun restoreRotation(initial: String) {
        val words = initial.split(Regex("\\s+")).filter { it.isNotEmpty() }
        when {
            words.firstOrNull() == "free" -> shell("wm user-rotation free")
            words.firstOrNull() == "lock" && words.size >= 2 -> shell("wm user-rotation lock ${words[1]}")
            else -> shell("wm user-rotation free")
        }
    }

    private fun shell(command: String): String {
        val pfd = instrumentation.uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes().toString(Charsets.UTF_8) }
    }

    private companion object {
        const val CUTOUT_OVERLAY = "com.android.internal.emulation.pixel_7"
        val NAVIGATION_OVERLAYS = listOf("com.android.internal.systemui.navbar.gestural", "com.android.internal.systemui.navbar.threebutton")

        /** ページの先頭に置く帯の高さ（CSS の px）。 */
        const val BAND_CSS_PX = 120

        const val LOCATION_TOP = 0
        const val TAG = "ToolbarLayoutMatrix"

        /** ツールバーの位置の値（ToolbarManager の LOCATION_*）と、設定の画面の名前。 */
        val LOCATION_NAMES = mapOf(
            0 to "上部バー", 7 to "上部バー(常時表示)", 1 to "下部バー", 9 to "下部透過バー(常時表示)", 8 to "下部バー(常時表示)",
            2 to "Webバー", 3 to "Webバー (固定)", 5 to "左部バー", 6 to "右部バー",
        )

        /** URL バー・タブのバーで選べる位置（pref_toolbar_location_values）。URL バーで全部を試す。 */
        val URL_LOCATIONS = listOf(0, 7, 1, 9, 8, 2, 3)

        /** タブのバーは上と下だけを試す（位置の種類は URL バーで網羅する）。 */
        val TAB_LOCATIONS = listOf(0, 1)

        /** カスタムバーだけが選べる左右と、上・下（pref_toolbar_location_custom_values のうち）。 */
        val CUSTOM_LOCATIONS = listOf(0, 1, 5, 6)

        /** 登録済みの不具合（直したら外す）。 */
        val KNOWN_ISSUES = listOf(
            // Webバー (固定) で URL バーが出ない。
            KnownIssue(88) { row, message -> row.urlLocation == 3 && message.contains("URL バー") && isNotDrawn(message) },
            // Webバー で起動の後に URL バーが出ない。
            KnownIssue(89) { row, message -> row.urlLocation == 2 && message.contains("URL バー") && isNotDrawn(message) },
            // 全画面でステータスバーを隠したとき、上に表示したままのツールバーが切り欠きに重なる。
            KnownIssue(90) { row, message -> row.fullscreenMode.let { it == 0 || it == 2 } && message.contains("が切り欠き と重なっています") },
        )

        private fun isNotDrawn(message: String) = message.contains("が表示されていません") || message.contains("ツールバーではなくページが見えています")

        /** URL バーの表示の条件（ToolbarVisibilityContainer のビット）。 */
        val VISIBILITIES = listOf(0x01, 0x01 or 0x02, 0x01 or 0x04)
        val VISIBILITY_NAMES = listOf("常に表示", "全画面で隠す", "読み込みの後に隠す")

        /** 全画面の種類（null は全画面でない。0: ステータスバーを隠す、1: ナビゲーションを隠す、2: 両方を隠す）。 */
        val FULLSCREEN_MODES = listOf(null, 0, 1, 2)
        val FULLSCREEN_NAMES = listOf("オフ", "ステータスバーを隠す", "ナビゲーションを隠す", "両方を隠す")
    }
}
