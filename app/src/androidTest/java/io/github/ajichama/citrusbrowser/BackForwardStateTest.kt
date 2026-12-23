package io.github.ajichama.citrusbrowser

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.ajichama.citrusbrowser.legacy.action.SingleAction
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * 次のページへ移ってから戻ると、戻った先のページが前の状態のまま表示されることを確かめる（#125）。
 * 開いた見出し（details）と、ページの中の値が残り、ページを読み込み直さない。
 */
@RunWith(AndroidJUnit4::class)
class BackForwardStateTest {
    @Test(timeout = 120_000)
    fun goingBackKeepsThePageState() = withEngineNavigationFixture { fixture ->
        HtmlServer().use { server ->
            val id = fixture.newTab()
            fixture.onActivity {
                it.setCurrentTab(it.indexOf(id))
                it.loadUrl(fixture.tab(id), server.url("/a"), false)
            }
            awaitTitle(fixture, id, "A", server)

            // 利用者が見出しを開いたのと同じ状態にし、ページの中の値も変えておく。
            fixture.eval(id, "document.getElementById('d').open=true;window.__kept='yes';1")
            // 次のページへ移る。スクリプトでリンクを押すと、利用者の操作と見なされず、戻るときに元のページの履歴が
            // 飛ばされる（Chromium の仕組み）ので、利用者が URL を開いたときと同じ読み込みで移る。
            fixture.onActivity { it.loadUrl(fixture.tab(id), server.url("/b"), false) }
            awaitTitle(fixture, id, "B", server)
            val bfcache = "back/forward cache=" + fixture.ui { fixture.tab(id).mWebView.webSettings.backForwardCacheEnabled }

            // 利用者と同じく、アプリの「戻る」の操作で戻る。
            fixture.run(id, SingleAction.makeInstance(SingleAction.GO_BACK))
            awaitTitle(fixture, id, "A", server)

            val reasons = fixture.eval(id, "JSON.stringify(performance.getEntriesByType('navigation')[0].notRestoredReasons)")
            assertEquals("戻った後に、開いた見出しが閉じています（$bfcache、理由 $reasons）", "true", fixture.eval(id, "String(document.getElementById('d').open)").trim('"'))
            assertEquals("戻った後に、ページの中の値が消えています", "yes", fixture.eval(id, "String(window.__kept)").trim('"'))
            assertEquals("戻ったときに、ページを読み込み直しています", 1, server.hits("/a"))
        }
    }

    private fun awaitTitle(fixture: WebViewEngineNavigationFixture, id: Long, title: String, server: HtmlServer) {
        try {
            fixture.await("題が $title になる", timeout = 20_000) {
                runCatching { fixture.eval(id, "document.title") }.getOrNull()?.trim('"') == title
            }
        } catch (error: AssertionError) {
            val state = runCatching { fixture.eval(id, "location.href+' / '+document.title") }.getOrElse { it.toString() }
            throw AssertionError("題が $title になりません（今のページ: $state、/a の要求 ${server.hits("/a")} 回、/b の要求 ${server.hits("/b")} 回）", error)
        }
    }

    /** 見出しとリンクを持つ2つのページを、通常のキャッシュの見出しで返す小さなサーバー。 */
    private class HtmlServer : AutoCloseable {
        private val server = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        private val counts = ConcurrentHashMap<String, AtomicInteger>()
        private val pages = mapOf(
            "/a" to "<!doctype html><title>A</title><details id=d><summary>見出し</summary><p>本文</p></details>" +
                "<a id=next href=/b>次へ</a>",
            "/b" to "<!doctype html><title>B</title><p>次のページ</p>",
        )
        private val listener = thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) {
                    socket.use {
                        // 要求の見出しを空行まで読み切ってから返す（読み残して閉じると、接続が途中で切れた扱いになる）。
                        val reader = it.getInputStream().bufferedReader()
                        val request = reader.readLine() ?: return@use
                        while (!reader.readLine().isNullOrEmpty()) Unit
                        val path = request.split(' ').getOrNull(1) ?: "/"
                        val body = pages[path]
                        val out = it.getOutputStream()
                        if (body == null) {
                            out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                        } else {
                            counts.getOrPut(path) { AtomicInteger() }.incrementAndGet()
                            val bytes = body.toByteArray()
                            out.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\n" +
                                "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n").toByteArray())
                            out.write(bytes)
                        }
                        out.flush()
                    }
                }
            }
        }

        fun url(path: String) = "http://127.0.0.1:${server.localPort}$path"

        fun hits(path: String) = counts[path]?.get() ?: 0

        override fun close() {
            server.close()
            listener.join(2_000)
        }
    }
}
