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

package io.github.ajichama.citrusbrowser.browser

import android.content.Intent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplayedIntentTest {
    private val newTask = Intent.FLAG_ACTIVITY_NEW_TASK
    private val clearTask = newTask or Intent.FLAG_ACTIVITY_CLEAR_TASK

    @Test
    fun intentSentAgainAfterUpdateIsReplayed() = assertTrue(isReplayedIntent(clearTask, hasExtras = false))

    @Test
    fun linkIsNotReplayed() {
        assertFalse(isReplayedIntent(newTask, hasExtras = true))
        // ほかのアプリが extras を付けずに直接開いたとき。
        assertFalse(isReplayedIntent(newTask, hasExtras = false))
    }

    @Test
    fun newTabShortcutIsNotReplayed() {
        // ショートカットはランチャーが CLEAR_TASK を付けて開く。
        assertFalse(isReplayedIntent(clearTask or Intent.FLAG_ACTIVITY_TASK_ON_HOME, hasExtras = true))
    }
}
