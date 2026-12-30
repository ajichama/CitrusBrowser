package io.github.ajichama.citrusbrowser

import android.os.SystemClock
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.legacy.userjs.UserScript
import io.github.ajichama.citrusbrowser.legacy.userjs.UserScriptDatabase
import io.github.ajichama.citrusbrowser.legacy.webkit.TabType
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import io.github.ajichama.citrusbrowser.webview.WebViewRenderingManager
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/**
 * ページの開き方によらず、始まり・終わり・落ち着いた後のユーザースクリプトが、この順に1回ずつ実行されることを確かめる（#180・#185）。
 * どの開き方も、ファストバックが切・入（件数の上限あり・無制限）で確かめる。1つの開き方で失敗しても続け、失敗をまとめて出す。
 * 戻る・進むで保持していたページを表示したときは、重ねて実行しない。反転表示の指定も、同じ開き方で確かめる。
 */
@RunWith(AndroidJUnit4::class)
class UserScriptOpeningTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val timings = listOf("start", "end", "idle")
    private val wrong = ArrayList<String>()

    private enum class Mode(val fastBack: Boolean, val size: Int) { OFF(false, 5), LIMITED(true, 5), SMALL(true, 2), UNLIMITED(true, 0) }

    @Test(timeout = 90_000) fun openings() = check(Mode.OFF, ::openPages)
    @Test(timeout = 90_000) fun openingsWithFastBack() = check(Mode.LIMITED, ::openPages)
    @Test(timeout = 90_000) fun openingsWithUnlimitedFastBack() = check(Mode.UNLIMITED, ::openPages)

    @Test(timeout = 90_000) fun newTabs() = check(Mode.OFF, ::openTabs)
    @Test(timeout = 90_000) fun newTabsWithFastBack() = check(Mode.LIMITED, ::openTabs)

    @Test(timeout = 90_000) fun restoredTabs() = check(Mode.OFF, ::restoreTabs)
    @Test(timeout = 90_000) fun restoredTabsWithFastBack() = check(Mode.LIMITED, ::restoreTabs)
    @Test(timeout = 90_000) fun restoredTabsWithUnlimitedFastBack() = check(Mode.UNLIMITED, ::restoreTabs)

    @Test(timeout = 90_000) fun serviceWorkerPages() = check(Mode.OFF, ::openServiceWorkerPages)
    @Test(timeout = 90_000) fun serviceWorkerPagesWithFastBack() = check(Mode.LIMITED, ::openServiceWorkerPages)

    @Test(timeout = 90_000) fun backAndForward() = check(Mode.OFF, ::goBackAndForward)
    @Test(timeout = 90_000) fun backAndForwardWithFastBack() = check(Mode.LIMITED, ::goBackAndForward)

    @Test(timeout = 90_000) fun backToTheDiscardedPageWithFastBack() = check(Mode.SMALL, ::goBackToTheDiscardedPage)

    private fun openPages(s: Session) = repeat(2) { count ->
        s.open("/link"); s.expectOnce("読み込み$count")
        s.replacePage("/link") { s.fixture.ui { s.fixture.tab(s.id).mWebView.reload() } }
        s.expectOnce("再読み込み$count")
        for ((path, name) in listOf("/link" to "リンク", "/get" to "フォーム（GET）", "/post" to "フォーム（POST）",
            "/script" to "スクリプトでの移動", "/redirected" to "転送のリンク")) {
            s.open(path); s.tap(); s.awaitPage("/next"); s.expectOnce("$name$count")
        }
        s.open("/slow"); s.expectOnce("ゆっくり届くページ$count")
        s.open("/rewrite"); s.expectOnce("アドレスを書き換えるページ$count")
        s.fixture.openSettingsAndReturn()
        s.open("/link"); s.expectOnce("設定から戻った後$count")
    }

    private fun openTabs(s: Session) {
        for ((path, name) in listOf("/blank" to "新しいタブのリンク", "/popup" to "ポップアップ", "/late" to "空のページから移るポップアップ")) {
            repeat(4) { count ->
                s.select()
                s.open(path)
                val before = s.fixture.ui { s.fixture.ids() }
                s.tap()
                s.fixture.await("$name のタブ") { s.fixture.ui { s.fixture.ids().size } > before.size }
                val tab = s.of(s.fixture.adoptNewTabs(before).single())
                tab.awaitPage("/next"); tab.expectOnce("$name$count")
            }
        }
        repeat(2) { count ->
            val before = s.fixture.ui { s.fixture.ids() }
            s.fixture.onActivity { it.openInBackground(s.server.url("/next"), TabType.WINDOW) }
            val tab = s.of(s.fixture.adoptNewTabs(before).single())
            tab.awaitPage("/next"); tab.expectOnce("裏のタブ$count")
            val beforePrivate = s.fixture.ui { s.fixture.ids() }
            s.fixture.onActivity { it.openInNewPrivateTab(s.server.url("/next")) }
            val privateTab = s.of(s.fixture.adoptNewTabs(beforePrivate).single())
            privateTab.awaitPage("/next"); privateTab.expectOnce("プライベートタブ$count")
        }
    }

    private fun restoreTabs(s: Session) {
        for (path in listOf("/link", "/slow", "/rewrite")) {
            s.open(path)
            repeat(2) { count -> s.fixture.recreate(); s.awaitPage(path); s.expectOnce("復元 $path$count") }
        }
        s.open("/link")
        s.fixture.recreate()
        s.awaitPage("/link")
        s.tap(); s.awaitPage("/next"); s.expectOnce("復元の後のリンク")
    }

    private fun openServiceWorkerPages(s: Session) {
        s.open("/register")
        s.fixture.await("Service Worker の準備") { s.value("window.__worker") == "ready" }
        repeat(6) { count ->
            s.open("/link"); s.expectOnce("Service Worker のページ$count")
            s.tap(); s.awaitPage("/next"); s.expectOnce("Service Worker のページのリンク$count")
        }
    }

    /** 保持していたページには重ねて実行しない。端末のキーでの「戻る」は BackForwardStateTest で確かめる。 */
    private fun goBackAndForward(s: Session) {
        for (path in listOf("/link", "/rewrite", "/pushed")) {
            // 読み込みの後に、ページのスクリプトが別のアドレスへ変えた（pushState）ページにも戻る。
            s.open(if (path == "/pushed") "/link" else path)
            if (path == "/pushed") s.fixture.eval(s.id, "history.pushState(null,'','/pushed')")
            s.expectOnce("戻る前 $path")
            s.tap(); s.awaitPage("/next"); s.expectOnce("進んだ先 $path")
            repeat(2) { count ->
                s.fixture.onActivity { s.fixture.tab(s.id).mWebView.goBack() }
                s.awaitPage(path); Thread.sleep(700); s.expectOnce("戻ったページ $path$count")
                s.fixture.onActivity { s.fixture.tab(s.id).mWebView.goForward() }
                s.awaitPage("/next"); Thread.sleep(700); s.expectOnce("進んだページ $path$count")
            }
        }
    }

    /** 残すページの数の上限を超えて捨てたページへ戻ると、新しい WebView で開き直すので、もう一度実行する。 */
    private fun goBackToTheDiscardedPage(s: Session) {
        s.open("/chain"); s.expectOnce("1つ目")
        s.tap(); s.awaitPage("/link"); s.expectOnce("2つ目")
        s.tap(); s.awaitPage("/next"); s.expectOnce("3つ目")
        for (path in listOf("/link", "/chain")) {
            s.fixture.onActivity { s.fixture.tab(s.id).mWebView.goBack() }
            s.awaitPage(path); Thread.sleep(700); s.expectOnce("戻ったページ $path")
        }
    }

    private fun check(mode: Mode, scenario: (Session) -> Unit) {
        val app = instrumentation.targetContext.applicationContext
        val database = UserScriptDatabase(app)
        val savedEnabled = AppPrefs.userjs_enable.get()
        val savedFastBack = AppPrefs.fast_back.get()
        val savedSize = AppPrefs.fast_back_cache_size.get()
        val savedRendering = AppPrefs.rendering.get()
        val scripts = timings.map { timing ->
            // 終わりのスクリプトは、時点を指定しないとき（既定）で確かめる。
            val runAt = if (timing == "end") "" else "// @run-at document-$timing\n"
            UserScript("// ==UserScript==\n// @name citrus-test\n// @include http://127.0.0.1*\n$runAt// ==/UserScript==\nwindow.__runs=(window.__runs||'')+'[$timing]';")
        } + UserScript("// ==UserScript==\n// @name citrus-test\n// @include http://127.0.0.1*\n// @run-at document-start\n// @unwrap\n// ==/UserScript==\n" +
            // 囲まずに実行するスクリプトの宣言は、ページ全体で使える。始まりのものは、終わりのスクリプトより前に動く。
            "let citrusUnwrapped=/end|idle/.test(window.__runs||'')?'after':'before';") +
            // 囲まずに実行する終わりのスクリプトも、落ち着いた後のスクリプトより前に動く（#185）。
            UserScript("// ==UserScript==\n// @name citrus-test\n// @include http://127.0.0.1*\n// @run-at document-end\n// @unwrap\n// ==/UserScript==\n" +
                "let citrusUnwrappedEnd=(window.__runs||'').indexOf('[idle]')<0?'before':'after';")
        fun save() = AppPrefs.commit(app, AppPrefs.userjs_enable, AppPrefs.fast_back, AppPrefs.fast_back_cache_size, AppPrefs.rendering)
        try {
            scripts.forEach { database.add(it) }
            AppPrefs.userjs_enable.set(true)
            AppPrefs.fast_back.set(mode.fastBack)
            AppPrefs.fast_back_cache_size.set(mode.size)
            AppPrefs.rendering.set(WebViewRenderingManager.RENDERING_INVERT)
            save()
            withEngineNavigationFixture { fixture ->
                Server().use { server ->
                    val session = Session(fixture, server, fixture.newTab())
                    session.select()
                    fixture.reapplyPreferences()
                    scenario(session)
                }
            }
            assertEquals("ユーザースクリプトの実行が1回ずつではない開き方があります", emptyList<String>(), wrong)
        } finally {
            scripts.forEach { database.delete(it) }
            database.close()
            AppPrefs.userjs_enable.set(savedEnabled)
            AppPrefs.fast_back.set(savedFastBack)
            AppPrefs.fast_back_cache_size.set(savedSize)
            AppPrefs.rendering.set(savedRendering)
            save()
        }
    }

    private inner class Session(val fixture: WebViewEngineNavigationFixture, val server: Server, val id: Long) {
        fun of(id: Long) = Session(fixture, server, id)

        fun select() = fixture.onActivity { it.setCurrentTab(it.indexOf(id)) }

        fun value(expression: String) = fixture.eval(id, "String($expression)").trim('"')

        fun open(path: String) = replacePage(path) { fixture.onActivity { it.loadUrl(fixture.tab(id), server.url(path), false) } }

        /** 同じアドレスを続けて開くと前のページと見分けられないので、前のページに印を付け、入れ替わるまで待つ。 */
        fun replacePage(path: String, action: () -> Unit) {
            fixture.eval(id, "window.__old=1")
            action()
            // ページが入れ替わる間に聞いた値は返らないことがあるので、聞き直す。
            fixture.await("$path への入れ替わり", timeout = 15_000) { runCatching { value("window.__old") }.getOrNull() == "undefined" }
            awaitPage(path)
        }

        fun awaitPage(path: String) = try {
            fixture.await("$path の表示", timeout = 15_000) {
                runCatching { value("location.pathname+document.readyState") }.getOrNull() == path + "complete" && fixture.ui { !fixture.tab(id).isInPageLoad }
            }
        } catch (error: AssertionError) {
            // 移動しなかったのか、移動したのに確かめられなかったのかを、記録から見分ける。
            val page = runCatching { value("location.pathname+' '+document.readyState") }.getOrElse { "返事なし（${it.javaClass.simpleName}）" }
            val state = fixture.ui { fixture.tab(id).run { "タブの URL=$url 読み込み中=$isInPageLoad" } }
            throw AssertionError("${error.message}: ページ=$page $state サーバーへの最後の要求=${server.lastPath}", error)
        }

        fun expectOnce(name: String) {
            val limit = SystemClock.uptimeMillis() + 2_000
            while (SystemClock.uptimeMillis() < limit && timings.any { !value("window.__runs").contains("[$it]") }) Thread.sleep(50)
            // 遅れて重ねて実行されないかも見る。
            Thread.sleep(150)
            val runs = value("window.__runs")
            if (timings.any { runs.split("[$it]").size != 2 }) wrong += "$name: $runs"
            // 終わりのスクリプトで用意したものを、落ち着いた後のスクリプトで使えるよう、この順に動く（#185）。
            else if (runs != timings.joinToString("") { "[$it]" }) wrong += "$name: 順序 $runs"
            value("typeof citrusUnwrapped=='string'?citrusUnwrapped:'none'").let {
                if (it != "before") wrong += "$name: 始まりの @unwrap のスクリプト $it"
            }
            value("typeof citrusUnwrappedEnd=='string'?citrusUnwrappedEnd:'none'").let {
                if (it != "before") wrong += "$name: 終わりの @unwrap のスクリプト $it"
            }
            // 重ねて実行しないために途中で止めたことを、ページのエラーとして知らせない。
            value("window.__errors").let { if (it.isNotEmpty()) wrong += "$name: ページにエラーの通知 $it" }
            // ページ自身のエラーは、今までどおり届く。
            val reported = value("(function(){var before=window.__errors;dispatchEvent(new ErrorEvent('error',{message:'probe'}));" +
                "var reported=window.__errors!=before;window.__errors=before;return reported})()")
            if (reported != "true") wrong += "$name: ページのエラーの通知が届かない"
            // 反転表示で画像の色を元に戻す指定も、同じ通知で当てている。
            if (value("!!document.getElementById('citrusbrowser_invert_mode')") != "true") wrong += "$name: 反転表示の指定なし"
        }

        /** 利用者と同じく、画面の下の半分に置いたリンクやボタンを指で押す。 */
        fun tap() {
            fixture.await("画面が操作を受け取れる") { fixture.onActivity { it.hasWindowFocus() } }
            Thread.sleep(150)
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
    }

    private class Server : AutoCloseable {
        private val server = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        private val area = "style='position:fixed;left:0;top:50%;width:100%;height:50%;background:#cde'"
        private val pages = mapOf(
            "/link" to page("<a href=/next $area>次へ</a>"),
            "/chain" to page("<a href=/link $area>次へ</a>"),
            "/next" to page("<p>次のページ"),
            "/redirected" to page("<a href=/redirect $area>次へ</a>"),
            "/get" to page("<form action=/next><button $area>送る</button></form>"),
            "/post" to page("<form action=/next method=post><input name=q value=1><button $area>送る</button></form>"),
            "/script" to page("<button $area onclick=\"location.href='/next'\">次へ</button>"),
            "/blank" to page("<a href=/next target=_blank $area>次へ</a>"),
            "/popup" to page("<button $area onclick=\"window.open('/next')\">開く</button>"),
            "/late" to page("<button $area onclick=\"var w=window.open('about:blank');setTimeout(function(){w.location.href='/next'},300)\">開く</button>"),
            // 読み込みの間に、自分のアドレスを書き換えるページ。
            "/rewrite" to page("<script>history.replaceState(null,'','/rewrite?'+Math.random())</script><a href=/next $area>次へ</a>"),
            "/slow" to page("<p>" + "本文".repeat(2_000)),
            "/register" to page("<script>navigator.serviceWorker.register('/worker.js').then(function(){return navigator.serviceWorker.ready})" +
                ".then(function(){window.__worker='ready'},function(error){window.__worker=String(error)})</script>"),
            "/worker.js" to "self.addEventListener('fetch',function(event){event.respondWith(fetch(event.request))});" +
                "self.addEventListener('activate',function(event){event.waitUntil(clients.claim())});",
        )
        /** 最後に届いた、ページの要求。 */
        @Volatile var lastPath = ""
            private set
        private val listener = thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { runCatching { socket.use(::answer) } }
            }
        }

        private fun page(body: String) = "<!doctype html><meta name=viewport content='width=device-width'><title>試験</title>" +
            "<script>window.__errors='';addEventListener('error',function(e){window.__errors+=e.message+' '})</script>$body"

        private fun answer(socket: java.net.Socket) {
            val reader = socket.getInputStream().bufferedReader()
            val path = (reader.readLine() ?: return).split(' ')[1].substringBefore('?')
            if (path in pages || path == "/redirect") lastPath = path
            var length = 0
            while (true) {
                val header = reader.readLine()
                if (header.isNullOrEmpty()) break
                if (header.startsWith("Content-Length:", true)) length = header.substringAfter(':').trim().toInt()
            }
            repeat(length) { reader.read() }
            val output = socket.getOutputStream()
            if (path == "/redirect") {
                output.write("HTTP/1.1 302 Found\r\nLocation: /next\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                return
            }
            val body = pages[path].orEmpty().toByteArray()
            val type = if (path.endsWith(".js")) "text/javascript" else "text/html; charset=utf-8"
            output.write("HTTP/1.1 ${if (path in pages) "200 OK" else "404 Not Found"}\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
            val first = if (path == "/slow") 200 else body.size
            output.write(body, 0, first)
            output.flush()
            if (path == "/slow") Thread.sleep(700)
            output.write(body, first, body.size - first)
            output.flush()
        }

        fun url(path: String) = "http://127.0.0.1:${server.localPort}$path"

        override fun close() {
            server.close()
            listener.join(2_000)
        }
    }
}
