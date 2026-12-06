package io.github.ajichama.citrusbrowser

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.RectShape
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.core.content.ContextCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.ajichama.citrusbrowser.legacy.settings.activity.MainSettingsActivity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import io.github.ajichama.citrusbrowser.ui.R as UiR

/**
 * 画面の部品のアイコンの色付け（app:tint）が、実際の描画に効いていることを確かめる。
 * 各部品の画像を赤い四角に差し替えて描き、赤のままでなくアイコンの色（または白）になった部品を数える。
 * 明暗はアプリのテーマの設定で決まるので、明るい構成と暗い構成の両方を作って描く。
 */
@RunWith(AndroidJUnit4::class)
class ImageTintLayoutsTest {
    @Test(timeout = 120_000)
    fun tintedIconsAreDrawnInTheTintColor() {
        val problems = mutableListOf<String>()
        ActivityScenario.launch(MainSettingsActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                for ((label, night) in listOf("明" to Configuration.UI_MODE_NIGHT_NO, "暗" to Configuration.UI_MODE_NIGHT_YES)) {
                    val config = Configuration(activity.resources.configuration).apply {
                        uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
                    }
                    val context = ContextThemeWrapper(activity.createConfigurationContext(config), UiR.style.BrowserThemeDayNight)
                    val value = TypedValue()
                    check(context.theme.resolveAttribute(UiR.attr.iconColor, value, true)) { "iconColor をテーマから引けません" }
                    val iconColor = opaque(if (value.resourceId != 0) ContextCompat.getColor(context, value.resourceId) else value.data)
                    // 構成が本当に切り替わったかを、アイコンの色の値で確かめる。
                    val expectedIcon = if (night == Configuration.UI_MODE_NIGHT_NO) LIGHT_ICON else DARK_ICON
                    if (iconColor != expectedIcon) problems += "$label: アイコンの色が #%08X（期待 #%08X）".format(iconColor, expectedIcon)
                    val inflater = activity.layoutInflater.cloneInContext(context)
                    val parent = FrameLayout(context)
                    for ((name, expected) in LAYOUTS) {
                        val id = context.resources.getIdentifier(name, "layout", context.packageName)
                            .takeIf { it != 0 } ?: context.resources.getIdentifier(name, "layout", BASE_PACKAGE)
                        if (id == 0) {
                            problems += "$name: 画面の部品が見つかりません"
                            continue
                        }
                        val root = try {
                            inflater.inflate(id, parent, false)
                        } catch (e: Exception) {
                            problems += "$label $name: 作れません: ${e.javaClass.simpleName}: ${e.message}"
                            continue
                        }
                        val colors = imageViews(root).map { drawnColor(it) }.filter { it != Color.RED }
                        val wrong = colors.filter { it != iconColor && it != Color.WHITE }
                        if (colors.size < expected || wrong.isNotEmpty()) {
                            problems += "$label $name: 色の付いた部品 ${colors.size} 件（期待 $expected 件以上）、" +
                                "想定外の色 ${wrong.map { "#%08X".format(it) }}"
                        }
                    }
                }
            }
        }
        assertEquals("色付けが描画に効いていない部品があります", emptyList<String>(), problems)
    }

    private fun imageViews(view: View): List<ImageView> = when (view) {
        is ImageView -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { imageViews(view.getChildAt(it)) }
        else -> emptyList()
    }

    /** 画像を赤い四角に差し替えて描き、真ん中の色を返す（背景は描かない）。 */
    private fun drawnColor(view: ImageView): Int {
        view.background = null
        view.setImageDrawable(ShapeDrawable(RectShape()).apply {
            paint.color = Color.RED
            intrinsicWidth = SIZE
            intrinsicHeight = SIZE
        })
        view.setPadding(0, 0, 0, 0)
        val spec = View.MeasureSpec.makeMeasureSpec(SIZE, View.MeasureSpec.EXACTLY)
        view.measure(spec, spec)
        view.layout(0, 0, SIZE, SIZE)
        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return opaque(bitmap.getPixel(SIZE / 2, SIZE / 2)).also { bitmap.recycle() }
    }

    private fun opaque(color: Int) = color or 0xFF000000.toInt()

    private companion object {
        const val SIZE = 48
        const val LIGHT_ICON = 0xFF222222.toInt()
        const val DARK_ICON = 0xFFE6E6E6.toInt()
        const val BASE_PACKAGE = "io.github.ajichama.citrusbrowser"

        /** 画面の部品の名前と、app:tint で色を付けている部品の数。 */
        val LAYOUTS = mapOf(
            "action_custom_item" to 1,
            "find_onpage" to 3,
            "fragment_multi_finger_edit" to 5,
            "fragment_multi_finger_edit_item" to 1,
            "fragment_userjs_item" to 1,
            "menu_list_item" to 1,
            "page_fast_scroll" to 3,
            "pattern_add_websetting" to 1,
            "search_activity_list_history_item" to 1,
            "search_activity_list_item" to 1,
            "select_action_item" to 2,
            "tab_list_item" to 1,
            "tab_list_item_horizontal" to 1,
            "bookmark_item_folder" to 2,
            "bookmark_item_folder_simple" to 2,
            "bookmark_item_site" to 1,
            "bookmark_item_site_simple" to 1,
            "dialog_title" to 1,
            "fragment_download_list_item" to 1,
            "history_item" to 1,
            "search_activity_suggest_history" to 1,
            "search_activty_suggest_suggest" to 1,
            "search_seach_bar" to 1,
            "search_url_list_edit_item" to 1,
            "seekbar_preference" to 2,
        )
    }
}
