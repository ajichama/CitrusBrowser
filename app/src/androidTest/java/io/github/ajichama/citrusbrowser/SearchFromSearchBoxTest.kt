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

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.DialogFragment
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.squareup.moshi.Moshi
import io.github.ajichama.citrusbrowser.legacy.action.SingleAction
import io.github.ajichama.citrusbrowser.search.model.provider.SearchSettings
import io.github.ajichama.citrusbrowser.search.model.provider.SearchUrl
import io.github.ajichama.citrusbrowser.search.presentation.search.SearchActivity
import io.github.ajichama.citrusbrowser.search.presentation.settings.SearchUrlListActivity
import io.github.ajichama.citrusbrowser.search.presentation.settings.SearchUrlListFragment
import io.github.ajichama.citrusbrowser.search.repository.SearchDefaults
import io.github.ajichama.citrusbrowser.search.repository.SearchUrlManager
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import io.github.ajichama.citrusbrowser.search.R as SearchR

/**
 * 検索の画面（URL 欄を押したとき・操作「検索ボックスを表示」で開く画面）から、入力した語句で検索できることを確かめる（#23）。
 * 端末の中のサーバーを検索エンジンにした試験用の項目を2つ置き、2つ目を選んだ状態で、
 * - 語句を入れて決定すると、選んだ検索エンジンの URL へ語句付きで移り、サーバーが語句をそのまま受け取ってページが表示される。
 * - URL を入れて決定すると、検索エンジンを通さずにその URL を開く。
 * - 検索エンジンの設定の画面で、使っている検索エンジンの URL を書き換える・消すと、「貼り付けて移動」の検索も
 *   すぐに変わる。前の版で古い URL のまま残っていた設定も、起動のときに直る（#209）。
 * のそれぞれを、サーバーが受けた要求とページの中身で見る。検索エンジンの一覧のファイルは最後に元へ戻し、
 * 設定は保存せずにこのプロセスの中の値だけを変える（候補の取得と検索・閲覧の記録を止める）。
 */
