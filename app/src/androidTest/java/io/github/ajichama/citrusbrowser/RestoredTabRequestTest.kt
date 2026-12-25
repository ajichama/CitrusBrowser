package io.github.ajichama.citrusbrowser

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * 復元したタブが、設定した UserAgent で1回だけページを要求することを、サーバーに届いた要求で確かめる。
 * 復元の後に設定を引き継ぐと、変える前の UserAgent で要求してから読み直していた。
 */
@RunWith(AndroidJUnit4::class)
class RestoredTabRequestTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext

    @Test fun restoredTab() = check(fastBack = false, size = 5)
    @Test fun restoredTabWithFastBack() = check(fastBack = true, size = 5)
    @Test fun restoredTabWithUnlimitedFastBack() = check(fastBack = true, size = 0)

    private fun check(fastBack: Boolean, size: Int) {
        val savedFastBack = AppPrefs.fast_back.get()
        val savedSize = AppPrefs.fast_back_cache_size.get()
        val savedUserAgent = AppPrefs.user_agent.get()
        fun save() = AppPrefs.commit(app, AppPrefs.fast_back, AppPrefs.fast_back_cache_size, AppPrefs.user_agent)
        val userAgents = CopyOnWriteArrayList<String>()
        ServerSocket(0, 16, InetAddress.getByName("127.0.0.1")).use { server ->
            thread(isDaemon = true) { serve(server, userAgents) }
            try {
                AppPrefs.fast_back.set(fastBack)
                AppPrefs.fast_back_cache_size.set(size)
                AppPrefs.user_agent.set(USER_AGENT)
                save()
                withEngineNavigationFixture { fixture ->
                    val id = fixture.newTab()
                    fixture.onActivity { it.setCurrentTab(it.indexOf(id)) }
                    fixture.reapplyPreferences()
                    fixture.onActivity { it.loadUrl(fixture.tab(id), "http://127.0.0.1:${server.localPort}/page", false) }
                    awaitRequests(fixture, "開いたページの要求", userAgents)
                    repeat(2) {
                        userAgents.clear()
                        fixture.recreate()
                        awaitRequests(fixture, "復元したページの要求", userAgents)
                    }
                }
            } finally {
                AppPrefs.fast_back.set(savedFastBack)
                AppPrefs.fast_back_cache_size.set(savedSize)
                AppPrefs.user_agent.set(savedUserAgent)
                save()
            }
        }
    }

    private fun awaitRequests(fixture: WebViewEngineNavigationFixture, name: String, userAgents: List<String>) {
        fixture.await(name) { userAgents.isNotEmpty() }
        // 読み直しの要求が遅れて届かないかも見る。
        Thread.sleep(1_500)
        assertEquals(name, listOf(USER_AGENT), userAgents.toList())
    }

    private fun serve(server: ServerSocket, userAgents: MutableList<String>) {
        while (!server.isClosed) {
            val socket = runCatching { server.accept() }.getOrNull() ?: return
            thread(isDaemon = true) {
                runCatching {
                    socket.use {
                        val lines = generateSequence(it.getInputStream().bufferedReader()::readLine).takeWhile(String::isNotEmpty).toList()
                        if (lines.first().split(' ')[1] == "/page") {
                            userAgents += lines.first { line -> line.startsWith("User-Agent:", true) }.substringAfter(':').trim()
                        }
                        val body = "<!doctype html><title>試験</title><p>本文".toByteArray()
                        it.getOutputStream().write(("HTTP/1.1 200 OK\r\nCache-Control: no-store\r\nContent-Type: text/html; charset=utf-8\r\n" +
                            "Content-Length: ${body.size}\r\nConnection: close\r\n\r\n").toByteArray() + body)
                    }
                }
            }
        }
    }

    private companion object {
        const val USER_AGENT = "CitrusRestoredTabTest"
    }
}
