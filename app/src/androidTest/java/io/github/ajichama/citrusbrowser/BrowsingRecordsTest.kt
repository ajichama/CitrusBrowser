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

import android.app.AlertDialog
import android.content.DialogInterface
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.ajichama.citrusbrowser.legacy.action.SingleAction
import io.github.ajichama.citrusbrowser.legacy.backup.BackupManager
import io.github.ajichama.citrusbrowser.legacy.backup.backup
import io.github.ajichama.citrusbrowser.legacy.settings.preference.ClearBrowserDataAlertDialog
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipFile
import io.github.ajichama.citrusbrowser.legacy.R as LegacyR

/** 閉じたタブの記録など、閲覧の記録の扱い（#98・#99）。 */
@RunWith(AndroidJUnit4::class)
class BrowsingRecordsTest {
    /** #98: ブラウザの画面から「データの消去」で履歴を消した直後に、消した閉じたタブを開き直せず、記録もファイルに戻らない。 */
    @Test(timeout = 90_000)
    fun clearingHistoryForgetsClosedTabsAtOnce() = withEngineNavigationFixture { fixture ->
        assumeTrue("閉じたタブの記録が無効", fixture.ui { AppPrefs.save_closed_tab.get() })
        val keep = fixture.newTab()
        fixture.load(keep, fixture.server.page("records_keep"))
        val erased = fixture.newTab()
        val erasedPage = fixture.server.page("records_erased")
        fixture.load(erased, erasedPage)
        fixture.run(erased, SingleAction.makeInstance(SingleAction.CLOSE_TAB))
        fixture.await("タブを閉じる") { erased !in fixture.ids() }

        clearHistoryFromBrowser(fixture, keep)

        // すぐに開き直しても、消したページのタブは開かない。
        val restored = fixture.run(keep, SingleAction.makeInstance(SingleAction.RESTORE_TAB))
        assertEquals("消した閉じたタブを開き直せました", emptyList<Long>(), restored)

        // 続けて別のタブを閉じても、消した記録はファイルに戻らない。
        val other = fixture.newTab()
        val otherPage = fixture.server.page("records_other")
        fixture.load(other, otherPage)
        fixture.run(other, SingleAction.makeInstance(SingleAction.CLOSE_TAB))
        fixture.await("タブを閉じる") { other !in fixture.ids() }
        val saved = fixture.onActivity { savedClosedTabUrls(it.filesDir) }
        assertFalse("消した記録がファイルに戻りました: $saved", erasedPage.url in saved)
        assertTrue("新しく閉じたタブが記録されていません: $saved", otherPage.url in saved)
    }

    /** #99: 設定の書き出しのファイルに、閉じたタブの記録や WebView の訪問の記録が入らない。 */
    @Test(timeout = 90_000)
    fun settingsExportLeavesOutBrowsingRecords() = withEngineNavigationFixture { fixture ->
        assumeTrue("閉じたタブの記録が無効", fixture.ui { AppPrefs.save_closed_tab.get() })
        val closed = fixture.newTab()
        val closedPage = fixture.server.page("records_exported")
        fixture.load(closed, closedPage)
        fixture.run(closed, SingleAction.makeInstance(SingleAction.CLOSE_TAB))
        fixture.await("タブを閉じる") { closed !in fixture.ids() }
        val context = fixture.onActivity { it.applicationContext }
        assertTrue("閉じたタブの記録が作られていません", closedPage.url in savedClosedTabUrls(context.filesDir))

        val exported = File(context.cacheDir, "records-export-test.zip")
        try {
            assertTrue("書き出しに失敗しました", BackupManager(context).backup(context, Uri.fromFile(exported)))
            val names = ZipFile(exported).use { zip -> zip.entries().asSequence().map { it.name }.toList() }
            assertTrue("設定が書き出されていません: $names", "shared_prefs/main_preference.xml" in names)
            val records = names.filter {
                it.endsWith("closed_tabs.json") || it.endsWith("AwOriginVisitLoggerPrefs.xml") ||
                    it.substringAfterLast('/').startsWith("WebViewProfilePrefs") || it.startsWith("no_backup/")
            }
            assertEquals("閲覧の記録や WebView の内部のファイルが書き出されました", emptyList<String>(), records)
            val text = ZipFile(exported).use { zip ->
                zip.entries().asSequence().joinToString("\n") { entry -> zip.getInputStream(entry).use { it.readBytes() }.toString(Charsets.ISO_8859_1) }
            }
            assertFalse("閉じたタブの URL が書き出されました", text.contains(closedPage.url) || text.contains(closedPage.url.replace("/", "\\/")))
        } finally {
            exported.delete()
        }
    }

    private fun savedClosedTabUrls(filesDir: File): List<String> {
        val file = File(filesDir, "closed_tabs.json")
        if (!file.isFile) return emptyList()
        val array = JSONArray(file.readText())
        return (0 until array.length()).map { array.getJSONObject(it).getString("url") }
    }

    /** 「データの消去」のダイアログを、操作の経路で出して「履歴」だけを選んで消す。既定の選択は元に戻す。 */
    private fun clearHistoryFromBrowser(fixture: WebViewEngineNavigationFixture, tab: Long) {
        val historyBit = fixture.onActivity { 1 shl it.resources.getIntArray(LegacyR.array.clear_browser_data_id).indexOf(HISTORY_ID) }
        val (had, original) = fixture.onActivity {
            val preferences = AppPrefs.getPreference(it)
            preferences.contains(CLEAR_DEFAULT_KEY) to AppPrefs.clear_data_default.get()
        }
        try {
            fixture.ui { AppPrefs.clear_data_default.set(historyBit) }
            fixture.run(tab, SingleAction.makeInstance(SingleAction.CLEAR_DATA))
            val dialog = fixture.onActivity {
                it.supportFragmentManager.executePendingTransactions()
                it.supportFragmentManager.fragments.filterIsInstance<ClearBrowserDataAlertDialog.ClearDialog>().single()
            }
            fixture.await("消去のダイアログが出る") { fixture.ui { dialog.dialog?.isShowing == true } }
            fixture.ui { (dialog.dialog as AlertDialog).getButton(DialogInterface.BUTTON_POSITIVE).performClick() }
            fixture.await("消去のダイアログが閉じる") { fixture.ui { dialog.dialog?.isShowing != true } }
        } finally {
            fixture.onActivity {
                AppPrefs.clear_data_default.set(original)
                if (had) {
                    AppPrefs.commit(it, AppPrefs.clear_data_default)
                } else {
                    AppPrefs.getPreference(it).edit().remove(CLEAR_DEFAULT_KEY).commit()
                }
            }
        }
    }

    private companion object {
        /** 「データの消去」の「履歴」の項目の ID（legacy の clear_browser_data_id）。 */
        const val HISTORY_ID = 6
        const val CLEAR_DEFAULT_KEY = "_clear_data_default"
    }
}
