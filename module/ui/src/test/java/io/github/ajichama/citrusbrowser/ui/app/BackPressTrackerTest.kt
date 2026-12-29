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

package io.github.ajichama.citrusbrowser.ui.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackPressTrackerTest {
    private var timer = false
    private val held = HeldBackKey()
    private val tracker = BackPressTracker(held) { timer = it }

    @Test
    fun shortPressGoesBackOnceByCallbackOrKey() {
        tracker.press(true)
        assertTrue(tracker.releaseByCallback())
        tracker.press(true)
        assertTrue(tracker.releaseByKey(canceled = false))
        assertFalse(timer)
    }

    @Test
    fun longPressDoesNotGoBackButTheNextPressDoes() {
        tracker.press(true)
        tracker.onLongPress()
        assertFalse(tracker.releaseByCallback())
        tracker.press(true)
        tracker.onLongPress()
        assertFalse(tracker.releaseByKey(canceled = false))
        tracker.press(true)
        assertTrue(tracker.releaseByCallback())
    }

    @Test
    fun timerRunsOnlyWithALongPressAction() {
        tracker.press(false)
        assertFalse(timer)
        assertTrue(tracker.releaseByKey(canceled = false))
        tracker.press(true)
        assertTrue(timer)
    }

    /** Android 16 のキー: 通知の始まり → 押すキー → 通知の決定 → 取り消し済みの離すキー。 */
    @Test
    fun callbackAndCanceledKeyTogetherGoBackOnce() {
        for (long in listOf(false, true)) {
            tracker.press(true)
            tracker.press(true)
            if (long) tracker.onLongPress()
            assertEquals(!long, tracker.releaseByCallback())
            assertFalse(tracker.releaseByKey(canceled = true))
        }
    }

    /** 長押しで開いた別の画面には、離すキーだけが届く。 */
    @Test
    fun keyPressedOnAnotherScreenDoesNotGoBack() {
        assertFalse(tracker.releaseByKey(canceled = false))
    }

    /**
     * 長押しの操作で画面が切り替わると、前の画面には取り消しが、次の画面には離したことだけが届く。
     * Android 14・15・17 では通知だけ、16 では通知と取り消し済みのキー、12 以前ではキーだけが届く。
     */
    @Test
    fun releaseAfterLongPressOnPreviousScreenDoesNotGoBack() {
        val next = BackPressTracker(held) {}
        val cancels = listOf<() -> Unit>({ tracker.cancel() }, { tracker.releaseByKey(canceled = true) }, {})
        for (cancelPrevious in cancels) {
            tracker.press(true)
            tracker.onLongPress()
            cancelPrevious()
            assertFalse(next.releaseByCallback())
            assertFalse(next.releaseByKey(canceled = true))
            assertTrue("次の「戻る」", next.releaseByCallback())

            tracker.press(true)
            tracker.onLongPress()
            cancelPrevious()
            assertFalse(next.releaseByKey(canceled = false))
            assertTrue("次の「戻る」", next.releaseByCallback())
        }
    }

    /** 離したことがアプリに届かなくても、次に押し始めた「戻る」とジェスチャーは無視しない。 */
    @Test
    fun newPressOrGestureGoesBackAfterLostRelease() {
        val next = BackPressTracker(held) {}
        tracker.press(true)
        tracker.onLongPress()
        next.press(true)
        assertTrue(next.releaseByCallback())
        tracker.press(true)
        tracker.onLongPress()
        next.gesture()
        assertTrue(next.releaseByCallback())
    }

    /** 端からのジェスチャーは、押し始めを数えない。取り消しの後にも前の長押しを残さない。 */
    @Test
    fun gestureGoesBackEvenAfterACanceledLongPress() {
        tracker.press(true)
        tracker.onLongPress()
        tracker.cancel()
        tracker.gesture()
        assertTrue(tracker.releaseByCallback())
    }
}
