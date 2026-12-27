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

package io.github.ajichama.citrusbrowser

import android.net.Uri
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.adblock.AdBlockController
import io.github.ajichama.citrusbrowser.adblock.repository.abp.AbpDatabase
import io.github.ajichama.citrusbrowser.adblock.repository.original.AdBlock
import io.github.ajichama.citrusbrowser.adblock.repository.original.AdBlockManager
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * フィルタの読み直しを続けて頼んだとき、どの順に動き出しても、読み終わるまで古い一覧で判定しない。
 * 除外ページを足した直後と外した直後に、ページの通信と同じ口（[AdBlockController.isWhitePage]）で判定する。
 */
@RunWith(AndroidJUnit4::class)
class AdBlockReloadOrderTest {
    @Test(timeout = 120_000)
    fun pagesAreNeverJudgedWithTheListBeforeTheChange() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val database = Room.inMemoryDatabaseBuilder(context, AbpDatabase::class.java).build()
        val pages = AdBlockManager.getProvider(context, AdBlockManager.TYPE_ALLOW_PAGE_TABLE)
        val page = AdBlock("http://reload-order.example/page")
        fun remove() = pages.allItems.filter { it.match == page.match }.forEach { pages.delete(it.id) }
        try {
            val controller = AdBlockController(context, database.abpDao())
            var early = 0
            var settled = 0
            repeat(ROUNDS) { round ->
                val excluded = round % 2 == 0
                // 前の変更の読み直しが動き出す前に、次の変更の読み直しを頼む。
                controller.update()
                if (excluded) pages.update(AdBlock(page.match)) else remove()
                controller.update()
                if (controller.isWhitePage(Uri.parse(page.match)) != excluded) early++
                Thread.sleep(20)
                if (controller.isWhitePage(Uri.parse(page.match)) != excluded) settled++
            }
            assertEquals("変更の前の一覧で判定した回数（直後・少し後）", "0・0", "$early・$settled")
        } finally {
            remove()
            AdBlockController.release()
            database.close()
        }
    }

    private companion object {
        const val ROUNDS = 400
    }
}
