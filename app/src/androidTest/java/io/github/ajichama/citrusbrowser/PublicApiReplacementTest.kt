package io.github.ajichama.citrusbrowser

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ProgressBar
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.material.snackbar.Snackbar
import io.github.ajichama.citrusbrowser.bookmark.overflow.MenuType
import io.github.ajichama.citrusbrowser.bookmark.overflow.view.BookmarkOverflowMenuActivity
import io.github.ajichama.citrusbrowser.legacy.settings.activity.MainSettingsActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs
import io.github.ajichama.citrusbrowser.bookmark.R as BookmarkR
import io.github.ajichama.citrusbrowser.ui.R as UiR

/**
 * ライブラリの内部向けの API を公開の API に置き換えた部品が、利用者に見える形で今までどおり動くことを確かめる。
 */
@RunWith(AndroidJUnit4::class)
class PublicApiReplacementTest {
    /** ページの読み込みの進行のバー: 進んだ部分はテーマの強調の色、残りは背景の色で描かれる。 */
    @Test(timeout = 60_000)
    fun pageProgressBarIsDrawnInThemeColors() {
        ActivityScenario.launch(MainSettingsActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val id = layoutId(activity, "toolbar_progress")
                val root = activity.layoutInflater.inflate(id, FrameLayout(activity), false)
                val bar = findProgressBar(root) ?: error("進行のバーがありません")
                bar.progress = 50
                val width = 400
                val height = bar.minimumHeight.coerceAtLeast(12)
                bar.measure(
                    View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
                )
                bar.layout(0, 0, width, height)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                bar.draw(Canvas(bitmap))
                val progress = bitmap.getPixel(width / 4, height / 2)
                val rest = bitmap.getPixel(width * 3 / 4, height / 2)
                bitmap.recycle()

                val value = TypedValue()
                check(activity.theme.resolveAttribute(androidx.appcompat.R.attr.colorControlActivated, value, true))
                val accent = if (value.resourceId != 0) ContextCompat.getColor(activity, value.resourceId) else value.data
                val background = ContextCompat.getColor(activity, UiR.color.progressBarBackground)
                assertTrue("進んだ部分の色 ${hex(progress)}（期待 ${hex(accent)}）", sameColor(progress, accent))
                assertTrue("残りの部分の色 ${hex(rest)}（期待 ${hex(background)}）", sameColor(rest, background))
            }
        }
    }

    /** 浮くボタン: Snackbar が出ると、隠れないように上へずれる。 */
    @Test(timeout = 60_000)
    fun floatingButtonMovesUpForSnackbar() {
        ActivityScenario.launch(MainSettingsActivity::class.java).use { scenario ->
            lateinit var fab: View
            scenario.onActivity { activity ->
                val root = activity.layoutInflater.inflate(layoutId(activity, "recycler_with_fab"), null) as ViewGroup
                activity.setContentView(root)
                fab = findByClass(root, "com.github.clans.fab.FloatingActionButton") ?: error("浮くボタンがありません")
            }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { assertEquals("Snackbar を出す前からずれています", 0f, fab.translationY) }
            scenario.onActivity { activity ->
                val root = (activity.findViewById<ViewGroup>(android.R.id.content)).getChildAt(0)
                Snackbar.make(root, "テスト", Snackbar.LENGTH_INDEFINITE).show()
            }
            val moved = waitUntil { var y = 0f; scenario.onActivity { y = fab.translationY }; y < 0f }
            var y = 0f
            scenario.onActivity { y = fab.translationY }
            assertTrue("Snackbar が出ても浮くボタンが上へずれません（translationY=$y）", moved)
        }
    }

    /** ブックマークの︙メニューの表示の設定: メニューの定義の項目がすべて並ぶ。 */
    @Test(timeout = 60_000)
    fun bookmarkOverflowMenuSettingsListsAllItems() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        for ((type, expected) in listOf(MenuType.SITE to 13, MenuType.FOLDER to 7)) {
            ActivityScenario.launch<BookmarkOverflowMenuActivity>(
                BookmarkOverflowMenuActivity.createIntent(context, type),
            ).use { scenario ->
                var count = -1
                waitUntil {
                    scenario.onActivity { activity ->
                        count = activity.findViewById<RecyclerView>(BookmarkR.id.recyclerView)?.adapter?.itemCount ?: -1
                    }
                    count == expected
                }
                assertEquals("種類 $type のメニューの項目の数", expected, count)
            }
        }
    }

    private fun layoutId(activity: android.app.Activity, name: String): Int =
        activity.resources.getIdentifier(name, "layout", activity.packageName).takeIf { it != 0 }
            ?: activity.resources.getIdentifier(name, "layout", BASE_PACKAGE).also { check(it != 0) { "$name がありません" } }

    private fun findProgressBar(view: View): ProgressBar? = when (view) {
        is ProgressBar -> view
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { findProgressBar(view.getChildAt(it)) }
        else -> null
    }

    private fun findByClass(view: View, name: String): View? = when {
        view.javaClass.name == name -> view
        view is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { findByClass(view.getChildAt(it), name) }
        else -> null
    }

    private fun waitUntil(condition: () -> Boolean): Boolean {
        val end = SystemClock.uptimeMillis() + 10_000
        while (SystemClock.uptimeMillis() < end) {
            if (condition()) return true
            SystemClock.sleep(100)
        }
        return condition()
    }

    /** 色の各成分（透明度を含む）が近いか。描画の丸めの差を許す。 */
    private fun sameColor(actual: Int, expected: Int): Boolean =
        abs(Color.alpha(actual) - Color.alpha(expected)) <= 3 &&
            abs(Color.red(actual) - Color.red(expected)) <= 3 &&
            abs(Color.green(actual) - Color.green(expected)) <= 3 &&
            abs(Color.blue(actual) - Color.blue(expected)) <= 3

    private fun hex(color: Int) = "#%08X".format(color)

    private companion object {
        const val BASE_PACKAGE = "io.github.ajichama.citrusbrowser"
    }
}
