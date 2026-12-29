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
    private val tracker = BackPressTracker { timer = it }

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

    /** 端からのジェスチャーは、押し始めを数えない。取り消しの後にも前の長押しを残さない。 */
    @Test
    fun gestureGoesBackEvenAfterACanceledLongPress() {
        tracker.press(true)
        tracker.onLongPress()
        tracker.cancel()
        assertTrue(tracker.releaseByCallback())
    }
}
