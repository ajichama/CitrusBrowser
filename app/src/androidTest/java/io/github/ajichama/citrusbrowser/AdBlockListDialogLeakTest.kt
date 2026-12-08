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

import android.app.AlertDialog
import android.content.DialogInterface
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.adblock.repository.original.AdBlockManager
import io.github.ajichama.citrusbrowser.adblock.ui.original.AddAdBlockDialog
import io.github.ajichama.citrusbrowser.browser.BrowserActivity
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.lang.ref.WeakReference

/**
 * ブラウザの画面から広告ブロックの除外ページを足した後、画面を作り直すと前の画面がメモリから解放されることを確かめる。
 * 広告ブロックを止めているときは、起動時のフィルタの読み込みが無いので、このダイアログが広告ブロックの規則の DB を最初に開く。
 * そのとき DB の部品が画面を持ったまま共有されると、前の画面がページ（WebView）ごと残り続ける。
 * DB の部品はプロセスで1つだけ作られるので、ほかのテストが先に作らないよう、新しいプロセスで単独に動かす。
 */
@RunWith(AndroidJUnit4::class)
class AdBlockListDialogLeakTest {
    @Test(timeout = 180_000)
    fun screenIsReleasedAfterAddingPageFromDialog() {
        val savedAdBlock = AppPrefs.ad_block.get()
        // 保存はしない（プロセスの中の値だけを変え、最後に戻す）。
        AppPrefs.ad_block.set(false)
        val previous = mutableListOf<WeakReference<BrowserActivity>>()
        try {
            withEngineNavigationFixture { fixture ->
                fixture.onActivity { activity ->
                    val dialog = AddAdBlockDialog.addWhitePageListInstance(PAGE_URL)
                    dialog.show(activity.supportFragmentManager, "leak check")
                    activity.supportFragmentManager.executePendingTransactions()
                    (dialog.dialog as AlertDialog).getButton(DialogInterface.BUTTON_POSITIVE).performClick()
                }
                InstrumentationRegistry.getInstrumentation().waitForIdleSync()
                previous += fixture.onActivity { WeakReference(it) }
                fixture.recreate()
            }
        } finally {
            AppPrefs.ad_block.set(savedAdBlock)
            removeAddedPage()
        }
        val retained = awaitReleased(previous)
        assertEquals("除外ページを足した画面が、作り直しの後もメモリに残っています", 0, retained)
    }

    private fun removeAddedPage() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val provider = AdBlockManager.getProvider(app, AdBlockManager.TYPE_ALLOW_PAGE_TABLE)
        provider.allItems.filter { it.match == PAGE_URL }.forEach { provider.delete(it.id) }
    }

    /** GC を促しながら、前の画面がすべて解放されるまで待つ。残った数を返す。 */
    private fun awaitReleased(refs: List<WeakReference<BrowserActivity>>): Int {
        val deadline = SystemClock.elapsedRealtime() + RELEASE_TIMEOUT_MS
        while (true) {
            Runtime.getRuntime().gc()
            System.runFinalization()
            val retained = refs.count { it.get() != null }
            if (retained == 0 || SystemClock.elapsedRealtime() > deadline) return retained
            SystemClock.sleep(500)
        }
    }

    private companion object {
        const val PAGE_URL = "https://leak-check.invalid/"
        const val RELEASE_TIMEOUT_MS = 15_000L
    }
}
