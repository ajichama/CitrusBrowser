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
import org.junit.Assert.assertEquals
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
    fun previousScreensAreReleasedAfterRecreate() {
        val previous = mutableListOf<WeakReference<BrowserActivity>>()
        withEngineNavigationFixture { fixture ->
            repeat(RECREATE_COUNT) {
                previous += fixture.onActivity { WeakReference(it) }
                fixture.recreate()
            }
        }
        val retained = awaitReleased(previous)
        val usedMb = Runtime.getRuntime().let { (it.totalMemory() - it.freeMemory()) / (1024 * 1024) }
        assertEquals(
            "画面を${RECREATE_COUNT}回作り直した後、前の画面のうち${retained}個がメモリに残っています（使用中の Java のメモリ ${usedMb}MB）",
            0, retained,
        )
    }

    /** GC を促しながら、前の画面がすべて解放されるまで待つ。残った数を返す。 */
    private fun awaitReleased(refs: List<WeakReference<BrowserActivity>>): Int {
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

    private companion object {
        const val RECREATE_COUNT = 3
        const val RELEASE_TIMEOUT_MS = 15_000L
    }
}
