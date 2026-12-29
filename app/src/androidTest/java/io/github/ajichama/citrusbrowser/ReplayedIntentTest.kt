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

import android.content.pm.ShortcutManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

/** アプリの更新の後にシステムがタスクを開き直しても、前に開いたリンクのタブが増えないこと。 */
@RunWith(AndroidJUnit4::class)
class ReplayedIntentTest {
    @Test(timeout = 60_000)
    fun linkSentAgainAfterUpdateIsNotOpened() = EngineNavigationServer().use { server ->
        val page = server.page("replayed_link")
        withEngineNavigationFixture(replayedUrl = page.url) {
            Thread.sleep(3_000)
            assertEquals("前に開いたリンクをもう一度開きました", 0, server.requests(page))
        }
    }

    /** 同じ待ち方で、本当のリンクなら開くこと（上の試験が、ページを開けないだけで通らないように）。 */
    @Test(timeout = 60_000)
    fun linkIsOpened() = EngineNavigationServer().use { server ->
        val page = server.page("real_link")
        withEngineNavigationFixture(startUrl = page.url) { fixture ->
            fixture.await("リンクのページを要求") { server.requests(page) == 1 }
        }
    }

    /** 「新しいタブ」のショートカットは、送り直された Intent と見分ける印を持つ。 */
    @Test
    fun newTabShortcutHasExtras() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val shortcut = context.getSystemService(ShortcutManager::class.java).manifestShortcuts.single { it.id == "new_tab" }
        assertNotNull("ショートカットの Intent に extras がありません", shortcut.intent?.extras)
    }
}
