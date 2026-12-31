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
import io.github.ajichama.citrusbrowser.ui.settings.PreferenceConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.lang.ref.WeakReference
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

    /** 起動し直して復元したページも、次のページから戻ったときに残っている（#165）。 */
    @Test(timeout = 90_000)
    fun goingBackKeepsTheRestoredPageWithFastBack() = withFastBack(true, 5) {
        withPages { fixture, server, id ->
            open(fixture, server, id, "/a", "A")
            fixture.recreate()
            awaitPage(fixture, server, id, "/a", "A")
            fixture.ui { fixture.tab(id).mWebView.webSettings.backForwardCacheEnabled = false }
            fixture.eval(id, "document.getElementById('d').open=true;window.__kept='yes';1")
            tapLink(fixture, id)
            awaitPage(fixture, server, id, "/b", "B")
            goBack(fixture, server, id)
            assertEquals("戻った後に、開いた見出しが閉じています", "true", fixture.eval(id, "String(document.getElementById('d').open)").trim('"'))
            assertEquals("戻った後に、ページの中の値が消えています", "yes", fixture.eval(id, "String(window.__kept)").trim('"'))
        }
    }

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
    private fun checkUserScripts(fastBack: Boolean) = withUserScripts(fastBack) { fixture, server, id ->
        open(fixture, server, id, "/a", "A")
        val runs = awaitUserScripts(fixture, id)
        tapLink(fixture, id)
        awaitPage(fixture, server, id, "/b", "B")
        goBack(fixture, server, id)
        Thread.sleep(1_000)
        assertEquals("戻ったときに、ページを読み込み直しています", 1, server.hits("/a"))
        assertEquals("戻ったときに、同じページへユーザースクリプトを重ねて実行しています", runs, userScriptRuns(fixture, id))
    }

    /**
     * 次のページの DOMContentLoaded の通知が、戻った後に届いても、戻った先のページで重ねて実行しない。
     * 小さなページでは、読み込みの終わりより後に通知が届くので、すぐに戻ると起きる（#185）。届く時機は選べないので、通知の受け口を直接呼ぶ。
     */
    @Test(timeout = 60_000)
    fun lateNoticeOfTheNextPageDoesNotRunScriptsAgain() = withUserScripts(false) { fixture, server, id ->
        open(fixture, server, id, "/a", "A")
        val runs = awaitUserScripts(fixture, id)
        tapLink(fixture, id)
        awaitPage(fixture, server, id, "/b", "B")
        awaitUserScripts(fixture, id)
        goBack(fixture, server, id)
        fixture.ui {
            val page = fixture.tab(id).mWebView.webView
            page.javaClass.getMethod("onDomContentLoaded").invoke(page)
        }
        Thread.sleep(500)
        assertEquals("戻ったときに、ページを読み込み直しています", 1, server.hits("/a"))
        assertEquals("遅れて届いた通知で、ユーザースクリプトを重ねて実行しています", runs, userScriptRuns(fixture, id))
    }

    /** 始まりが通知される前に読み込みが済む小さなページでも、読み込みの途中のページでも、3つの時点のスクリプトを1回ずつ実行する。 */
    @Test(timeout = 60_000)
    fun userScriptsRunAtEveryTimingOnSmallAndSlowPages() = withUserScripts(fastBack = false) { fixture, server, id ->
        for ((path, title) in listOf("/slow" to "SLOW", "/a" to "A", "/b" to "B")) {
            open(fixture, server, id, path, title)
            val runs = awaitUserScripts(fixture, id)
            for (timing in listOf("document-start", "document-end", "document-idle")) {
                assertEquals("$path で、$timing のユーザースクリプトの実行が1回ではありません（$runs）", 2, runs.split("[$timing]").size)
            }
        }
    }

    /** 転送（リダイレクト）で開いた小さなページを、保持していたページと取り違えず、始まりのユーザースクリプトも実行する。 */
    @Test(timeout = 90_000)
    fun userScriptsRunOnRedirectedPages() = withUserScripts(fastBack = false) { fixture, server, id ->
        val missed = (1..15).mapNotNull { count ->
            open(fixture, server, id, "/a", "A")
            open(fixture, server, id, "/go", "B", expectedPath = "/b")
            val runs = awaitUserScripts(fixture, id)
            if (runs.contains("document-start")) null else "${count}回目 $runs"
        }
        assertEquals("転送で開いたページで、始まりのユーザースクリプトが実行されていません", emptyList<String>(), missed)
    }

    /** 広告ブロックの一覧が更新されて、画像などのメモリのキャッシュを消しても（#70）、保持していたページは残る。 */
    @Test(timeout = 60_000)
    fun adBlockListUpdateKeepsThePreviousPage() = withFastBack(false, 5) {
        withPages { fixture, server, id ->
            open(fixture, server, id, "/a", "A")
            fixture.eval(id, "window.__kept='yes';1")
            tapLink(fixture, id)
            awaitPage(fixture, server, id, "/b", "B")
            fixture.onActivity { it.onAdBlockListUpdate() }
            Thread.sleep(500)
            goBack(fixture, server, id)
            assertEquals("戻った後に、ページの中の値が消えています", "yes", fixture.eval(id, "String(window.__kept)").trim('"'))
            assertEquals("戻ったときに、ページを読み込み直しています", 1, server.hits("/a"))
        }
    }

    /** 設定の画面から戻った後も、保持していたページは残る。同じ値の書き込みでも、WebView が捨てる設定がある（Cookie の許可）。 */
    @Test(timeout = 60_000)
    fun returningFromSettingsKeepsThePreviousPage() = withFastBack(false, 5) {
        withPages { fixture, server, id ->
            open(fixture, server, id, "/a", "A")
            fixture.eval(id, "window.__kept='yes';1")
            tapLink(fixture, id)
            awaitPage(fixture, server, id, "/b", "B")
            fixture.openSettingsAndReturn()
            goBack(fixture, server, id)
            assertEquals("戻った後に、ページの中の値が消えています", "yes", fixture.eval(id, "String(window.__kept)").trim('"'))
            assertEquals("戻ったときに、ページを読み込み直しています", 1, server.hits("/a"))
        }
    }

    /** 戻ってから別のリンクを開くと、進む側のページは二度と表示しない。その WebView を残さない（#226）。 */
    @Test(timeout = 60_000)
    fun discardedForwardPageIsReleasedWithUnlimitedFastBack() = withFastBack(true, 0) { assertDiscardedForwardPageIsReleased() }

    @Test(timeout = 60_000)
    fun discardedForwardPageIsReleasedWithLimitedFastBack() = withFastBack(true, 5) { assertDiscardedForwardPageIsReleased() }

    private fun assertDiscardedForwardPageIsReleased() = withPages { fixture, server, id ->
        open(fixture, server, id, "/a", "A")
        tapLink(fixture, id)
        awaitPage(fixture, server, id, "/b", "B")
        val discarded = fixture.ui { WeakReference(fixture.tab(id).mWebView.webView) }
        goBack(fixture, server, id)
        tapLink(fixture, id)
        awaitPage(fixture, server, id, "/b", "B")
        assertTrue("新しいページが、捨てたはずの WebView に出ています", fixture.ui { fixture.tab(id).mWebView.webView !== discarded.get() })
        assertEquals("捨てたページの WebView がメモリに残っています", 0, countRetained(listOf(discarded)))
    }

    /**
     * リンクの先がダウンロードだったときは、そのために開いたページを片付ける。片付けたページが残すページの数に入ったままだと、
     * 前のページが早く捨てられ、戻ったときに読み込み直す（#226）。
     */
    @Test(timeout = 60_000)
    fun downloadDoesNotUseUpTheKeptPages() = withFastBack(true, 3) {
        val saved = AppPrefs.download_action.get()
        AppPrefs.download_action.set(PreferenceConstants.DOWNLOAD_DO_NOTHING)
        try {
            withPages { fixture, server, id ->
                open(fixture, server, id, "/a", "A")
                fixture.eval(id, "window.__kept='yes';1")
                open(fixture, server, id, "/l", "L")
                tapLink(fixture, id)
                fixture.await("ダウンロードの要求") { server.hits("/file") > 0 }
                awaitPage(fixture, server, id, "/l", "L")
                open(fixture, server, id, "/b", "B")
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                awaitPage(fixture, server, id, "/l", "L")
                goBack(fixture, server, id)
                assertEquals("戻った後に、ページの中の値が消えています", "yes", fixture.eval(id, "String(window.__kept)").trim('"'))
            }
        } finally {
            AppPrefs.download_action.set(saved)
        }
    }

    /** 次のページの応答を待っている間に戻っても、保持していたページが読み込み中のままにならない。 */
    @Test(timeout = 60_000)
    fun goingBackWhileTheNextPageIsPendingShowsTheKeptPage() = withFastBack(false, 5) {
        withPages { fixture, server, id ->
            open(fixture, server, id, "/a", "A")
            fixture.eval(id, "window.__kept='yes';1")
            tapLink(fixture, id)
            awaitPage(fixture, server, id, "/b", "B")
            fixture.onActivity { it.loadUrl(fixture.tab(id), server.url("/wait"), false) }
            fixture.await("次のページの要求") { server.hits("/wait") == 1 }
            goBack(fixture, server, id)
            assertEquals("戻った後に、ページの中の値が消えています", "yes", fixture.eval(id, "String(window.__kept)").trim('"'))
            assertEquals("戻ったときに、ページを読み込み直しています", 1, server.hits("/a"))
        }
    }

    /** ファストバックで戻った後に、裏に残ったページの読み込みが終わっても、表のページへ重ねて実行しない。 */
    @Test(timeout = 60_000)
    fun pageLeftLoadingDoesNotRunUserScriptsOnTheShownPage() = withUserScripts(fastBack = true) { fixture, server, id ->
        open(fixture, server, id, "/s", "S")
        val runs = awaitUserScripts(fixture, id)
        tapLink(fixture, id)
        fixture.await("次のページの読み込みの始まり") { server.hits("/slow") == 1 && fixture.ui { fixture.tab(id).url } == server.url("/slow") }
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        Thread.sleep(4_000)
        assertEquals("戻ったページではありません（テストの前提）", "S", fixture.eval(id, "document.title").trim('"'))
        assertEquals("裏のページの読み込みの終わりで、表のページへユーザースクリプトを重ねて実行しています", runs, userScriptRuns(fixture, id))
    }

    /** 同じページの中の移動（#）では、ファストバックでも別のページとして開かず、ページの状態を保つ。 */
    @Test(timeout = 60_000)
    fun linkInsideThePageKeepsTheSamePageWithFastBack() = withFastBack(true, 5) {
        withPages { fixture, server, id ->
            open(fixture, server, id, "/h", "H")
            fixture.eval(id, "window.__kept='yes';1")
            tapLink(fixture, id)
            fixture.await("ページの中の移動") { fixture.eval(id, "location.hash").trim('"') == "#sec" }
            Thread.sleep(500)
            assertEquals("ページの中の移動で、ページの中の値が消えています", "yes", fixture.eval(id, "String(window.__kept)").trim('"'))
            assertEquals("ページの中の移動で、ページを要求しています", 1, server.hits("/h"))
        }
    }

    private fun userScriptRuns(fixture: WebViewEngineNavigationFixture, id: Long) = fixture.eval(id, "String(window.__runs)")

    private fun awaitUserScripts(fixture: WebViewEngineNavigationFixture, id: Long): String {
        fixture.await("ユーザースクリプトの実行") { userScriptRuns(fixture, id).contains("document-idle") }
        Thread.sleep(300)
        return userScriptRuns(fixture, id)
    }

    /** 3つの時点（始まり・終わり・落ち着いた後）で実行の記録を足すユーザースクリプトを入れて試す。 */
    private fun withUserScripts(fastBack: Boolean, test: (WebViewEngineNavigationFixture, HtmlServer, Long) -> Unit) = withFastBack(fastBack, 5) {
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
                test(fixture, server, id)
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

    private fun withPages(test: (WebViewEngineNavigationFixture, HtmlServer, Long) -> Unit) = withEngineNavigationFixture { fixture ->
        HtmlServer().use { server ->
            val id = fixture.newTab()
            fixture.onActivity { it.setCurrentTab(it.indexOf(id)) }
            test(fixture, server, id)
        }
    }

    private fun open(fixture: WebViewEngineNavigationFixture, server: HtmlServer, id: Long, path: String, title: String, expectedPath: String = path) {
        fixture.onActivity { it.loadUrl(fixture.tab(id), server.url(path), false) }
        awaitPage(fixture, server, id, expectedPath, title)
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
        private val pages = mapOf("/a" to page("A", "/b"), "/b" to page("B", "/a"), "/h" to page("H", "#sec"),
            "/s" to page("S", "/slow"), "/slow" to page("SLOW", "/a"), "/l" to page("L", "/file"))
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
                            if (path == "/wait") Thread.sleep(5_000)
                            if (path == "/file") {
                                write("HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Disposition: attachment; filename=a.bin\r\nContent-Length: 1\r\nConnection: close\r\n\r\nx".toByteArray())
                                return@use
                            }
                            if (path == "/go") {
                                write("HTTP/1.1 302 Found\r\nLocation: /b\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                                return@use
                            }
                            write(("HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\n" +
                                "Content-Length: ${body?.size ?: 0}\r\nConnection: close\r\n\r\n").toByteArray())
                            if (path == "/slow" && body != null) {
                                // 読み込みの途中で戻れるように、残りを遅らせる。
                                write(body, 0, body.size / 2)
                                flush()
                                Thread.sleep(2_000)
                                write(body, body.size / 2, body.size - body.size / 2)
                            } else {
                                body?.let(::write)
                            }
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
