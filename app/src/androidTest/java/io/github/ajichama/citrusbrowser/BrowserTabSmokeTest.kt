/*
 * Copyright (C) 2026 CitrusBrowser contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.github.ajichama.citrusbrowser

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.ajichama.citrusbrowser.legacy.action.SingleAction
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 起動とタブの基本の操作（開く・切り替える・閉じる・開き直す）を、実際の操作の経路で確かめる。
 * テスト用に開いたタブだけを使い、既存のタブ・設定は変えない（後始末は補助が行う）。
 */
@RunWith(AndroidJUnit4::class)
class BrowserTabSmokeTest {
    @Test(timeout = 90_000)
    fun opensSwitchesClosesAndRestoresTabs() = withEngineNavigationFixture { fixture ->
        // 開く: 新しいタブは末尾に入り、選ばれた状態になる。
        val first = fixture.newTab()
        val firstPage = fixture.server.page("smoke_first")
        fixture.load(first, firstPage)
        val second = fixture.newTab()
        val secondPage = fixture.server.page("smoke_second")
        fixture.load(second, secondPage)
        assertEquals("新しいタブが選ばれていません", second, fixture.currentId())
        val ids = fixture.ids()
        assertEquals("新しいタブが並びの末尾に入っていません", listOf(first, second), ids.takeLast(2))

        // 切り替える: 左右のタブへ移る操作。
        fixture.run(second, SingleAction.makeInstance(SingleAction.LEFT_TAB))
        fixture.await("左のタブへ移る") { fixture.currentId() == first }
        fixture.run(first, SingleAction.makeInstance(SingleAction.RIGHT_TAB))
        fixture.await("右のタブへ移る") { fixture.currentId() == second }

        // 閉じる: 閉じたタブは並びから消え、隣のタブが選ばれる。
        fixture.run(second, SingleAction.makeInstance(SingleAction.CLOSE_TAB))
        fixture.await("タブを閉じる") { second !in fixture.ids() }
        assertFalse("閉じたタブが選ばれたままです", fixture.currentId() == second)
        assertEquals("閉じたタブ以外の並びが変わりました", ids - second, fixture.ids())

        // 開き直す: 閉じたタブの履歴が有効なら、同じページのタブが戻る（履歴は元の件数に戻る）。
        if (fixture.ui { AppPrefs.save_closed_tab.get() }) {
            val restored = fixture.run(first, SingleAction.makeInstance(SingleAction.RESTORE_TAB))
            assertEquals("開き直したタブは一件です", 1, restored.size)
            val tab = restored.single()
            fixture.await("開き直したタブが同じページを開く") { fixture.ui { fixture.tab(tab).url == secondPage.url } }
            assertEquals("開き直したタブが選ばれていません", tab, fixture.currentId())
        }
        assertTrue("最初に開いたタブが残っていません", first in fixture.ids())
    }

    /** 操作でタブごとに切り替えたスクリプトと画像の状態が、設定の画面から戻っても保たれる（#59）。 */
    @Test(timeout = 90_000)
    fun keepsPerTabScriptAndImageTogglesAfterSettings() = withEngineNavigationFixture { fixture ->
        val toggled = fixture.newTab()
        fixture.load(toggled, fixture.server.page("toggle_kept"))
        val other = fixture.newTab()
        fixture.load(other, fixture.server.page("toggle_other"))
        val javaScript = fixture.ui { AppPrefs.javascript.get() }
        val images = fixture.ui { !AppPrefs.block_web_images.get() }

        val rendering = fixture.ui { AppPrefs.rendering.get() }
        val theme = fixture.ui { AppPrefs.webTheme.get() }
        val tabRendering = if (rendering == 1) 2 else 1
        val tabTheme = if (theme == 1) 2 else 1
        val encoding = fixture.ui { AppPrefs.default_encoding.get() }
        val tabEncoding = if (encoding.equals("Shift_JIS", true)) "EUC-JP" else "Shift_JIS"

        fixture.run(toggled, SingleAction.makeInstance(SingleAction.TOGGLE_JS))
        fixture.run(toggled, SingleAction.makeInstance(SingleAction.TOGGLE_IMAGE))
        // 描画モード・ページの配色・文字コードは、ページの中から安定して見分けられないので値で確かめる
        // （見える結果の試験は PerTabSettingsAfterPreferencesTest）。
        fixture.applyRenderingMode(toggled, tabRendering)
        fixture.ui {
            fixture.tab(toggled).mWebView.webSettings.webTheme = tabTheme
            fixture.tab(toggled).mWebView.webSettings.defaultTextEncodingName = tabEncoding
        }
        fixture.reapplyPreferences()

        fixture.ui {
            val kept = fixture.tab(toggled).mWebView.webSettings
            val untouched = fixture.tab(other).mWebView.webSettings
            assertEquals("切り替えたスクリプトの状態が戻りました", !javaScript, kept.javaScriptEnabled)
            assertEquals("切り替えた画像の状態が戻りました", !images, kept.loadsImagesAutomatically)
            assertEquals("タブの描画モードが戻りました", tabRendering, fixture.tab(toggled).mWebView.renderingMode)
            assertEquals("タブのページの配色が戻りました", tabTheme, kept.webTheme)
            assertEquals("タブの文字コードが戻りました", tabEncoding, kept.defaultTextEncodingName)
            assertEquals("切り替えていないタブのスクリプトが変わりました", javaScript, untouched.javaScriptEnabled)
            assertEquals("切り替えていないタブの画像が変わりました", images, untouched.loadsImagesAutomatically)
            assertEquals("切り替えていないタブの描画モードが変わりました", rendering, fixture.tab(other).mWebView.renderingMode)
            assertEquals("切り替えていないタブのページの配色が変わりました", theme, untouched.webTheme)
            assertEquals("切り替えていないタブの文字コードが変わりました", encoding, untouched.defaultTextEncodingName)
        }
    }
}
