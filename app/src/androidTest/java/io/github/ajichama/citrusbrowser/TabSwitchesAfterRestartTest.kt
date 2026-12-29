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
import io.github.ajichama.citrusbrowser.legacy.pattern.action.WebSettingPatternAction
import io.github.ajichama.citrusbrowser.legacy.pattern.action.WebSettingResetAction
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 操作で切り替えたタブごとのスクリプト・画像のオフが、ブラウザを起動し直した後も続くことを、
 * 開き直したページが送る要求で確かめる（#69）。
 */
@RunWith(AndroidJUnit4::class)
class TabSwitchesAfterRestartTest {
    @Test(timeout = 120_000)
    fun imageOffIsKeptOnlyInThatTab() = withEngineNavigationFixture { fixture ->
        assertTrue("この試験は全体の設定で画像を読み込む状態で行う", fixture.ui { !AppPrefs.block_web_images.get() })
        val off = fixture.newTab()
        val offPage = fixture.server.page("image_off", image = true)
        fixture.load(off, offPage)
        val plain = fixture.newTab()
        val plainPage = fixture.server.page("image_on", image = true)
        fixture.load(plain, plainPage)
        fixture.await("最初の読み込みで画像を要求") {
            fixture.server.imageRequests(offPage) >= 1 && fixture.server.imageRequests(plainPage) >= 1
        }
        fixture.run(off, SingleAction.makeInstance(SingleAction.TOGGLE_IMAGE))
        fixture.awaitPage(off, offPage, 2)
        Thread.sleep(500)
        val offImages = fixture.server.imageRequests(offPage)
        val plainImages = fixture.server.imageRequests(plainPage)

        fixture.recreate()
        show(fixture, off)
        fixture.await("画像をオフにしたタブの読み直し") { fixture.server.requests(offPage) >= 3 }
        show(fixture, plain)
        fixture.await("切り替えていないタブで画像を要求") { fixture.server.imageRequests(plainPage) > plainImages }
        Thread.sleep(500)
        assertEquals("起動し直すと、画像をオフにしたタブで画像を要求しました", offImages, fixture.server.imageRequests(offPage))
    }

    @Test(timeout = 120_000)
    fun scriptOffIsKept() = withEngineNavigationFixture { fixture ->
        assertTrue("この試験は全体の設定でスクリプトを動かす状態で行う", fixture.ui { AppPrefs.javascript.get() })
        val id = fixture.newTab()
        val page = fixture.server.page("script_off", image = true)
        fixture.load(id, page)
        fixture.await("最初の読み込みで画像を要求") { fixture.server.imageRequests(page) >= 1 }
        val images = fixture.server.imageRequests(page)
        fixture.run(id, SingleAction.makeInstance(SingleAction.TOGGLE_JS))
        fixture.await("スクリプトをオフにしたタブの読み直し") { fixture.server.imageRequests(page) > images }
        Thread.sleep(500)
        val scripts = fixture.server.requests(page)
        assertEquals("スクリプトをオフにした後の読み込みで、スクリプトを要求しました", 1, scripts)
        val before = fixture.server.imageRequests(page)

        fixture.recreate()
        show(fixture, id)
        // スクリプトは動かないので、ページを読み直したことは画像の要求で確かめる。
        fixture.await("起動し直した後の読み直し") { fixture.server.imageRequests(page) > before }
        Thread.sleep(500)
        assertEquals("起動し直すと、スクリプトをオフにしたタブでスクリプトを要求しました", scripts, fixture.server.requests(page))

        // もう一度切り替えてオンに戻すと、起動し直した後もオンのままになる。
        fixture.run(id, SingleAction.makeInstance(SingleAction.TOGGLE_JS))
        fixture.await("オンに戻した後の読み直し") { fixture.server.requests(page) > scripts }
        val enabled = fixture.server.requests(page)
        fixture.recreate()
        show(fixture, id)
        fixture.await("オンに戻したタブで、起動し直した後もスクリプトを要求") { fixture.server.requests(page) > enabled }
    }

