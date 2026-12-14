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

package io.github.ajichama.citrusbrowser.adblock.repository.original

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.adblock.filter.fastmatch.AdBlockDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Scanner

/**
 * 初めから許可リストに入れていた項目を、一度だけ無効にする処理（[AdBlockManager.disableShippedAllowItems]）。
 * 本物の DB の代わりに、同じ表を作ったメモリの上の DB で確かめる。
 */
@RunWith(AndroidJUnit4::class)
class ShippedAllowItemsTest {

    @Test
    fun disablesTheShippedItemsOnceAndKeepsTheUsersOwnItems() = withDatabase { db ->
        // 1.1.0 までの状態: 初めの6項目が有効（利用者が無効にしたものもある）、利用者が足した項目もある。
        AdBlockManager.SHIPPED_ALLOW_ITEMS.forEach { insert(db, it, enabled = it != "c facebook") }
        insert(db, "example.com/own", enabled = true)
        insert(db, "example.org/off", enabled = false)
        setListTime(db, 1L)

        assertTrue(AdBlockManager.disableShippedAllowItems(db))
        AdBlockManager.SHIPPED_ALLOW_ITEMS.forEach { assertEquals("$it が無効になっていません", false, enabledOf(db, it)) }
        assertEquals(true, enabledOf(db, "example.com/own"))
        assertEquals(false, enabledOf(db, "example.org/off"))
        assertTrue("フィルタを読み直す時刻が進んでいません", listTime(db) > 1L)

        // 利用者が有効に戻した項目は、次からは変えない。
        setEnabled(db, ".css", true)
        setListTime(db, 2L)
        assertFalse(AdBlockManager.disableShippedAllowItems(db))
        assertEquals(true, enabledOf(db, ".css"))
        assertEquals(2L, listTime(db))
    }

    @Test
    fun marksAsDoneEvenWhenNothingToDisable() = withDatabase { db ->
        setListTime(db, 1L)
        assertFalse(AdBlockManager.disableShippedAllowItems(db))
        // 後から初めの項目が有効で入っても（例: 利用者が手で足した）、もう変えない。
        insert(db, "google-analytics.com", enabled = true)
        assertFalse(AdBlockManager.disableShippedAllowItems(db))
        assertEquals(true, enabledOf(db, "google-analytics.com"))
        assertEquals(1L, listTime(db))
    }

    /** 無効にする項目の一覧が、初めに入れる一覧（assets/adblock/whitelist.txt）とずれていない。 */
    @Test
    fun shippedItemsMatchThePackagedList() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val packaged = context.assets.open("adblock/whitelist.txt").use { AdBlockDecoder.decode(Scanner(it), false) }.map { it.match }
        assertEquals(AdBlockManager.SHIPPED_ALLOW_ITEMS, packaged)
    }

    private fun withDatabase(test: (SQLiteDatabase) -> Unit) {
        val db = SQLiteDatabase.create(null)
        try {
            AdBlockManager.createTables(db)
            test(db)
        } finally {
            db.close()
        }
    }

    private fun insert(db: SQLiteDatabase, match: String, enabled: Boolean) {
        db.insert(AdBlockManager.ALLOW_TABLE_NAME, null, ContentValues().apply {
            put("match", match)
            put("enable", if (enabled) 1 else 0)
        })
    }

    private fun setEnabled(db: SQLiteDatabase, match: String, enabled: Boolean) {
        db.update(AdBlockManager.ALLOW_TABLE_NAME, ContentValues().apply { put("enable", if (enabled) 1 else 0) },
            "match = ?", arrayOf(match))
    }

    private fun enabledOf(db: SQLiteDatabase, match: String): Boolean? =
        db.query(AdBlockManager.ALLOW_TABLE_NAME, arrayOf("enable"), "match = ?", arrayOf(match), null, null, null).use {
            if (it.moveToFirst()) it.getInt(0) != 0 else null
        }

    private fun setListTime(db: SQLiteDatabase, time: Long) {
        db.update("info", ContentValues().apply { put("time", time) }, "name = ?", arrayOf(AdBlockManager.ALLOW_TABLE_NAME))
    }

    private fun listTime(db: SQLiteDatabase): Long =
        db.query("info", arrayOf("time"), "name = ?", arrayOf(AdBlockManager.ALLOW_TABLE_NAME), null, null, null).use {
            it.moveToFirst()
            it.getLong(0)
        }
}
