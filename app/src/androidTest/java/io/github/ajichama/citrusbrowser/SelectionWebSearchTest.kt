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

import android.app.SearchManager
import android.content.Intent
import android.provider.Browser
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.FileInputStream

/**
 * ページの文字を選んだときのメニューで、WebView のもとの「ウェブ検索」を押すと、アプリの選択の画面を出さずに
 * このアプリの新しいタブで検索することを確かめる（#54）。WebView がメニューを作り直すと、この項目に戻りうる。
 * WebView がこの項目で出す依頼と同じものを、ブラウザの画面から出して確かめる。
 */
@RunWith(AndroidJUnit4::class)
class SelectionWebSearchTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test(timeout = 60_000)
    fun webSearchOfTheWebViewSearchesInThisApp() = withEngineNavigationFixture { fixture ->
        val saved = AppPrefs.search_url.get()
        try {
            val id = fixture.newTab()
            fixture.load(id, fixture.server.page("selection"))
            // 保存はしない（プロセスの中の値だけを変える）。接続できないポートなので、外へは送らない。
            AppPrefs.search_url.set("http://127.0.0.1:9/search?q=%s")
            val before = fixture.onActivity { fixture.ids() }
            fixture.onActivity {
                it.startActivity(Intent(Intent.ACTION_WEB_SEARCH)
                    .putExtra(SearchManager.QUERY, "citrus")
                    .putExtra(Browser.EXTRA_APPLICATION_ID, it.packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            Thread.sleep(1_500)
            val added = fixture.adoptNewTabs(before)
            val focused = fixture.onActivity { it.hasWindowFocus() }
            if (!focused) instrumentation.uiAutomation.executeShellCommand("input keyevent KEYCODE_BACK")
                .use { fd -> FileInputStream(fd.fileDescriptor).readBytes() }
            assertTrue("アプリの選択の画面が出ています", focused)
            assertEquals("検索の新しいタブが開いていません", 1, added.size)
            fixture.await("選んだ文字での検索") {
                fixture.onActivity { fixture.tab(added.single()).mWebView.url.orEmpty().startsWith("http://127.0.0.1:9/search?q=citrus") }
            }
        } finally {
            AppPrefs.search_url.set(saved)
        }
    }
}
