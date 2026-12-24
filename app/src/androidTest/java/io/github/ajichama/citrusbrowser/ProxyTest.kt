package io.github.ajichama.citrusbrowser

import android.accessibilityservice.AccessibilityService
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.core.utility.storage.DEFAULT_DOWNLOAD_PATH
import io.github.ajichama.citrusbrowser.core.utility.storage.toDocumentFile
import io.github.ajichama.citrusbrowser.download.core.data.DownloadFile
import io.github.ajichama.citrusbrowser.download.core.data.DownloadFileInfo
import io.github.ajichama.citrusbrowser.download.core.data.DownloadRequest
import io.github.ajichama.citrusbrowser.download.download
import io.github.ajichama.citrusbrowser.download.repository.DownloadsDatabase
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * プロキシを設定しているときに、アプリの通信が直接つながらず、プロキシを通ることを確かめる（#81）。
 * 要求の先は存在しないホスト名（.invalid）なので、プロキシを通ったときだけページが表示される。
 */
@RunWith(AndroidJUnit4::class)
class ProxyTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    /** 起動と同時に開くページと、その後に開くプライベートタブのページ。 */
    @Test(timeout = 60_000)
    fun firstPageAfterStartGoesThroughTheProxy() = withProxy { proxy ->
        withEngineNavigationFixture("http://first.invalid/") { fixture ->
            awaitPage(fixture, fixture.onActivity { it.tabManager.currentTabData.id }, "http://first.invalid/", proxy)

            val before = fixture.ui { fixture.ids() }
            fixture.onActivity { it.openInNewPrivateTab("http://private.invalid/") }
            val privateTab = fixture.adoptNewTabs(before).single()
            assertTrue("プライベートタブではありません（テストの前提）", fixture.ui { fixture.tab(privateTab).mWebView.isPrivate })
            awaitPage(fixture, privateTab, "http://private.invalid/", proxy)
        }
    }

    /** 「裏ではページを止める」を切っているとき、アプリを裏に回しても、動き続けるページの通信はプロキシを通る。 */
    @Test(timeout = 60_000)
    fun pageKeepsUsingTheProxyInTheBackground() = withProxy { proxy ->
        val saved = AppPrefs.pause_web_background.get()
        try {
            AppPrefs.pause_web_background.set(false)
            withEngineNavigationFixture { fixture ->
                val id = fixture.newTab()
                fixture.onActivity { it.setCurrentTab(it.indexOf(id)); it.loadUrl(fixture.tab(id), "http://poll.invalid/", false) }
                fixture.await("ページからのくり返しの要求") { proxy.count("http://poll.invalid/ping") >= 2 }
                instrumentation.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                Thread.sleep(2_500)
                val before = proxy.count("http://poll.invalid/ping")
                Thread.sleep(4_000)
                assertTrue("裏に回した後の要求が、プロキシを通っていません", proxy.count("http://poll.invalid/ping") > before)
            }
        } finally {
            AppPrefs.pause_web_background.set(saved)
        }
    }

    /** ダウンロードはページの部品（WebView）ではなく、アプリ自身の通信で取得する。 */
    @Test(timeout = 60_000)
    fun downloadGoesThroughTheProxy() = withProxy { proxy ->
        val context = instrumentation.targetContext.applicationContext
        val name = "citrus-proxy-${UUID.randomUUID()}.txt"
        val url = "http://file.invalid/$name"
        val database = DownloadsDatabase.createInstance(context)
        val dao = database.downloadsDao()
        var saved: DownloadFileInfo? = null
        try {
            val root = android.net.Uri.parse(DEFAULT_DOWNLOAD_PATH).toDocumentFile(context).uri
            instrumentation.runOnMainSync { context.download(root, DownloadFile(url, name, DownloadRequest(null, "test", null)), null) }
            val end = System.currentTimeMillis() + 20_000
            while (System.currentTimeMillis() < end) {
                saved = runBlocking { dao.getList(0, 20).firstOrNull { it.url == url } }
                if (saved?.state == DownloadFileInfo.STATE_DOWNLOADED) break
                Thread.sleep(200)
            }
            assertTrue("ダウンロードの要求が、プロキシに届いていません", proxy.count(url) > 0)
            assertEquals("ダウンロードが終わっていません", DownloadFileInfo.STATE_DOWNLOADED, saved?.state)
            assertEquals("保存した中身が違います", BODY,
                context.contentResolver.openInputStream(saved!!.root)!!.use { it.readBytes().decodeToString() })
        } finally {
            saved?.let {
                runCatching { context.contentResolver.delete(it.root, null, null) }
                runBlocking { dao.delete(it) }
            }
            database.close()
        }
    }

    private fun awaitPage(fixture: WebViewEngineNavigationFixture, id: Long, url: String, proxy: ProxyServer) {
        fixture.await("$url の表示（プロキシに届いた要求: ${proxy.requests}）", timeout = 15_000) {
            runCatching { fixture.eval(id, "location.href+' '+document.title") }.getOrNull()?.trim('"') == "$url $TITLE"
        }
        assertEquals("$url の要求が、プロキシに1回届いていません", 1, proxy.count(url))
    }

    /** 設定は保存せず、プロセスの中の値だけを変えて最後に戻す。 */
    private fun withProxy(test: (ProxyServer) -> Unit) {
        val enabled = AppPrefs.proxy_set.get()
        val address = AppPrefs.proxy_address.get()
        val https = AppPrefs.proxy_https_set.get()
        try {
            ProxyServer().use { proxy ->
                AppPrefs.proxy_set.set(true)
                AppPrefs.proxy_address.set(proxy.address)
                AppPrefs.proxy_https_set.set(false)
                test(proxy)
            }
        } finally {
            AppPrefs.proxy_set.set(enabled)
            AppPrefs.proxy_address.set(address)
            AppPrefs.proxy_https_set.set(https)
        }
    }

    /** どのホストへの http の要求にも、自分で答えるプロキシ。 */
    private class ProxyServer : AutoCloseable {
        private val server = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val address = "127.0.0.1:${server.localPort}"
        val requests = CopyOnWriteArrayList<String>()
        private val listener = thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { runCatching { socket.use(::respond) } }
            }
        }

        fun count(url: String) = requests.count { it == "GET $url" }

        private fun respond(socket: Socket) {
            val reader = socket.getInputStream().bufferedReader()
            val request = reader.readLine() ?: return
            while (!reader.readLine().isNullOrEmpty()) Unit
            val (method, url) = request.split(' ')
            requests += "$method $url"
            val html = !url.contains("file.invalid")
            val body = when {
                !html -> BODY
                url == "http://poll.invalid/" -> "<title>$TITLE</title><script>setInterval(()=>fetch('/ping'),300)</script>"
                else -> "<title>$TITLE</title>"
            }
            val head = "HTTP/1.1 200 OK\r\nContent-Type: ${if (html) "text/html" else "text/plain"}\r\nCache-Control: no-store\r\n" +
                "Content-Length: ${body.length}\r\nConnection: close\r\n\r\n"
            socket.getOutputStream().run { write((if (method == "HEAD") head else head + body).toByteArray()); flush() }
        }

        override fun close() {
            server.close()
            listener.join(2_000)
        }
    }

    private companion object {
        const val TITLE = "via-proxy"
        const val BODY = "citrus proxy test"
    }
}