    /** サイトごとの設定が画像を決めていなければ、そのページで切り替えた値も、ほかのページと起動し直した後に続く。 */
    @Test(timeout = 120_000)
    fun switchOnPageWithSiteSettingIsKept() = withEngineNavigationFixture { fixture ->
        val (id, next) = switchImageUnderSiteSetting(fixture, image = WebSettingPatternAction.UNDEFINED)
        assertEquals("ほかのページへ移ると、画像をオフにしたタブで画像を要求しました", 0, fixture.server.imageRequests(next))
        fixture.recreate()
        show(fixture, id)
        fixture.await("起動し直した後の読み直し") { fixture.server.requests(next) >= 2 }
        Thread.sleep(500)
        assertEquals("起動し直すと、画像をオフにしたタブで画像を要求しました", 0, fixture.server.imageRequests(next))
    }

    /** サイトごとの設定が画像を決めているページでの切り替えは、ほかのページへ持ち越さない。 */
    @Test(timeout = 120_000)
    fun switchOfItemDecidedBySiteSettingStaysThere() = withEngineNavigationFixture { fixture ->
        val (_, next) = switchImageUnderSiteSetting(fixture, image = WebSettingPatternAction.ENABLE)
        fixture.await("ほかのページで画像を要求") { fixture.server.imageRequests(next) >= 1 }
    }

    /** サイトごとの設定が当たったページで画像をオフにし、設定の当たらないページへ移る。 */
    private fun switchImageUnderSiteSetting(fixture: WebViewEngineNavigationFixture, image: Int): Pair<Long, EngineNavigationServer.Page> {
        assertTrue("この試験は全体の設定で画像を読み込む状態で行う", fixture.ui { !AppPrefs.block_web_images.get() })
        val id = fixture.newTab()
        val page = fixture.server.page("site_setting", image = true)
        fixture.load(id, page)
        fixture.ui {
            // 登録済みのサイトごとの設定は変えず、当たったときと同じ状態だけを作る。
            val tab = fixture.tab(id)
            tab.resetAction = WebSettingResetAction(tab).apply {
                patternAction = WebSettingPatternAction(null, WebSettingPatternAction.UNDEFINED, WebSettingPatternAction.UNDEFINED,
                    image, WebSettingPatternAction.UNDEFINED, WebSettingPatternAction.UNDEFINED, -1, -1)
            }
        }
        fixture.run(id, SingleAction.makeInstance(SingleAction.TOGGLE_IMAGE))
        val next = fixture.server.page("next_page", image = true)
        fixture.load(id, next)
        Thread.sleep(500)
        // 設定が外れるのは移る途中なので、外れた後の読み込みで確かめる。
        val after = fixture.server.page("after_page", image = true)
        fixture.load(id, after)
        Thread.sleep(500)
        return id to after
    }

    /** まだ開き直していないタブも、全体の設定が同じ値になったら、その後は全体の設定に従う（開いているタブと同じ）。 */
    @Test(timeout = 120_000)
    fun waitingTabFollowsGlobalSettingOnceEqual() = withEngineNavigationFixture { fixture ->
        assertTrue("この試験は全体の設定で画像を読み込む状態で行う", fixture.ui { !AppPrefs.block_web_images.get() })
        val off = fixture.newTab()
        val page = fixture.server.page("waiting", image = true)
        fixture.load(off, page)
        fixture.run(off, SingleAction.makeInstance(SingleAction.TOGGLE_IMAGE))
        fixture.awaitPage(off, page, 2)
        Thread.sleep(500)
        val before = fixture.server.imageRequests(page)
        val other = fixture.newTab()
        show(fixture, other)
        fixture.recreate()
        try {
            // 保存はせず、プロセスの中の値だけを変える。
            fixture.ui { AppPrefs.block_web_images.set(true) }
            fixture.reapplyPreferences()
        } finally {
            fixture.ui { AppPrefs.block_web_images.set(false) }
            fixture.reapplyPreferences()
        }
        show(fixture, off)
        fixture.await("全体の設定に従って画像を要求") { fixture.server.imageRequests(page) > before }
    }

    private fun show(fixture: WebViewEngineNavigationFixture, id: Long) {
        fixture.onActivity { it.setCurrentTab(it.indexOf(id)) }
    }
}
