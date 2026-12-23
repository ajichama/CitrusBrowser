package io.github.ajichama.citrusbrowser

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.util.TypedValue
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs
import io.github.ajichama.citrusbrowser.legacy.R as LegacyR
import io.github.ajichama.citrusbrowser.ui.R as UiR

/**
 * 表示の設定「URLボックスを表示」で、ブラウザの画面の URL 欄の見た目が変わることを確かめる（#106）。
 * オンのときは URL 欄が枠の色で塗られ、オフのときは枠を描かない。
 */
@RunWith(AndroidJUnit4::class)
class UrlBoxSettingTest {
    @Test(timeout = 180_000)
    fun urlFieldHasBoxOnlyWhenSettingIsOn() {
        val saved = AppPrefs.toolbar_url_box.get()
        try {
            withEngineNavigationFixture { fixture ->
                for (box in listOf(false, true)) {
                    // 保存はせず、このプロセスの中の値だけを変える（終わったら戻す）。URL バーは画面を作るときに選ぶので、作り直す。
                    AppPrefs.toolbar_url_box.set(box)
                    fixture.recreate()
                    val (center, boxColor) = fixture.onActivity { activity ->
                        val value = TypedValue()
                        check(activity.theme.resolveAttribute(UiR.attr.urlBarBoxColor, value, true))
                        val color = if (value.resourceId != 0) activity.getColor(value.resourceId) else value.data
                        backgroundCenter(activity.findViewById(LegacyR.id.centerUrlButton) ?: error("URL 欄がありません")) to color
                    }
                    if (box) {
                        assertTrue("オンの URL 欄が枠の色 ${hex(boxColor)} で塗られていません: ${hex(center)}", sameColor(center, boxColor))
                    } else {
                        assertEquals("オフの URL 欄に枠が描かれています: ${hex(center)}", 0, Color.alpha(center))
                    }
                }
            }
        } finally {
            AppPrefs.toolbar_url_box.set(saved)
        }
    }

    /** URL 欄の背景を、URL 欄と同じ大きさに描いて、中央の色を返す。 */
    private fun backgroundCenter(field: View): Int {
        val background = field.background ?: return Color.TRANSPARENT
        val width = field.width.coerceAtLeast(1)
        val height = field.height.coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        background.setBounds(0, 0, width, height)
        background.draw(Canvas(bitmap))
        return bitmap.getPixel(width / 2, height / 2).also { bitmap.recycle() }
    }

    private fun sameColor(actual: Int, expected: Int): Boolean =
        abs(Color.alpha(actual) - Color.alpha(expected)) <= 3 &&
            abs(Color.red(actual) - Color.red(expected)) <= 3 &&
            abs(Color.green(actual) - Color.green(expected)) <= 3 &&
            abs(Color.blue(actual) - Color.blue(expected)) <= 3

    private fun hex(color: Int) = "#%08X".format(color)
}
