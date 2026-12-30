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

import android.webkit.CookieManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import io.github.ajichama.citrusbrowser.legacy.action.SingleAction
import io.github.ajichama.citrusbrowser.search.presentation.search.SearchActivity
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import io.github.ajichama.citrusbrowser.webview.PrivateBrowsing
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetAddress
import java.net.ServerSocket
import java.util.Collections
import java.util.concurrent.Executors

/**
 * 操作で入にしたプライベートモードが、タブを切り替えても、設定の画面から戻っても、新しいタブを開いても続くことを、
 * サーバーに届く Cookie と、ページから見える保存領域で確かめる。
 */
@RunWith(AndroidJUnit4::class)
class PrivateModeStateTest {
    @Test(timeout = 90_000)
    fun privateModeSwitchedByActionIsKept() = Server().use { server ->
        val cookies = CookieManager.getInstance()
        withEngineNavigationFixture { fixture ->
            val saved = listOf(AppPrefs.accept_cookie, AppPrefs.accept_cookie_private, AppPrefs.private_mode, AppPrefs.web_dom_db).map { it to it.get() }
            val seen = ArrayList<String>()
            fun visit(step: String, id: Long) {
                fixture.onActivity { it.setCurrentTab(it.indexOf(id)); it.loadUrl(fixture.tab(id), server.url(step), false) }
                fixture.await("$step の表示") { fixture.eval(id, "document.title") == "\"$step\"" }
                val storage = fixture.eval(id, "(function(){try{return !!window.localStorage}catch(e){return false}})()")
                seen += "$step Cookie=${server.cookies[step]} 保存領域=$storage"
            }
            try {
                AppPrefs.accept_cookie.set(true)
                AppPrefs.accept_cookie_private.set(false)
                AppPrefs.private_mode.set(false)
                AppPrefs.web_dom_db.set(true)
                fixture.reapplyPreferences()
                cookies.setCookie(server.url(""), "$NAME=1")
                val first = fixture.newTab()
                val second = fixture.newTab()
                visit("before", first)
                fixture.onActivity { it.isPrivateMode = true }
                visit("on", first)
                visit("switched", second)
                fixture.reapplyPreferences()
                visit("settings", second)
                visit("newtab", fixture.newTab())
                // 端末のダークテーマの切り替えなどで、画面が作り直されたとき。
                fixture.recreate()
                visit("recreated", second)
                assertEquals("プライベートモードの表示", true, fixture.onActivity { it.isPrivateMode })
                fixture.onActivity { it.isPrivateMode = false }
                visit("off", first)
            } finally {
                saved.forEach { (pref, value) -> pref.set(value) }
                fixture.onActivity { it.isPrivateMode = AppPrefs.private_mode.get() }
                fixture.reapplyPreferences()
                cookies.setCookie(server.url(""), "$NAME=; Max-Age=0")
            }
            val normal = "Cookie=true 保存領域=true"
            val private = "Cookie=false 保存領域=false"
            assertEquals(
                listOf("before $normal", "on $private", "switched $private", "settings $private", "newtab $private", "recreated $private", "off $normal"),
                seen,
            )
        }
    }

    /** 検索の画面を実際の操作で開き、検索した語を履歴に残すかの指定が、正しく渡っているかを見る。 */
    @Test(timeout = 90_000)
    fun searchWordsAreNotKeptInPrivateModeAndPrivateTabs() = withEngineNavigationFixture { fixture ->
        val savedType = AppPrefs.searchSuggestType.get()
        val seen = ArrayList<String>()
        fun openSearch(step: String, id: Long) {
            fixture.onActivity { it.setCurrentTab(it.indexOf(id)) }
            fixture.run(id, SingleAction.makeInstance(SingleAction.SHOW_SEARCHBOX))
            var screen: SearchActivity? = null
            fixture.await("検索の画面") {
                screen = fixture.ui {
                    ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).filterIsInstance<SearchActivity>().firstOrNull()
                }
                screen != null
            }
            seen += "$step=" + fixture.ui { screen!!.intent.getBooleanExtra(SearchActivity.EXTRA_SAVE_QUERY, true) }
            fixture.ui { screen!!.finish() }
            fixture.await("ブラウザの画面へ戻る") { fixture.onActivity { it.hasWindowFocus() } }
        }
        try {
            // 候補の取得（通信）を止める。
            AppPrefs.searchSuggestType.set(SUGGEST_NONE)
            val id = fixture.newTab()
            openSearch("通常", id)
            fixture.onActivity { it.isPrivateMode = true }
            openSearch("プライベートモード", id)
            fixture.onActivity { it.isPrivateMode = false }
            openSearch("戻した後", id)
            val expected = mutableListOf("通常=true", "プライベートモード=false", "戻した後=true")
            if (PrivateBrowsing.isSupported()) {
                val before = fixture.ids()
                fixture.onActivity { it.openInNewPrivateTab("about:blank") }
                openSearch("プライベートタブ", fixture.adoptNewTabs(before).single())
                expected += "プライベートタブ=false"
            }
            assertEquals(expected, seen)
        } finally {
            AppPrefs.searchSuggestType.set(savedType)
            fixture.onActivity { it.isPrivateMode = AppPrefs.private_mode.get() }
        }
    }

    /** 届いた要求に、試験用の Cookie が付いていたかを覚える。 */
    private class Server : AutoCloseable {
        private val server = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        private val workers = Executors.newCachedThreadPool()
        val cookies: MutableMap<String, Boolean> = Collections.synchronizedMap(HashMap())
        fun url(path: String) = "http://127.0.0.1:${server.localPort}/$path"

        init {
            workers.execute { while (!server.isClosed) runCatching { server.accept() }.onSuccess { workers.execute { runCatching { serve(it) } } } }
        }

        private fun serve(socket: java.net.Socket) = socket.use {
            val reader = it.getInputStream().bufferedReader()
            val path = reader.readLine().split(' ')[1].trimStart('/')
            val headers = generateSequence { reader.readLine()?.takeIf(String::isNotEmpty) }.toList()
            cookies[path] = headers.any { line -> line.startsWith("Cookie:", ignoreCase = true) && NAME in line }
            val body = "<title>$path</title>$path".toByteArray()
            it.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray() + body)
        }

        override fun close() {
            server.close()
            workers.shutdownNow()
        }
    }

    private companion object {
        const val SUGGEST_NONE = 3
        const val NAME = "citrus_private_mode_test"
    }
}
