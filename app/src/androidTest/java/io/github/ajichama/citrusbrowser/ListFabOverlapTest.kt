package io.github.ajichama.citrusbrowser

import android.graphics.Rect
import android.os.SystemClock
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.adblock.ui.abp.AbpActivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import io.github.ajichama.citrusbrowser.adblock.R as AdBlockR

/**
 * 右下に追加のボタンが浮く一覧で、最後までスクロールしたときに、最後の項目の操作する部品がボタンに隠れないことを確かめる（#108）。
 */
@RunWith(AndroidJUnit4::class)
class ListFabOverlapTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    /** 広告ブロックのフィルタの一覧: 最後の項目のチェックボックスに、追加のボタンが重ならない。 */
    @Test(timeout = 60_000)
    fun lastFilterCheckBoxIsNotUnderAddButton() {
        ActivityScenario.launch(AbpActivity::class.java).use { scenario ->
            lateinit var list: RecyclerView
            var count = 0
            val deadline = SystemClock.uptimeMillis() + 20_000
            while (count == 0 && SystemClock.uptimeMillis() < deadline) {
                scenario.onActivity {
                    list = it.findViewById(AdBlockR.id.recyclerView)
                    count = list.adapter?.itemCount ?: 0
                }
                if (count == 0) SystemClock.sleep(200)
            }
            assertTrue("フィルタの一覧が空です", count > 0)

            scenario.onActivity { list.scrollToPosition(count - 1) }
            instrumentation.waitForIdleSync()
            scenario.onActivity { activity ->
                // 初めから入っているフィルタだけで、CI のエミュレーターの画面では最後の項目が画面の下の端（ボタンの高さ）まで届く。
                val row = list.findViewHolderForAdapterPosition(count - 1)?.itemView ?: error("最後の項目が表示されていません")
                val box = screenRect(row.findViewById(AdBlockR.id.enableCheckBox))
                val fab = screenRect(activity.findViewById(AdBlockR.id.fab))
                assertFalse("最後の項目のチェックボックス $box に、追加のボタン $fab が重なっています", Rect.intersects(box, fab))
            }
        }
    }

    private fun screenRect(view: View): Rect {
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        return Rect(location[0], location[1], location[0] + view.width, location[1] + view.height)
    }
}
