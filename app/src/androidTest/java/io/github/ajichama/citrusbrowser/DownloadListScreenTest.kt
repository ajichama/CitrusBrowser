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

import android.net.Uri
import android.text.format.Formatter
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.download.core.data.DownloadFileInfo
import io.github.ajichama.citrusbrowser.download.repository.DownloadsDatabase
import io.github.ajichama.citrusbrowser.download.ui.DownloadListActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.text.SimpleDateFormat
import java.util.Date
import java.util.UUID
import io.github.ajichama.citrusbrowser.download.R as DownloadR

/**
 * ダウンロードの一覧の行に、名前・大きさ・URL・状態・時刻が出ることを確かめる（#178）。
 * 自分で足した行だけを見て、最後に消す。
 */
@RunWith(AndroidJUnit4::class)
class DownloadListScreenTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test(timeout = 90_000)
    fun rowsShowTheDownloadedFile() {
        val tag = UUID.randomUUID().toString().take(8)
        val now = System.currentTimeMillis()
        fun info(kind: String, url: String, size: Long, state: Int) =
            DownloadFileInfo(0, url, "text/plain", Uri.EMPTY, "$kind-$tag.txt", size, false, now, state)
        val done = info("done", "https://files.example.com/a/$tag.txt", 2048, DownloadFileInfo.STATE_DOWNLOADED)
        val canceled = info("canceled", "https://files.example.com/b/$tag.txt", 10, DownloadFileInfo.STATE_CANCELED)
        val data = info("data", "data:text/plain;base64,AAAA", -1, DownloadFileInfo.STATE_DOWNLOADED)
        val all = listOf(done, canceled, data)
        val database = DownloadsDatabase.createInstance(context)
        val dao = database.downloadsDao()
        try {
            all.forEach { it.id = dao.insert(it) }
            val time = SimpleDateFormat("kk:mm").format(Date(now))
            val success = context.getString(DownloadR.string.download_success)
            val expected = listOf(
                listOf(done.name, Formatter.formatFileSize(context, 2048), done.url, success, time),
                listOf(canceled.name, "", canceled.url, context.getString(DownloadR.string.download_cancel), time),
                listOf(data.name, context.getString(DownloadR.string.unknown), data.url, success, time),
            )
            ActivityScenario.launch(DownloadListActivity::class.java).use { scenario ->
                assertEquals(expected.joinToString("\n"), all.map { row(scenario, it.name) }.joinToString("\n"))
            }
        } finally {
            runBlocking { all.filter { it.id != 0L }.forEach { dao.delete(it) } }
            database.close()
        }
    }

    /** 行の、名前・大きさ・URL・状態・時刻。隠れている欄は空の文字にする。 */
    private fun row(scenario: ActivityScenario<DownloadListActivity>, name: String): List<String> {
        fun read(): List<String>? {
            var texts: List<String>? = null
            scenario.onActivity { activity ->
                val list = activity.findViewById<RecyclerView>(DownloadR.id.recyclerView) ?: return@onActivity
                val row = (0 until list.childCount).map(list::getChildAt)
                    .firstOrNull { it.findViewById<TextView>(DownloadR.id.filenameTextView)?.text?.toString() == name }
                texts = row?.let { view ->
                    FIELDS.map { id ->
                        val field = view.findViewById<TextView>(id)
                        if (field.visibility == View.VISIBLE) field.text.toString() else ""
                    }
                }
            }
            return texts
        }
        repeat(50) {
            if (read() != null) {
                // 画面の部品への反映は次の描画まで遅れることがあるので、落ち着いた後の表示を読む。
                Thread.sleep(500)
                return requireNotNull(read())
            }
            Thread.sleep(100)
        }
        throw AssertionError("ダウンロードの一覧に $name が出ません")
    }

    private companion object {
        val FIELDS = listOf(DownloadR.id.filenameTextView, DownloadR.id.sizeTextView, DownloadR.id.urlTextView,
            DownloadR.id.statusTextView, DownloadR.id.timeTextView)
    }
}
