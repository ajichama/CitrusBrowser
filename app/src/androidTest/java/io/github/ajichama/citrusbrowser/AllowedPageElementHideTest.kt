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

import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkInfo
import io.github.ajichama.citrusbrowser.adblock.repository.original.AdBlock
import io.github.ajichama.citrusbrowser.adblock.repository.original.AdBlockManager
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 広告ブロックで除外したページでは、要素の非表示（ページの一部を隠す規則）も当てないことを確かめる（#103）。
 * 通信の遮断と scriptlet は除外したページで止まるので、要素の非表示もそろえる。
 * 端末の中のサーバーから、隠す規則を含む購読と、その規則に当たる要素を置いたページを返す。
 * 除外していないときに隠れること（規則がページに効いていること）を先に確かめてから、除外に足して読み直す。
 */
@RunWith(AndroidJUnit4::class)
class AllowedPageElementHideTest {
    @Test(timeout = 180_000)
    fun elementHideIsNotAppliedOnAllowedPage() = runBlocking {
        // 保存はしない（プロセスの中の値だけを変え、最後に戻す）。
        val savedAdBlock = AppPrefs.ad_block.get()
        val savedElementHide = AppPrefs.isAbpUseElementHide.get()
        AppPrefs.ad_block.set(true)
        AppPrefs.isAbpUseElementHide.set(true)
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val allowPages = AdBlockManager.getProvider(app, AdBlockManager.TYPE_ALLOW_PAGE_TABLE)
        var pageUrl: String? = null
        try {
            withHttpSubscription(extraRules = "127.0.0.1##.citrus-hide\n") { subscription ->
                assertEquals(WorkInfo.State.SUCCEEDED, subscription.awaitFinished(subscription.enqueueManual()).state)
                val server = subscription.server
                pageUrl = server.pageUrl
                withEngineNavigationFixture { fixture ->
                    // 設定の画面から戻ったときと同じく当て直し、足した購読を読み直させる。
                    fixture.reapplyPreferences()
                    fixture.onActivity { it.onAdBlockListUpdate() }
                    val id = fixture.newTab()

                    // 除外していないページでは、規則が効いて隠れる（読み込みが購読の読み直しより先なら、読み直してもう一度）。
                    var hidden = false
                    repeat(3) {
                        if (!hidden) {
                            open(fixture, server, id)
                            hidden = awaitDisplay(fixture, id) == "none"
                        }
                    }
                    assertEquals("除外していないページで、隠す規則が効いていません（テストの前提）", true, hidden)

                    // ブラウザの画面から除外ページを足したときと同じく、規則を足して読み直させる。
                    allowPages.update(AdBlock(server.pageUrl))
                    fixture.onActivity { it.onAdBlockListUpdate() }
                    open(fixture, server, id)
                    assertNotEquals("除外したページで、要素が隠されています", "none", awaitDisplay(fixture, id))
                }
            }
        } finally {
            AppPrefs.ad_block.set(savedAdBlock)
            AppPrefs.isAbpUseElementHide.set(savedElementHide)
            pageUrl?.let { url -> allowPages.allItems.filter { it.match == url }.forEach { allowPages.delete(it.id) } }
        }
    }

    /** ページを読み込み、サーバーが要求を受けて読み込みが終わるまで待つ。 */
    private fun open(fixture: WebViewEngineNavigationFixture, server: LoopbackFilterServer, id: Long) {
        val before = server.pageRequests()
        fixture.onActivity { it.loadUrl(fixture.tab(id), server.pageUrl, false) }
        fixture.await("ページの読み込み", timeout = 30_000) {
            server.pageRequests() > before && fixture.ui { !fixture.tab(id).isInPageLoad }
        }
    }

    /**
     * 読み込みの後に当てる処理が届くまで少し待ってから、要素の display を返す。
     * 隠れるなら待ちの間に "none" になり、隠れないなら待ちの終わりの値を返す。
     */
    private fun awaitDisplay(fixture: WebViewEngineNavigationFixture, id: Long): String {
        val end = SystemClock.elapsedRealtime() + DISPLAY_WAIT_MS
        var display: String
        do {
            display = fixture.eval(id, "getComputedStyle(document.getElementById('target')).display").trim('"')
            if (display == "none") return display
            Thread.sleep(200)
        } while (SystemClock.elapsedRealtime() < end)
        return display
    }

    private companion object {
        const val DISPLAY_WAIT_MS = 3_000L
    }
}
