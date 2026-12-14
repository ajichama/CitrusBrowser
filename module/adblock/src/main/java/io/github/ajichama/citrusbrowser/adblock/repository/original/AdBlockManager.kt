/*
 * Copyright (C) 2017-2019 Hazuki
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
import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper
import androidx.annotation.VisibleForTesting
import io.github.ajichama.citrusbrowser.adblock.filter.fastmatch.AdBlockDecoder
import io.github.ajichama.citrusbrowser.adblock.filter.fastmatch.LegacyDecoder
import io.github.ajichama.citrusbrowser.adblock.filter.unified.UnifiedFilter
import io.github.ajichama.citrusbrowser.adblock.filter.unified.getFilterDir
import io.github.ajichama.citrusbrowser.adblock.filter.unified.io.FilterReader
import io.github.ajichama.citrusbrowser.adblock.filter.unified.io.FilterWriter
import io.github.ajichama.citrusbrowser.adblock.filter.unified.writeFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.util.*

class AdBlockManager internal constructor(private val context: Context) {

    private val mOpenHelper = MyOpenHelper(context)
    private val appContext = context.applicationContext

    private val updating = mutableMapOf<String, Boolean>()

    init {
        if (!context.getDatabasePath(DB_NAME).exists()) {
            initList(appContext)
        }
        try {
            disableShippedAllowItems(mOpenHelper.writableDatabase)
        } catch (e: SQLiteException) {
            e.printStackTrace()
        }
    }

    private fun update(table: String, adBlock: AdBlock): Boolean {
        val result = if (adBlock.id > -1) {
            updateInternal(table, adBlock)
        } else {
            insert(table, adBlock)
        }
        updateListTime(table)
        return result
    }

    private fun insert(table: String, adBlock: AdBlock): Boolean {
        val db = mOpenHelper.writableDatabase
        val values = ContentValues()
        values.put(COLUMN_MATCH, adBlock.match)
        values.put(COLUMN_ENABLE, if (adBlock.isEnable) 1 else 0)
        return try {
            val id = db.insert(table, null, values)
            adBlock.id = id.toInt()
            true
        } catch (e: SQLiteConstraintException) {
            false
        }

    }

    private fun updateInternal(table: String, adBlock: AdBlock): Boolean {
        val db = mOpenHelper.writableDatabase
        val values = ContentValues()
        values.put(COLUMN_MATCH, adBlock.match)
        values.put(COLUMN_ENABLE, if (adBlock.isEnable) 1 else 0)
        return try {
            db.update(table, values, "$COLUMN_ID = ?", arrayOf(Integer.toString(adBlock.id)))
            true
        } catch (e: SQLiteConstraintException) {
            false
        }

    }

    private fun delete(table: String, id: Int) {
        val db = mOpenHelper.writableDatabase
        db.delete(table, "$COLUMN_ID = ?", arrayOf(Integer.toString(id)))
        updateListTime(table)
    }

    private fun addAll(table: String, adBlocks: List<AdBlock>) {
        val db = mOpenHelper.writableDatabase
        db.beginTransaction()
        try {
            for (adBlock in adBlocks) {
                val values = ContentValues()
                values.put(COLUMN_MATCH, adBlock.match)
                values.put(COLUMN_ENABLE, if (adBlock.isEnable) 1 else 0)
                try {
                    db.insert(table, null, values)
                } catch (e: SQLiteConstraintException) {
                    e.printStackTrace()
                }

            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        updateListTime(table)
    }

    private fun getAllItems(table: String): ArrayList<AdBlock> {
        val db = mOpenHelper.readableDatabase
        db.query(table, null, null, null, null, null, null).use { c ->
            val id = c.getColumnIndex(COLUMN_ID)
            val match = c.getColumnIndex(COLUMN_MATCH)
            val enable = c.getColumnIndex(COLUMN_ENABLE)
            val adBlocks = ArrayList<AdBlock>()
            while (c.moveToNext()) {
                adBlocks.add(AdBlock(c.getInt(id), c.getString(match), c.getInt(enable) != 0))
            }
            return adBlocks
        }
    }

    private fun getEnableItems(table: String): ArrayList<AdBlock> {
        val db = mOpenHelper.readableDatabase
        db.query(table, null, "$COLUMN_ENABLE = 1", null, null, null, null).use { c ->
            val id = c.getColumnIndex(COLUMN_ID)
            val match = c.getColumnIndex(COLUMN_MATCH)
            val enable = c.getColumnIndex(COLUMN_ENABLE)
            val adBlocks = ArrayList<AdBlock>()
            while (c.moveToNext()) {
                adBlocks.add(AdBlock(c.getInt(id), c.getString(match), c.getInt(enable) != 0))
            }
            return adBlocks
        }
    }

    private fun deleteAll(table: String) {
        val db = mOpenHelper.writableDatabase
        db.delete(table, null, null)
        // ほかの書き込みと同じく更新の時刻を進め、消す前の控え（cache_）やフィルタを使い続けないようにする（#96）。
        updateListTime(table)
    }

    fun getCachedMatcherList(table: String): List<UnifiedFilter> {
        val listTime = getListUpdateTime(table)
        val cacheTime = getCacheUpdateTime(table)
        if (listTime <= cacheTime) {
            try {
                getFilterFile(table).inputStream().use {
                    val reader = FilterReader(it)
                    if (reader.checkHeader()) {
                        return reader.readAll().toList()
                    }
                }
            } catch (e: IOException) {
                e.printStackTrace()
            }
        }
        val list = getMatcherList(table)
        GlobalScope.launch(Dispatchers.IO) {
            writeFilter(getFilterFile(table), list)
            updateCacheTime(table)
        }
        return list
    }

    private fun getMatcherList(table: String): List<UnifiedFilter> {
        val list = arrayListOf<UnifiedFilter>()
        val decoder = LegacyDecoder()
        val db = mOpenHelper.readableDatabase
        db.query(table, null, "$COLUMN_ENABLE = 1", null, null, null, null).use { c ->
            val match = c.getColumnIndex(COLUMN_MATCH)
            while (c.moveToNext()) {
                val matcher = decoder.singleDecode(c.getString(match))
                if (matcher != null) {
                    list += matcher
                }
            }
            return list
        }
    }

    /** 一覧を最後に書き換えた時刻。フィルタを読み直すかの判定に使う（#96）。 */
    internal fun listUpdateTime(table: String): Long = getListUpdateTime(table)

    private fun getListUpdateTime(table: String): Long {
        val db = mOpenHelper.readableDatabase
        db.query(INFO_TABLE_NAME, null, "$INFO_COLUMN_NAME = ?", arrayOf(table), null, null, null, "1").use { c ->
            var time: Long = -1
            if (c.moveToFirst())
                time = c.getLong(c.getColumnIndexOrThrow(INFO_COLUMN_LAST_TIME))
            return time
        }
    }

    private fun updateListTime(table: String) {
        val db = mOpenHelper.writableDatabase
        val values = ContentValues()
        values.put(INFO_COLUMN_LAST_TIME, System.currentTimeMillis())
        db.update(INFO_TABLE_NAME, values, "$INFO_COLUMN_NAME = ?", arrayOf(table))
    }

    private fun getCacheUpdateTime(table: String): Long {
        val db = mOpenHelper.readableDatabase
        db.query(INFO_TABLE_NAME, null, "$INFO_COLUMN_NAME = ?", arrayOf("${table}_cache"), null, null, null, "1").use { c ->
            var time: Long = -1
            if (c.moveToFirst())
                time = c.getLong(c.getColumnIndexOrThrow(INFO_COLUMN_LAST_TIME))
            return time
        }
    }

    private fun updateCacheTime(table: String) {
        val db = mOpenHelper.writableDatabase
        val values = ContentValues()
        values.put(INFO_COLUMN_LAST_TIME, System.currentTimeMillis())
        db.update(INFO_TABLE_NAME, values, "$INFO_COLUMN_NAME = ?", arrayOf("${table}_cache"))
    }

    private fun initList(context: Context) {
        try {
            BufferedInputStream(context.assets.open("adblock/whitelist.txt")).use {
                // 一覧には載せるが、無効で入れる（[SHIPPED_ALLOW_ITEMS]）。
                val adBlocks = AdBlockDecoder.decode(Scanner(it), false).onEach { item -> item.isEnable = false }
                addAll(ALLOW_TABLE_NAME, adBlocks)
            }
            GlobalScope.launch(Dispatchers.IO) {
                createCache(ALLOW_TABLE_NAME)
            }
        } catch (e: IOException) {
            e.printStackTrace()
        }

        try {
            BufferedInputStream(context.assets.open("adblock/whitepagelist.txt")).use {
                val adBlocks = AdBlockDecoder.decode(Scanner(it), false)
                addAll(ALLOW_PAGE_TABLE_NAME, adBlocks)
            }
            GlobalScope.launch(Dispatchers.IO) {
                createCache(ALLOW_PAGE_TABLE_NAME)
            }
        } catch (e: IOException) {
            e.printStackTrace()
        }
    }

    private fun createCache(table: String) {
        if (isUpdating(table)) return

        updating[table] = true
        try {
            getFilterFile(table).outputStream().use {
                val writer = FilterWriter()
                writer.write(it, getMatcherList(table))
            }
            updateCacheTime(table)
        } catch (e: IOException) {
            e.printStackTrace()
        } finally {
            updating[table] = false
        }
    }

    fun isUpdating(table: String): Boolean {
        return updating[table] ?: false
    }

    private fun getFilterFile(table: String): File {
        return File(context.getFilterDir(), "cache_$table")
    }

    class AdBlockItemProvider constructor(context: Context, private val table: String) {

        private val manager: AdBlockManager = AdBlockManager(context)

        val allItems: ArrayList<AdBlock>
            get() = manager.getAllItems(table)

        val enableItems: ArrayList<AdBlock>
            get() = manager.getEnableItems(table)

        fun update(adBlock: AdBlock): Boolean = manager.update(table, adBlock)

        fun delete(id: Int) {
            manager.delete(table, id)
        }

        fun addAll(adBlocks: List<AdBlock>) {
            manager.addAll(table, adBlocks)
        }

        fun deleteAll() {
            manager.deleteAll(table)
        }

        fun updateCache() {
            manager.createCache(table)
        }
    }

    private class MyOpenHelper private constructor(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

        override fun onCreate(db: SQLiteDatabase) = createTables(db)

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            db.execSQL("DROP TABLE IF EXISTS $DENY_TABLE_NAME")
            db.execSQL("DROP TABLE IF EXISTS $ALLOW_TABLE_NAME")
            db.execSQL("DROP TABLE IF EXISTS $ALLOW_PAGE_TABLE_NAME")
            db.execSQL("DROP TABLE IF EXISTS $INFO_TABLE_NAME")
            onCreate(db)
        }

        companion object {
            private var instance: MyOpenHelper? = null

            // プロセスで共有するので、画面の Context を渡されても画面を持ち続けないよう、アプリの Context で作る。
            @Synchronized
            operator fun invoke(context: Context): MyOpenHelper =
                instance ?: MyOpenHelper(context.applicationContext).also { instance = it }
        }
    }

    companion object {
        private const val DB_NAME = "adblock.db"
        private const val DB_VERSION = 1

        internal const val DENY_TABLE_NAME = "black"
        internal const val ALLOW_TABLE_NAME = "white"
        internal const val ALLOW_PAGE_TABLE_NAME = "white_page"

        const val TYPE_DENY_TABLE = 1
        const val TYPE_ALLOW_TABLE = 2
        const val TYPE_ALLOW_PAGE_TABLE = 3

        private const val INFO_TABLE_NAME = "info"

        private const val COLUMN_ID = "_id"
        private const val COLUMN_MATCH = "match"
        private const val COLUMN_ENABLE = "enable"

        private const val INFO_COLUMN_NAME = "name"
        private const val INFO_COLUMN_LAST_TIME = "time"

        /** 表を作る（[MyOpenHelper.onCreate]）。 */
        @VisibleForTesting
        internal fun createTables(db: SQLiteDatabase) {
            db.beginTransaction()
            try {
                db.execSQL("CREATE TABLE " + INFO_TABLE_NAME + " (" +
                    COLUMN_ID + " INTEGER PRIMARY KEY" +
                    ", " + INFO_COLUMN_NAME + " TEXT NOT NULL" +
                    ", " + INFO_COLUMN_LAST_TIME + " INTEGER DEFAULT 0" +
                    ")")
                db.execSQL("CREATE TABLE " + DENY_TABLE_NAME + " (" +
                    COLUMN_ID + " INTEGER PRIMARY KEY" +
                    ", " + COLUMN_MATCH + " TEXT NOT NULL UNIQUE" +
                    ", " + COLUMN_ENABLE + " INTEGER DEFAULT 0" +
                    ")")
                db.execSQL("CREATE TABLE " + ALLOW_TABLE_NAME + " (" +
                    COLUMN_ID + " INTEGER PRIMARY KEY" +
                    ", " + COLUMN_MATCH + " TEXT NOT NULL UNIQUE" +
                    ", " + COLUMN_ENABLE + " INTEGER DEFAULT 0" +
                    ")")
                db.execSQL("CREATE TABLE " + ALLOW_PAGE_TABLE_NAME + " (" +
                    COLUMN_ID + " INTEGER PRIMARY KEY" +
                    ", " + COLUMN_MATCH + " TEXT NOT NULL UNIQUE" +
                    ", " + COLUMN_ENABLE + " INTEGER DEFAULT 0" +
                    ")")

                // init info table
                val values = ContentValues()
                values.put(INFO_COLUMN_LAST_TIME, System.currentTimeMillis())

                values.put(INFO_COLUMN_NAME, DENY_TABLE_NAME)
                db.insert(INFO_TABLE_NAME, null, values)

                values.put(INFO_COLUMN_NAME, ALLOW_TABLE_NAME)
                db.insert(INFO_TABLE_NAME, null, values)

                values.put(INFO_COLUMN_NAME, ALLOW_PAGE_TABLE_NAME)
                db.insert(INFO_TABLE_NAME, null, values)

                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }

        /**
         * 初めの起動で許可リストに入れていた項目（assets/adblock/whitelist.txt）。Yuzu 6.0 から 1.1.0 までは、
         * 許可リストが判定に使われず、これらは効いていなかった。解析の通信や URL に .css を含む通信などを広く許可し、
         * 購読の遮断より優先されるので、一覧が効くようにしたときから無効で入れる。
         */
        internal val SHIPPED_ALLOW_ITEMS = listOf(".css", "google-analytics.com", "c twitter", "c facebook", "c apis.google", "c plugins.mixi")

        /** [disableShippedAllowItems] を済ませた印（info の名前）。 */
        private const val SHIPPED_ALLOW_DISABLED = "white_shipped_disabled"

        /**
         * 1.1.0 までに入れた [SHIPPED_ALLOW_ITEMS] を、一度だけ無効にする。一覧には残すので、利用者は有効に戻せる（戻した後は変えない）。
         * 済んだ印は同じ DB の info に置くので、印のない古いバックアップを戻したときも、もう一度だけ行う。無効にした項目があれば true。
         */
        @Synchronized
        internal fun disableShippedAllowItems(db: SQLiteDatabase): Boolean {
            db.query(INFO_TABLE_NAME, arrayOf(COLUMN_ID), "$INFO_COLUMN_NAME = ?", arrayOf(SHIPPED_ALLOW_DISABLED),
                null, null, null, "1").use { if (it.moveToFirst()) return false }
            db.beginTransaction()
            try {
                val disabled = ContentValues().apply { put(COLUMN_ENABLE, 0) }
                val matches = SHIPPED_ALLOW_ITEMS.joinToString(",") { "?" }
                val changed = db.update(ALLOW_TABLE_NAME, disabled, "$COLUMN_MATCH IN ($matches) AND $COLUMN_ENABLE != 0",
                    SHIPPED_ALLOW_ITEMS.toTypedArray())
                val now = System.currentTimeMillis()
                if (changed > 0) {
                    // 一覧の更新の時刻を進め、無効にした項目を含むフィルタを読み直す（#96 と同じ判定）。
                    db.update(INFO_TABLE_NAME, ContentValues().apply { put(INFO_COLUMN_LAST_TIME, now) },
                        "$INFO_COLUMN_NAME = ?", arrayOf(ALLOW_TABLE_NAME))
                }
                db.insert(INFO_TABLE_NAME, null, ContentValues().apply {
                    put(INFO_COLUMN_NAME, SHIPPED_ALLOW_DISABLED)
                    put(INFO_COLUMN_LAST_TIME, now)
                })
                db.setTransactionSuccessful()
                return changed > 0
            } finally {
                db.endTransaction()
            }
        }

        @JvmStatic
        fun getProvider(context: Context, type: Int): AdBlockItemProvider = when (type) {
            TYPE_DENY_TABLE -> AdBlockItemProvider(context, DENY_TABLE_NAME)
            TYPE_ALLOW_TABLE -> AdBlockItemProvider(context, ALLOW_TABLE_NAME)
            TYPE_ALLOW_PAGE_TABLE -> AdBlockItemProvider(context, ALLOW_PAGE_TABLE_NAME)
            else -> throw IllegalArgumentException("unknown type")
        }
    }
}
