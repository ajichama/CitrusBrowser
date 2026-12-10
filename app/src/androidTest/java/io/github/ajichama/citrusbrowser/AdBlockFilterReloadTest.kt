package io.github.ajichama.citrusbrowser

import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkInfo
import io.github.ajichama.citrusbrowser.adblock.AdBlockController
import io.github.ajichama.citrusbrowser.adblock.repository.original.AdBlock
import io.github.ajichama.citrusbrowser.adblock.repository.original.AdBlockManager
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 広告ブロックのフィルタを、読み込みの入力（購読・除外ページ・要素の非表示の設定）が変わったときだけ読み直すことを確かめる（#96）。
 * 設定の画面から何も変えずに戻る・画面を作り直す、では読み直さずに、規則が効いたままであること。
 * 設定の画面で購読を止めた・除外ページを全部消した、のように入力が変わって戻ったときは、読み直して結果が変わること。
 * 端末の中のサーバーから、隠す規則を含む購読と、その規則に当たる要素を置いたページを返し、要素が隠れるかで見る。
 */
@RunWith(AndroidJUnit4::class)
class AdBlockFilterReloadTest {
    @Test(timeout = 300_000)
    fun filtersAreReloadedOnlyWhenTheirInputsChange() = runBlocking {
        // 保存はしない（プロセスの中の値だけを変え、最後に戻す）。
        val savedAdBlock = AppPrefs.ad_block.get()
        val savedElementHide = AppPrefs.isAbpUseElementHide.get()
        AppPrefs.ad_block.set(true)
        AppPrefs.isAbpUseElementHide.set(true)
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val allowPages = AdBlockManager.getProvider(app, AdBlockManager.TYPE_ALLOW_PAGE_TABLE)
        // 全部消す操作を確かめるので、もとの除外ページを控えて最後に戻す。
        val savedAllowPages = allowPages.allItems.map { AdBlock(it.match).apply { isEnable = it.isEnable } }
        try {
            withHttpSubscription(extraRules = "127.0.0.1##.citrus-hide\n") { subscription ->
                assertEquals(WorkInfo.State.SUCCEEDED, subscription.awaitFinished(subscription.enqueueManual()).state)
                val server = subscription.server
                withEngineNavigationFixture { fixture ->
                    fixture.reapplyPreferences()
                    fixture.onActivity { it.onAdBlockListUpdate() }
                    val id = fixture.newTab()
                    // 読み込みが購読の読み直しより先なら、読み直してもう一度。
                    var hidden = false
                    repeat(3) { if (!hidden) hidden = openAndRead(fixture, server, id) == "none" }
                    assertEquals("隠す規則が効いていません（テストの前提）", true, hidden)

                    // 設定の画面から何も変えずに戻る、画面を作り直す、では読み直さない。
                    val loads = AdBlockController.filterLoadCount
                    repeat(2) { fixture.reapplyPreferences() }
                    fixture.recreate()
                    fixture.reapplyPreferences()
                    assertEquals("読み直しても規則が効いていません", "none", openAndRead(fixture, server, id))
                    Thread.sleep(1_000)
                    assertEquals("設定から何も変えずに戻る・画面の作り直しで、フィルタを読み直しています",
                        loads, AdBlockController.filterLoadCount)

                    // 設定の画面で購読を止めて戻ったら、読み直して効かなくなる。戻せばまた効く。
                    runBlocking { subscription.dao.setEnabled(subscription.entity.entityId, false) }
                    fixture.reapplyPreferences()
                    assertNotEquals("購読を止めて戻っても、規則が効いたままです", "none", openAndRead(fixture, server, id))
                    runBlocking { subscription.dao.setEnabled(subscription.entity.entityId, true) }
                    fixture.reapplyPreferences()
                    assertEquals("購読を戻しても、規則が効いていません", "none", openAndRead(fixture, server, id))

                    // 除外ページに足して戻ると効かなくなり、除外ページを全部消して戻ると、また効く。
                    allowPages.update(AdBlock(server.pageUrl))
                    fixture.reapplyPreferences()
                    assertNotEquals("除外ページに足して戻っても、規則が効いたままです", "none", openAndRead(fixture, server, id))
                    allowPages.deleteAll()
                    fixture.reapplyPreferences()
                    assertEquals("除外ページを全部消して戻っても、規則が効いていません", "none", openAndRead(fixture, server, id))
                }
            }
        } finally {
            AppPrefs.ad_block.set(savedAdBlock)
            AppPrefs.isAbpUseElementHide.set(savedElementHide)
            allowPages.deleteAll()
            if (savedAllowPages.isNotEmpty()) allowPages.addAll(savedAllowPages)
        }
    }

    /**
     * ページを読み込み、サーバーが要求を受けて読み込みが終わるまで待ってから、要素の display を返す。
     * 隠れるなら待ちの間に "none" になり、隠れないなら待ちの終わりの値を返す。
     */
    private fun openAndRead(fixture: WebViewEngineNavigationFixture, server: LoopbackFilterServer, id: Long): String {
        val before = server.pageRequests()
        fixture.onActivity { it.loadUrl(fixture.tab(id), server.pageUrl, false) }
        fixture.await("ページの読み込み", timeout = 30_000) {
            server.pageRequests() > before && fixture.ui { !fixture.tab(id).isInPageLoad }
        }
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
