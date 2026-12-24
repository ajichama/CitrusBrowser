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

import android.content.ContentUris
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Parcel
import android.provider.MediaStore
import android.webkit.WebView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import io.github.ajichama.citrusbrowser.legacy.action.SingleAction
import io.github.ajichama.citrusbrowser.legacy.action.item.SaveScreenshotSingleAction
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 「スクリーンショットの保存」の操作の設定（ページ全体を撮る）が、保存と画面の受け渡しを通っても残り、
 * 実際に保存される画像に効くことを、画像の高さで確かめる（#63）。
 * ページ全体を撮るには WebView を作る前に描画の設定が要るので、このクラスは単独のプロセスで動かす。
 */
@RunWith(AndroidJUnit4::class)
class ScreenshotSettingTest {
    @Test(timeout = 120_000)
    fun wholePageSettingIsKeptAndCapturesWholePage() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val resolver = instrumentation.targetContext.contentResolver
        // 保存された設定は変えず、このプロセスの中の値だけを有効にする（終わったら戻す）。
        val slowRendering = AppPrefs.slow_rendering.get()
        instrumentation.runOnMainSync { WebView.enableSlowWholeDocumentDraw() }
        AppPrefs.slow_rendering.set(true)
        val created = mutableListOf<Uri>()
        try {
            withEngineNavigationFixture { fixture ->
                val id = fixture.newTab()
                val page = fixture.server.page("screenshot")
                fixture.load(id, page)
                // ページを伸ばし、WebView が画面より長くなったのを待ってから撮る。伸ばした直後は、WebView がまだ長さを
                // 反映しておらず、ページ全体の撮影が画面の高さになることがあった。待つ間は毎回伸ばし直す（何度当てても同じ）。
                fixture.await("ページが画面より長くなる", timeout = 20_000) {
                    fixture.eval(id, "document.body.style.minHeight='3000px';document.body.offsetHeight")
                    fixture.ui { fixture.tab(id).mWebView.let { it.computeVerticalScrollRangeMethod() > it.view.height * 1.2 } }
                }
                val viewHeight = fixture.ui { fixture.tab(id).mWebView.view.height }

                val whole = reloaded(saved(SaveScreenshotSingleAction.SS_TYPE_ALL))
                val part = reloaded(saved(SaveScreenshotSingleAction.SS_TYPE_PART))
                assertEquals("保存と受け渡しの後に、ページ全体を撮る設定が残っていません", SaveScreenshotSingleAction.SS_TYPE_ALL, whole.type)

                val wholeHeight = capture(fixture, id, whole, created)
                val partHeight = capture(fixture, id, part, created)
                // 撮る間にツールバーが隠れると WebView が高くなるので、撮った後の高さとも比べる。
                val viewHeightAfter = fixture.ui { fixture.tab(id).mWebView.view.height }
                val visibleHeight = maxOf(viewHeight, viewHeightAfter)
                assertTrue("見えている範囲の撮影が画面より高くなっています: $partHeight > $visibleHeight", partHeight <= visibleHeight)
                assertTrue("ページ全体を撮る設定で、画面より長い画像になりません: $wholeHeight（画面 $viewHeight）", wholeHeight > viewHeight * 1.2)
            }
        } finally {
            AppPrefs.slow_rendering.set(slowRendering)
            created.forEach { resolver.delete(it, null, null) }
        }
    }

    /** 操作の一覧の設定の保存（JSON）から読み出した操作。 */
    private fun saved(type: Int): SaveScreenshotSingleAction {
        val reader = JsonReader.of(Buffer().writeUtf8("""{"0":$type}"""))
        return SingleAction.makeInstance(SingleAction.SAVE_SCREENSHOT, reader) as SaveScreenshotSingleAction
    }

    /** 操作を選ぶ画面から返すとき（Parcel）と、もう一度保存して読み出すとき（JSON）を通す。 */
    private fun reloaded(action: SaveScreenshotSingleAction): SaveScreenshotSingleAction {
        val parcel = Parcel.obtain()
        val passed = try {
            action.writeToParcel(parcel, 0)
            parcel.setDataPosition(0)
            SaveScreenshotSingleAction.CREATOR.createFromParcel(parcel)
        } finally {
            parcel.recycle()
        }
        val buffer = Buffer()
        JsonWriter.of(buffer).use { writer ->
            writer.beginArray()
            passed.writeIdAndData(writer)
            writer.endArray()
        }
        val reader = JsonReader.of(buffer)
        reader.beginArray()
        val restored = SingleAction.makeInstance(reader.nextInt(), reader) as SaveScreenshotSingleAction
        reader.endArray()
        return restored
    }

    /** 操作を実行し、新しく保存された画像の高さを返す。 */
    private fun capture(fixture: WebViewEngineNavigationFixture, id: Long, action: SingleAction, created: MutableList<Uri>): Int {
        val resolver = InstrumentationRegistry.getInstrumentation().targetContext.contentResolver
        val before = created.toSet()
        fixture.run(id, action)
        var uri: Uri? = null
        fixture.await("撮影した画像の保存") {
            resolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Images.Media._ID),
                "${MediaStore.Images.Media.DISPLAY_NAME} LIKE 'ss_%'", null, "${MediaStore.Images.Media._ID} DESC")?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val found = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cursor.getLong(0))
                    if (found !in before) uri = found
                }
            }
            uri != null
        }
        val saved = requireNotNull(uri)
        created += saved
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(saved).use { BitmapFactory.decodeStream(it, null, options) }
        assertTrue("保存した画像を読めません", options.outHeight > 0)
        return options.outHeight
    }
}
