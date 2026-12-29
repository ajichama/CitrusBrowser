package io.github.ajichama.citrusbrowser

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.ajichama.citrusbrowser.legacy.action.SingleAction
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

    private fun show(fixture: WebViewEngineNavigationFixture, id: Long) {
        fixture.onActivity { it.setCurrentTab(it.indexOf(id)) }
    }
}