@RunWith(AndroidJUnit4::class)
class SearchFromSearchBoxTest {
    @Test(timeout = 120_000)
    fun searchesWithTheSelectedEngineAndOpensTypedUrls() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val searchFile = File(context.filesDir, "searchUrl.json")
        val backupFile = File(context.filesDir, "searchUrl.json.bak")
        val savedSearch = searchFile.takeIf { it.exists() }?.readBytes()
        val savedSuggest = AppPrefs.searchSuggestType.get()
        val savedHistory = AppPrefs.save_history.get()
        SearchServer().use { server ->
            try {
                val engines = listOf(
                    SearchUrl(1, "試験の検索A", "${server.origin}/a/search?q=%s", 0xff2196f3.toInt(), false),
                    SearchUrl(2, "試験の検索B", "${server.origin}/b/find?k=%s", 0xff4caf50.toInt(), false),
                )
                assertTrue("試験用の検索エンジンを保存できません",
                    SearchUrlManager(context, Moshi.Builder().build()).save(SearchSettings(2, 2, engines)))
                // 候補の取得（通信）と、検索の語句・閲覧の記録を止める。
                AppPrefs.searchSuggestType.set(SUGGEST_NONE)
                AppPrefs.save_history.set(false)
                withEngineNavigationFixture { fixture ->
                    fixture.reapplyPreferences()
                    val id = fixture.newTab()
                    fixture.load(id, fixture.server.page("search_start"))
                    val before = fixture.ids()

                    // 語句: 選んだ検索エンジン（B）の URL へ、語句付きで移る。
                    val words = "柚子 citrus & 100% #1 ?a=b"
                    submit(fixture, id, words)
                    val searched = server.await(fixture, "検索の結果のページ") { it.path == "/b/find" }
                    assertEquals("検索エンジンが受け取った語句が、入力と違います", words, searched.params["k"])
                    assertTrue("選んでいない検索エンジンへ要求が出ました", server.requests.none { it.path == "/a/search" })
                    assertEquals("検索の結果のページの中身が違います", words, awaitText(fixture, id, server.title(searched)))
                    assertTrue("検索の結果を今のタブで開いていません",
                        fixture.ui { fixture.tab(id).url }!!.startsWith("${server.origin}/b/find?k="))
                    assertEquals("検索の結果を今のタブで開かず、タブが増えました", emptyList<Long>(), fixture.adoptNewTabs(before))

                    // URL: 検索エンジンを通さず、その URL を開く。
                    val direct = "${server.origin}/direct/page"
                    submit(fixture, id, direct)
                    val opened = server.await(fixture, "入力した URL のページ") { it.path == "/direct/page" }
                    assertEquals("入力した URL のページの中身が違います", "", awaitText(fixture, id, server.title(opened)))
                    assertEquals("URL の入力で検索エンジンへ要求が出ました", 1, server.requests.count { it.path == "/b/find" })
                    assertEquals("入力した URL を今のタブで開いていません", direct, fixture.ui { fixture.tab(id).url })
                }
            } finally {
                AppPrefs.searchSuggestType.set(savedSuggest)
                AppPrefs.save_history.set(savedHistory)
                if (savedSearch != null) searchFile.writeBytes(savedSearch) else searchFile.delete()
                backupFile.delete()
            }
        }
    }

    @Test(timeout = 120_000)
    fun editedUrlOfTheSelectedEngineIsUsedByPasteAndGo() = withPasteSearch { context, fixture, server, id ->
        pasteAndGo(context, fixture, id, "before")
        server.await(fixture, "書き換える前の検索") { it.path == "/b/find" && it.params["k"] == "before" }

        onEngineList(fixture) { screen, list ->
            fixture.ui { list.requireView().findViewById<RecyclerView>(SearchR.id.recyclerView).findViewHolderForAdapterPosition(1)!!.itemView.performClick() }
            var dialog: AlertDialog? = null
            fixture.await("編集のダイアログ") {
                dialog = fixture.ui { (list.childFragmentManager.findFragmentByTag("edit") as? DialogFragment)?.dialog as? AlertDialog }
                dialog?.isShowing == true
            }
            fixture.ui {
                dialog!!.findViewById<EditText>(SearchR.id.urlEditText)!!.setText("${server.origin}/b/edited?k=%s")
                dialog!!.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
                screen.finish()
            }
        }
        pasteAndGo(context, fixture, id, "after")
        val searched = server.await(fixture, "書き換えた後の検索") { it.params["k"] == "after" }
        assertEquals("書き換える前の URL で検索しています", "/b/edited", searched.path)
    }

    @Test(timeout = 120_000)
    fun deletedEngineIsNoLongerUsedByPasteAndGo() = withPasteSearch { context, fixture, server, id ->
        onEngineList(fixture) { screen, list ->
            fixture.ui {
                list.onDelete(1)
                screen.finish()
            }
        }
        pasteAndGo(context, fixture, id, "deleted")
        val searched = server.await(fixture, "消した後の検索") { "deleted" in it.params.values }
        assertEquals("消した検索エンジンで検索しています", "/a/search", searched.path)
    }

    @Test(timeout = 120_000)
    fun staleUrlLeftByOlderVersionsIsCorrectedAtLaunch() = withPasteSearch { context, fixture, server, id ->
        AppPrefs.search_url.set("${server.origin}/stale?k=%s")
        AppPrefs.commit(context, AppPrefs.search_url)
        // 起動のときと、設定を取り込んだ後に通る処理。
        SearchDefaults.migrateLegacyDefaults(context, Moshi.Builder().build())
        pasteAndGo(context, fixture, id, "launched")
        val searched = server.await(fixture, "起動した後の検索") { it.params["k"] == "launched" }
        assertEquals("古い URL で検索しています", "/b/find", searched.path)
    }

    /** 試験用の検索エンジンを2つ置き、2つ目（B）を使っている状態で試す。一覧のファイルと、いま使う URL は最後に元へ戻す。 */
    private fun withPasteSearch(block: (Context, WebViewEngineNavigationFixture, SearchServer, Long) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val searchFile = File(context.filesDir, "searchUrl.json")
        val savedSearch = searchFile.takeIf { it.exists() }?.readBytes()
        val savedUrl = AppPrefs.search_url.get()
        val savedHistory = AppPrefs.save_history.get()
        SearchServer().use { server ->
            try {
                val engines = listOf(
                    SearchUrl(1, "試験の検索A", "${server.origin}/a/search?q=%s", 0xff2196f3.toInt(), false),
                    SearchUrl(2, "試験の検索B", "${server.origin}/b/find?k=%s", 0xff4caf50.toInt(), false),
                )
                assertTrue("試験用の検索エンジンを保存できません",
                    SearchUrlManager(context, Moshi.Builder().build()).save(SearchSettings(2, 2, engines)))
                AppPrefs.search_url.set(engines[1].url)
                AppPrefs.commit(context, AppPrefs.search_url)
                AppPrefs.save_history.set(false)
                withEngineNavigationFixture { fixture ->
                    fixture.reapplyPreferences()
                    val id = fixture.newTab()
                    fixture.load(id, fixture.server.page("paste_search"))
                    try {
                        block(context, fixture, server, id)
                    } finally {
                        // 一覧の編集に合わせて、いま使う URL も保存される。土台は始めた時点の設定のままかを確かめるので、先に戻す。
                        AppPrefs.search_url.set(engines[1].url)
                        AppPrefs.commit(context, AppPrefs.search_url)
                    }
                }
            } finally {
                AppPrefs.save_history.set(savedHistory)
                AppPrefs.search_url.set(savedUrl)
                AppPrefs.commit(context, AppPrefs.search_url)
                if (savedSearch != null) searchFile.writeBytes(savedSearch) else searchFile.delete()
                File(context.filesDir, "searchUrl.json.bak").delete()
            }
        }
    }

    /** 検索エンジンの一覧を編集する画面を開いて操作し、閉じてブラウザの画面へ戻るまで待つ。 */
    private fun onEngineList(fixture: WebViewEngineNavigationFixture, action: (SearchUrlListActivity, SearchUrlListFragment) -> Unit) {
        fixture.onActivity { it.startActivity(Intent(it, SearchUrlListActivity::class.java)) }
        val screen = awaitResumed(fixture, SearchUrlListActivity::class.java)
        val list = fixture.ui { screen.supportFragmentManager.fragments.filterIsInstance<SearchUrlListFragment>().single() }
        fixture.await("検索エンジンの一覧の表示") {
            fixture.ui { list.requireView().findViewById<RecyclerView>(SearchR.id.recyclerView).findViewHolderForAdapterPosition(1) != null }
        }
        action(screen, list)
        fixture.await("ブラウザの画面へ戻る") { fixture.onActivity { it.hasWindowFocus() } }
    }

    private fun pasteAndGo(context: Context, fixture: WebViewEngineNavigationFixture, id: Long, text: String) {
        fixture.ui { context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("試験", text)) }
        fixture.run(id, SingleAction.makeInstance(SingleAction.PASTE_GO))
    }

    /** 操作「検索ボックスを表示」（URL 欄を押したときの既定の操作）で検索の画面を開き、入力して決定（キーボードの「移動」）する。 */
    private fun submit(fixture: WebViewEngineNavigationFixture, id: Long, text: String) {
        fixture.run(id, SingleAction.makeInstance(SingleAction.SHOW_SEARCHBOX))
        val search = awaitResumed(fixture, SearchActivity::class.java)
        fixture.ui {
            val edit = search.findViewById<EditText>(SearchR.id.editText)
            // 開いた時点の入力欄は今の URL を選んだ状態。利用者が打ち直したのと同じく置き換える。
            edit.setText(text)
            edit.setSelection(text.length)
            // キーボードの「移動」を押したときと同じく、入力欄の決定の処理を呼ぶ。
            edit.onEditorAction(EditorInfo.IME_ACTION_GO)
        }
        fixture.await("検索の画面が閉じる") { fixture.ui { search.isFinishing || search.isDestroyed } }
    }

    private fun <T : Activity> awaitResumed(fixture: WebViewEngineNavigationFixture, type: Class<T>): T {
        var found: T? = null
        fixture.await("${type.simpleName} が前面") {
            found = fixture.ui {
                ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).filterIsInstance(type).firstOrNull()
            }
            found != null
        }
        return found!!
    }

    /** ページの題がサーバーの返したものになり、読み込みが終わるまで待って、本文（id="q"）の文字を返す。 */
    private fun awaitText(fixture: WebViewEngineNavigationFixture, id: Long, title: String): String {
        fixture.await("ページ $title の表示", timeout = 15_000) {
            fixture.ui { fixture.tab(id).title == title && !fixture.tab(id).isInPageLoad }
        }
        return org.json.JSONTokener(fixture.eval(id, "document.getElementById('q').textContent")).nextValue() as String
    }

    /** 受けた要求を控え、検索の語句（クエリの値）を本文にそのまま入れたページを返す、端末の中のサーバー。 */
    private class SearchServer : AutoCloseable {
        class Request(val number: Int, val path: String, val params: Map<String, String>)

        private val socket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        private val closed = AtomicBoolean()
        val origin = "http://127.0.0.1:${socket.localPort}"
        val requests = ConcurrentLinkedQueue<Request>()
        private val listener = Thread({
            while (!closed.get()) {
                val client = try { socket.accept() } catch (error: IOException) { if (closed.get()) break else throw error }
                // 1件の要求の読み書きの失敗（ページの読み込みの取り消しなど）で、受け付けを止めない。
                try { client.use(::respond) } catch (_: IOException) {}
            }
        }, "search-test-server").apply { isDaemon = true; start() }

        fun title(request: Request) = "search-result-${request.number}"

        fun await(fixture: WebViewEngineNavigationFixture, label: String, match: (Request) -> Boolean): Request {
            var found: Request? = null
            fixture.await(label, timeout = 15_000) { found = requests.lastOrNull(match); found != null }
            return found!!
        }

        private fun respond(client: Socket) {
            client.soTimeout = 5_000
            val head = ByteArrayOutputStream()
            val input = client.getInputStream()
            var tail = 0
            while (head.size() < 8192) {
                val next = input.read()
                if (next < 0) return
                head.write(next)
                tail = (tail shl 8) or next
                if (tail == 0x0d0a0d0a) break
            }
            val target = head.toString("ISO-8859-1").lineSequence().first().split(' ').getOrNull(1) ?: return
            val path = target.substringBefore('?')
            if (path == "/favicon.ico") {
                client.getOutputStream().write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                return
            }
            val params = target.substringAfter('?', "").split('&').filter { it.isNotEmpty() }.associate {
                URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('=', ""), "UTF-8")
            }
            val request = Request(requests.size + 1, path, params)
            requests.add(request)
            val text = (params.values.firstOrNull() ?: "").replace("&", "&amp;").replace("<", "&lt;")
            val body = """<!doctype html><html><head><meta charset="utf-8"><title>${title(request)}</title></head>
                <body><p id="q">$text</p></body></html>""".trimIndent().toByteArray(Charsets.UTF_8)
            client.getOutputStream().apply {
                write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nCache-Control: no-store\r\n" +
                    "Content-Length: ${body.size}\r\nConnection: close\r\n\r\n").toByteArray())
                write(body)
                flush()
            }
        }

        override fun close() {
            if (!closed.compareAndSet(false, true)) return
            socket.close()
            listener.join(2_000)
        }
    }

    private companion object {
        /** 検索の候補を「使わない」（SearchViewUseCase の SUGGEST_TYPE_NONE）。 */
        const val SUGGEST_NONE = 3
    }
}
