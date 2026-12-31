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
import io.github.ajichama.citrusbrowser.browser.BrowserActivity
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.lang.ref.WeakReference

/**
 * ブラウザの画面を作り直した後、前の画面がメモリから解放されることを確かめる（#93）。
 * 作り直しはダークモードの切り替え・文字の大きさや言語の変更で起こる。前の画面がページ（WebView）ごと残ると、
 * 作り直すたびにメモリが増え、広告ブロックが有効なときはフィルタの読み込み結果も一緒に残って、やがてメモリ不足で落ちる。
 * 前の画面を弱い参照で持ち、GC を促しても参照が消えなければ、どこかが強くつかんでいる（漏れ）とみなす。
 */
@RunWith(AndroidJUnit4::class)
class ActivityLeakAfterRecreateTest {
    @Test(timeout = 180_000)
    fun previousScreensAreReleasedAfterRecreate() = assertPreviousScreensAreReleased()

    /** ファストバックが入のときは、タブが複数の WebView を持つ。復元で使わなくなったものも破棄する（#226）。 */
    @Test(timeout = 180_000)
    fun previousScreensAreReleasedWithUnlimitedFastBack() = withFastBack(true, 0) { assertPreviousScreensAreReleased(::openFastBackTab) }

    @Test(timeout = 180_000)
    fun previousScreensAreReleasedWithLimitedFastBack() = withFastBack(true, 5) { assertPreviousScreensAreReleased(::openFastBackTab) }

    /**
     * 作り直しで戻すタブの種類は、保存した状態で決まる。設定を変えただけでは前からあるタブは変わらないので、
     * ファストバックのタブを新しく開き、WebView を2つ持たせる。作り直した後も同じ種類かを確かめる処理を返す。
     */
    private fun openFastBackTab(fixture: WebViewEngineNavigationFixture): () -> Unit {
        val id = fixture.newTab()
        fixture.onActivity { it.setCurrentTab(it.indexOf(id)) }
        fixture.load(id, fixture.server.page("first"))
        fixture.load(id, fixture.server.page("second"))
        return {
            fixture.ui {
                val web = fixture.tab(id).mWebView
                assertNotSame("ファストバックのタブではありません", web.view, web.webView)
                assertTrue("前のページが残っていません", web.canGoBack())
            }
        }
    }

    private fun assertPreviousScreensAreReleased(prepare: (WebViewEngineNavigationFixture) -> () -> Unit = { {} }) {
        val previous = mutableListOf<WeakReference<BrowserActivity>>()
        withEngineNavigationFixture { fixture ->
            val verify = prepare(fixture)
            verify()
            repeat(RECREATE_COUNT) {
                previous += fixture.onActivity { WeakReference(it) }
                fixture.recreate()
                verify()
            }
        }
        val retained = countRetained(previous)
        val usedMb = Runtime.getRuntime().let { (it.totalMemory() - it.freeMemory()) / (1024 * 1024) }
        assertEquals(
            "画面を${RECREATE_COUNT}回作り直した後、前の画面のうち${retained}個がメモリに残っています（使用中の Java のメモリ ${usedMb}MB）",
            0, retained,
        )
    }

    private companion object {
        const val RECREATE_COUNT = 3
    }
}

private const val RELEASE_TIMEOUT_MS = 15_000L

/** GC を促しながら、参照先がすべて解放されるまで待つ。残った数を返す。 */
internal fun countRetained(refs: List<WeakReference<*>>): Int {
    val deadline = SystemClock.elapsedRealtime() + RELEASE_TIMEOUT_MS
    while (true) {
        Runtime.getRuntime().gc()
        System.runFinalization()
        val retained = refs.count { it.get() != null }
        if (retained == 0 || SystemClock.elapsedRealtime() > deadline) return retained
        // 破棄の後片付け（main の後回しの処理・WebView の破棄）が進む時間を与える。
        SystemClock.sleep(500)
    }
}

/** ファストバックの設定を変えて試す。設定は保存せず、プロセスの中の値だけを変えて最後に戻す。 */
internal fun withFastBack(enabled: Boolean, cacheSize: Int, test: () -> Unit) {
    val savedEnabled = AppPrefs.fast_back.get()
    val savedSize = AppPrefs.fast_back_cache_size.get()
    try {
        AppPrefs.fast_back.set(enabled)
        AppPrefs.fast_back_cache_size.set(cacheSize)
        test()
    } finally {
        AppPrefs.fast_back.set(savedEnabled)
        AppPrefs.fast_back_cache_size.set(savedSize)
    }
}
