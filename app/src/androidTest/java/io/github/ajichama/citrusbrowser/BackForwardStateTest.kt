package io.github.ajichama.citrusbrowser

import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.adblock.repository.original.AdBlock
import io.github.ajichama.citrusbrowser.adblock.repository.original.AdBlockManager
import io.github.ajichama.citrusbrowser.legacy.userjs.UserScript
import io.github.ajichama.citrusbrowser.legacy.userjs.UserScriptDatabase
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * リンクで次のページへ移ってから戻ると、戻った先のページが前の状態のまま表示されることを確かめる（#125）。
 * 開いた見出し（details）と、ページの中の値が残り、ページを読み込み直さない。
 * - ファストバックが切のとき: WebView の back/forward cache で残る。
 * - ファストバックが入のとき: ページごとの WebView を残す作りで残る（その確認では back/forward cache を切る）。
 * 読み込み直さずに戻ることで、移動先の広告ブロックの扱いが残ったり、ユーザースクリプトを重ねて実行したりしないことも確かめる。
 */
@RunWith(AndroidJUnit4::class)
class BackForwardStateTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test(timeout = 60_000)
    fun goingBackKeepsThePageState() = checkBack(fastBack = false)

    @Test(timeout = 60_000)
    fun goingBackKeepsThePageStateWithFastBack() = checkBack(fastBack = true, cacheSize = 5)

    @Test(timeout = 60_000)
    fun goingBackKeepsThePageStateWithUnlimitedFastBack() = checkBack(fastBack = true, cacheSize = 0)

    /** ファストバックでは次のページを別の WebView で開くので、そのタブで変えた文字の大きさを引き継ぐ。 */
    @Test(timeout = 60_000)
    fun nextPageKeepsTheTextZoomOfTheTabWithFastBack() = withFastBack(true, 5) {
        withPages { fixture, server, id ->
            open(fixture, server, id, "/a", "A")
            val base = textHeight(fixture, id)
            fixture.ui { fixture.tab(id).mWebView.webSettings.textZoom = 200 }
            fixture.await("文字が大きくなる") { textHeight(fixture, id) > base * 1.5 }
            val zoomed = textHeight(fixture, id)
            tapLink(fixture, id)
            awaitPage(fixture, server, id, "/b", "B")
            assertEquals("リンクで移ったページで、タブの文字の大きさが変わっています", zoomed, textHeight(fixture, id), 1.0)
        }
    }

    @Test(timeout = 90_000)
    fun blockingFollowsThePageAfterGoingBack() = checkBlocking(fastBack = false)

    @Test(timeout = 90_000)
    fun blockingFollowsThePageAfterGoingBackWithFastBack() = checkBlocking(fastBack = true)

    @Test(timeout = 60_000)
    fun userScriptsRunOnceForTheKeptPage() = checkUserScripts(fastBack = false)

    @Test(timeout = 60_000)
    fun userScriptsRunOnceForTheKeptPageWithFastBack() = checkUserScripts(fastBack = true)

    /** 残っていたページに、ユーザースクリプトを重ねて実行しない（ページに足したボタンなどが二重になる）。 */
    private fun checkUserScripts(fastBack: Boolean) = withFastBack(fastBack, 5) {
        val database = UserScriptDatabase(instrumentation.targetContext.applicationContext)
        val savedEnabled = AppPrefs.userjs_enable.get()
        val scripts = listOf("document-start", "document-end", "document-idle").map { timing ->
            UserScript("// ==UserScript==\n// @name citrus-test\n// @include http://127.0.0.1*\n// @run-at $timing\n// ==/UserScript==\n" +
                "window.__runs=(window.__runs||'')+'[$timing]';")
        }
        try {
            scripts.forEach { database.add(it) }
            AppPrefs.userjs_enable.set(true)
            withPages { fixture, server, id ->
                fixture.reapplyPreferences()
                open(fixture, server, id, "/a", "A")
                fixture.await("ユーザースクリプトの実行") { fixture.eval(id, "String(window.__runs)").contains("document-idle") }
                Thread.sleep(500)
                val runs = fixture.eval(id, "String(window.__runs)")
                tapLink(fixture, id)
                awaitPage(fixture, server, id, "/b", "B")
                goBack(fixture, server, id)
                Thread.sleep(1_000)
                assertEquals("戻ったときに、ページを読み込み直しています", 1, server.hits("/a"))
                assertEquals("戻ったときに、同じページへユーザースクリプトを重ねて実行しています", runs, fixture.eval(id, "String(window.__runs)"))
            }
        } finally {
            scripts.forEach { database.delete(it) }
            database.close()
            AppPrefs.userjs_enable.set(savedEnabled)
        }
    }

    private fun checkBack(fastBack: Boolean, cacheSize: Int = 5) = withFastBack(fastBack, cacheSize) {
        withPages { fixture, server, id ->
            if (fastBack) fixture.ui { fixture.tab(id).mWebView.webSettings.backForwardCacheEnabled = false }
            open(fixture, server, id, "/a", "A")
            // 利用者が見出しを開いたのと同じ状態にし、ページの中の値も変えておく。
            fixture.eval(id, "document.getElementById('d').open=true;window.__kept='yes';1")
            tapLink(fixture, id)
            awaitPage(fixture, server, id, "/b", "B")
            goBack(fixture, server, id)

            assertEquals("戻った後に、開いた見出しが閉じています", "true", fixture.eval(id, "String(document.getElementById('d').open)").trim('"'))
            assertEquals("戻った後に、ページの中の値が消えています", "yes", fixture.eval(id, "String(window.__kept)").trim('"'))
            assertEquals("戻ったときに、ページを読み込み直しています", 1, server.hits("/a"))
        }
    }

    /**
     * 戻り先は遮断するページ、移動先は除外ページにして、戻った後の要求が戻り先の扱い（遮断）になることを確かめる。
     * 除外ページかどうかは、ページを要求するときに決まる。戻るときは要求しないので、移動先の扱いが残らないようにする。
     */
    private fun checkBlocking(fastBack: Boolean) = withFastBack(fastBack, 5) {
        val app = instrumentation.targetContext.applicationContext
        val denied = AdBlockManager.getProvider(app, AdBlockManager.TYPE_DENY_TABLE)
        val allowPages = AdBlockManager.getProvider(app, AdBlockManager.TYPE_ALLOW_PAGE_TABLE)
        val savedAdBlock = AppPrefs.ad_block.get()
        var origin: String? = null
        try {
            AppPrefs.ad_block.set(true)
            withPages { fixture, server, id ->
                origin = server.url("")
                denied.update(AdBlock(server.url("/ad")))
                allowPages.update(AdBlock(server.url("/b")))
                fixture.reapplyPreferences()
                fixture.onActivity { it.onAdBlockListUpdate() }

                // 規則の読み直しが終わるまで、読み込みと確認をくり返す（前提の確認）。
                var blocked = false
                for (i in 1..10) {
                    open(fixture, server, id, "/a", "A")
                    blocked = !reaches(fixture, server, id)
                    if (blocked) break
                    Thread.sleep(300)
                }
                assertTrue("遮断するページで、規則が効いていません（テストの前提）", blocked)
                val before = server.hits("/a")
                tapLink(fixture, id)
                awaitPage(fixture, server, id, "/b", "B")
                assertTrue("除外ページで、要求が遮断されています（テストの前提）", reaches(fixture, server, id))

                goBack(fixture, server, id)
                assertEquals("戻ったときに、ページを読み込み直しています", before, server.hits("/a"))
                assertTrue("戻った後に、移動先の除外ページの扱いのまま、要求を遮断していません", !reaches(fixture, server, id))
            }
        } finally {
            AppPrefs.ad_block.set(savedAdBlock)
            origin?.let { url ->
                for (table in listOf(denied, allowPages)) {
                    table.allItems.filter { it.match.startsWith(url) }.forEach { table.delete(it.id) }
                }
            }
        }
    }

    /** 設定は保存せず、プロセスの中の値だけを変えて最後に戻す。 */
    private fun withFastBack(enabled: Boolean, cacheSize: Int, test: () -> Unit) {
        val savedEnabled = AppPrefs.fast_back.get()
        val savedSize = AppPrefs.fast_back_cache_size.get()
        try {
            AppPrefs.fast_back.set(enabled)
            AppPrefs.fast_back_cache_size.set(cacheSize)
            test()
        } finally {
            AppPrefs.fast_back.set(savedEnabled)
            AppPrefs.fast_back_cache_size.set(savedSize)
        }
    }

    private fun withPages(test: (WebViewEngineNavigationFixture, HtmlServer, Long) -> Unit) = withEngineNavigationFixture { fixture ->
        HtmlServer().use { server ->
            val id = fixture.newTab()
            fixture.onActivity { it.setCurrentTab(it.indexOf(id)) }
            test(fixture, server, id)
        }
    }

    private fun open(fixture: WebViewEngineNavigationFixture, server: HtmlServer, id: Long, path: String, title: String) {
        fixture.onActivity { it.loadUrl(fixture.tab(id), server.url(path), false) }
        awaitPage(fixture, server, id, path, title)
    }

    /**
     * 利用者と同じく、画面のリンクを指で押す。スクリプトの click() では、利用者の操作と見なされず、
     * 戻るときに元のページの履歴が飛ばされる（Chromium の仕組み）。
     */
    private fun tapLink(fixture: WebViewEngineNavigationFixture, id: Long) {
        val (x, y) = fixture.ui {
            val view = fixture.tab(id).mWebView.webView
            val location = IntArray(2).also { view.getLocationOnScreen(it) }
            location[0] + view.width / 2f to location[1] + view.height * 0.6f
        }
        val down = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0)
            instrumentation.sendPointerSync(event)
            event.recycle()
            if (action == MotionEvent.ACTION_DOWN) Thread.sleep(60)
        }
    }

    /**
     * 利用者と同じく、端末の「戻る」で戻る。fixture.run は、タブを選び直して WebView を画面に付け直すので使わない
     * （付け直すと、WebView は保持していたページを捨てる）。
     */
    private fun goBack(fixture: WebViewEngineNavigationFixture, server: HtmlServer, id: Long) {
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        awaitPage(fixture, server, id, "/a", "A")
    }

    /** ページの中身と、アプリが持つタブの情報（URL・題・読み込み中か）の両方が、そのページになるまで待つ。 */
    private fun awaitPage(fixture: WebViewEngineNavigationFixture, server: HtmlServer, id: Long, path: String, title: String) {
        val url = server.url(path)
        try {
            fixture.await("$path の表示", timeout = 15_000) {
                runCatching { fixture.eval(id, "location.href+' '+document.title") }.getOrNull()?.trim('"') == "$url $title" &&
                    fixture.ui { fixture.tab(id).run { this.url == url && this.title == title && !isInPageLoad } }
            }
        } catch (error: AssertionError) {
            val page = runCatching { fixture.eval(id, "location.href+' '+document.title") }.getOrElse { it.toString() }
            val tab = fixture.ui { fixture.tab(id).run { "${this.url} ${this.title} 読み込み中=$isInPageLoad" } }
            throw AssertionError("$path になりません（ページ: $page、タブの情報: $tab、/a の要求 ${server.hits("/a")} 回、/b の要求 ${server.hits("/b")} 回）", error)
        }
    }

    private fun textHeight(fixture: WebViewEngineNavigationFixture, id: Long): Double =
        fixture.eval(id, "document.getElementById('text').getBoundingClientRect().height").toDouble()

    /** ページから、遮断の規則に当たる要求を送り、サーバーまで届いたかを返す。 */
    private fun reaches(fixture: WebViewEngineNavigationFixture, server: HtmlServer, id: Long): Boolean {
        val before = server.hits("/ad")
        fixture.eval(id, "window.__ad='';fetch('/ad?'+Math.random()).then(()=>{window.__ad='done'},()=>{window.__ad='done'});1")
        fixture.await("要求の終わり") { fixture.eval(id, "window.__ad").trim('"') == "done" }
        return server.hits("/ad") > before
    }

    /** 見出しとリンクを持つ2つのページを返す小さなサーバー。 */
    private class HtmlServer : AutoCloseable {
        private val server = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        private val counts = ConcurrentHashMap<String, AtomicInteger>()
        private val pages = mapOf("/a" to page("A", "/b"), "/b" to page("B", "/a"))
        private val listener = thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) {
                    socket.use {
                        // 要求の見出しを空行まで読み切ってから返す（読み残して閉じると、接続が途中で切れた扱いになる）。
                        val reader = it.getInputStream().bufferedReader()
                        val request = reader.readLine() ?: return@use
                        while (!reader.readLine().isNullOrEmpty()) Unit
                        val path = (request.split(' ').getOrNull(1) ?: "/").substringBefore('?')
                        counts.getOrPut(path) { AtomicInteger() }.incrementAndGet()
                        val body = pages[path]?.toByteArray()
                        val status = if (body == null) "404 Not Found" else "200 OK"
                        it.getOutputStream().run {
                            write(("HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\n" +
                                "Content-Length: ${body?.size ?: 0}\r\nConnection: close\r\n\r\n").toByteArray())
                            body?.let(::write)
                            flush()
                        }
                    }
                }
            }
        }

        /** 画面の下の半分を、次のページへのリンクにする（指で押す位置を決めやすくするため）。 */
        private fun page(title: String, next: String) = "<!doctype html><meta name=viewport content='width=device-width'><title>$title</title>" +
            "<details id=d><summary>見出し</summary><p>本文</p></details><span id=text>文字</span>" +
            "<a href=$next style='position:fixed;left:0;right:0;top:50%;bottom:0;background:#cde'>次へ</a>"

        fun url(path: String) = "http://127.0.0.1:${server.localPort}$path"

        fun hits(path: String) = counts[path]?.get() ?: 0

        override fun close() {
            server.close()
            listener.join(2_000)
        }
    }
}
