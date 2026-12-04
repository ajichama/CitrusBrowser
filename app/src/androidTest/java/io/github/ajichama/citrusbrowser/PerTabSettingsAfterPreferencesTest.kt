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

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.ajichama.citrusbrowser.legacy.action.SingleAction
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * タブごとに操作で変えた設定が、設定の画面から戻った後も保たれることを、ページに見える結果で確かめる（#59）。
 * 画像は通信と表示、PC 版の表示は送られた User-Agent、文字の大きさは文字の高さで見る。
 * 文字コードは、WebView が宣言のない文書の文字コードを自動で判定し、設定の値は手がかりにしかならず
 * ページに見える差を安定して作れないため、描画モード・配色と同じく BrowserTabSmokeTest で値を確かめる。
 */
@RunWith(AndroidJUnit4::class)
class PerTabSettingsAfterPreferencesTest {
    @Test(timeout = 90_000)
    fun imageOffTabDoesNotLoadImagesAfterSettings() = withEngineNavigationFixture { fixture ->
        assertTrue("この試験は全体の設定で画像を読み込む状態で行う", fixture.ui { !AppPrefs.block_web_images.get() })
        val id = fixture.newTab()
        val page = fixture.server.page("image_off", image = true)
        fixture.load(id, page)
        fixture.await("最初の読み込みで画像を要求") { fixture.server.imageRequests(page) >= 1 }

        // 画像をオフにすると読み込み直す。オフの後の読み込みでは画像を要求しない。
        fixture.run(id, SingleAction.makeInstance(SingleAction.TOGGLE_IMAGE))
        fixture.awaitPage(id, page, 2)
        Thread.sleep(500)
        val before = fixture.server.imageRequests(page)
        assertEquals("画像をオフにした後の表示で画像が出ています", 0, imageWidth(fixture, id))

        // 報告の手順どおり、設定の画面を実際に開いて戻る。
        fixture.openSettingsAndReturn()
        Thread.sleep(1_500)
        assertEquals("設定から戻ると、画像をオフにしたタブで画像を要求しました", before, fixture.server.imageRequests(page))
        assertEquals("設定から戻ると、画像をオフにしたタブで画像が表示されました", 0, imageWidth(fixture, id))
    }

    @Test(timeout = 90_000)
    fun desktopSiteTabKeepsUserAgentAfterSettings() = withEngineNavigationFixture { fixture ->
        val id = fixture.newTab()
        val page = fixture.server.page("desktop_ua")
        fixture.load(id, page)
        val mobile = fixture.server.lastUserAgent(page)
        assertNotNull("User-Agent を記録できません", mobile)

        fixture.run(id, SingleAction.makeInstance(SingleAction.TOGGLE_DESKTOP_SITE))
        fixture.awaitPage(id, page, 2)
        val desktop = fixture.server.lastUserAgent(page)
        assertNotEquals("PC 版の表示に切り替わっていません", mobile, desktop)

        fixture.reapplyPreferences()
        fixture.reloadAndAwaitOneRequest(id, page, SingleAction.WEB_RELOAD)
        assertEquals("設定から戻ると、PC 版の表示の User-Agent が元に戻りました", desktop, fixture.server.lastUserAgent(page))
    }

    @Test(timeout = 90_000)
    fun textZoomOfTabIsKeptAfterSettings() = withEngineNavigationFixture { fixture ->
        val id = fixture.newTab()
        val page = fixture.server.page("text_zoom")
        fixture.load(id, page)
        val base = textHeight(fixture, id)
        val global = fixture.ui { AppPrefs.text_size.get() }
        val zoom = if (global >= 200) 100 else (global * 2).coerceAtMost(300)

        // 操作（TEXTSIZE_SETTING）の OK と同じく、そのタブの文字の大きさだけを変える。
        fixture.ui { fixture.tab(id).mWebView.webSettings.textZoom = zoom }
        fixture.await("文字の大きさがページに反映") { textHeight(fixture, id) != base }
        val zoomed = textHeight(fixture, id)

        fixture.reapplyPreferences()
        Thread.sleep(1_000)
        assertEquals("設定から戻ると、タブの文字の大きさが全体の設定に戻りました", zoomed, textHeight(fixture, id), 0.5)
    }

    private fun imageWidth(fixture: WebViewEngineNavigationFixture, id: Long): Int =
        fixture.eval(id, "document.getElementById('fixtureImage').naturalWidth").toDouble().toInt()

    private fun textHeight(fixture: WebViewEngineNavigationFixture, id: Long): Double =
        fixture.eval(id, "document.getElementById('fixtureText').getBoundingClientRect().height").toDouble()

}
