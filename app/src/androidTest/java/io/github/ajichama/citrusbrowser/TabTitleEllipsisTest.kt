package io.github.ajichama.citrusbrowser

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import io.github.ajichama.citrusbrowser.legacy.R as LegacyR
import io.github.ajichama.citrusbrowser.ui.R as UiR

/**
 * タブの見出しで、ファビコンの付いた長い題が、表示できる幅で「…」付きで省略されることを確かめる（#105）。
 * 省略の幅にファビコンの分を含めていないと、省略した題がはみ出して単語の区切りで2行目へ折り返し、
 * 先頭の単語までしか見えなかった。
 */
@RunWith(AndroidJUnit4::class)
class TabTitleEllipsisTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test(timeout = 60_000)
    fun longTitleWithFaviconIsEllipsizedOnOneLine() {
        instrumentation.runOnMainSync {
            val context = ContextThemeWrapper(instrumentation.targetContext, UiR.style.BrowserThemeDayNight_Browser)
            val density = context.resources.displayMetrics.density
            val title = "Example Domain Names Reserved For Documentation Purposes"
            // タブの幅を何通りか変えて確かめる（報告では幅によって起きた）。
            for (widthDp in listOf(100, 120, 140, 160, 200)) {
                val tab = LayoutInflater.from(context).inflate(LegacyR.layout.tab_item, FrameLayout(context), false)
                val text = tab.findViewById<TextView>(LegacyR.id.textView)
                val favicon = ColorDrawable(Color.RED).apply { setBounds(0, 0, (16 * density).toInt(), (16 * density).toInt()) }
                text.setCompoundDrawables(favicon, null, null, null)
                text.text = title

                val width = (widthDp * density).toInt()
                val height = (36 * density).toInt()
                tab.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
                tab.layout(0, 0, width, height)

                val layout = text.layout ?: error("題の配置がありません（幅 ${widthDp}dp）")
                val shown = layout.text.subSequence(0, layout.getLineEnd(0)).toString()
                assertEquals("題が1行に収まっていません（幅 ${widthDp}dp、1行目「$shown」）", 1, layout.lineCount)
                assertTrue("題の末尾に「…」がありません（幅 ${widthDp}dp、表示「$shown」）", shown.endsWith("…"))
            }
        }
    }
}
