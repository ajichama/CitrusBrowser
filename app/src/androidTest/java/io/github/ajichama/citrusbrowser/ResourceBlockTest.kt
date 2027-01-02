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
import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import io.github.ajichama.citrusbrowser.adblock.repository.original.AdBlock
import io.github.ajichama.citrusbrowser.adblock.repository.original.AdBlockManager
import io.github.ajichama.citrusbrowser.legacy.resblock.ResourceBlockManager
import io.github.ajichama.citrusbrowser.legacy.resblock.ResourceChecker
import io.github.ajichama.citrusbrowser.legacy.resblock.checker.NormalChecker
import io.github.ajichama.citrusbrowser.legacy.resblock.data.EmptyImageData
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.Executors

/**
 * リソース割り込みの一覧や広告ブロックを変えると、キャッシュを消さなくても、次に開いたページの画像から効くことを、
 * ページの画像の大きさで確かめる（#70）。
 */
@RunWith(AndroidJUnit4::class)
class ResourceBlockTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext

    @Test(timeout = 90_000)
    fun ruleChangesApplyWithoutClearingCache() = Server().use { server ->
        val savedEnabled = AppPrefs.resblock_enable.get()
        val savedRules = ArrayList(ResourceBlockManager(app).list)
        val wrong = ArrayList<String>()
        withEngineNavigationFixture { fixture ->
            fun setRule(pattern: String?) {
                ResourceBlockManager(app).apply {
                    list.clear()
                    if (pattern != null) add(NormalChecker(EmptyImageData(), pattern, false))
                    save(app)
                }
                // 設定の画面から戻ったときと同じ処理。
                fixture.reapplyPreferences()
            }
            try {
                AppPrefs.resblock_enable.set(true)
                val id = fixture.newTab()
                for (pattern in listOf(".png", "*.png", "127.0.0.1*/images/*.png?w=")) for (reload in listOf(true, false)) {
                    fun open(step: String, png: Int) {
                        val actual = imageSizes(fixture, id, server, reload && step != "前")
                        if (actual != "\"$png $SIZE\"") wrong += "$pattern ${if (reload) "再読み込み" else "開き直し"} $step: $actual"
                    }
                    setRule(null)
                    open("前", SIZE)
                    setRule(pattern)
                    open("書いた後", 1)
                    setRule(null)
                    open("消した後", SIZE)
                }
            } finally {
                ResourceBlockManager(app).apply { list.clear(); list.addAll(savedRules); save(app) }
                AppPrefs.resblock_enable.set(savedEnabled)
                fixture.reapplyPreferences()
            }
        }
        assertEquals("一覧の変更が効いていない画像があります", emptyList<String>(), wrong)
    }

    /** 設定の画面を通らずに一覧を開いて足した後も、次に開いたページから効く。 */
    @Test(timeout = 90_000)
    fun rulesAddedFromTheListOpenedDirectlyApply() = Server().use { server ->
        val savedEnabled = AppPrefs.resblock_enable.get()
        val savedRules = ArrayList(ResourceBlockManager(app).list)
        val sizes = ArrayList<String>()
        fun save(rules: List<ResourceChecker>) =
            ResourceBlockManager(app).run { list.clear(); list.addAll(rules); save(app) }
        withEngineNavigationFixture { fixture ->
            try {
                // 画面から戻ると、保存してある設定を読み直すので、保存もしておく。
                AppPrefs.resblock_enable.set(true); AppPrefs.commit(app, AppPrefs.resblock_enable)
                save(emptyList()); fixture.reapplyPreferences()
                val id = fixture.newTab()
                fixture.onActivity { it.setCurrentTab(it.indexOf(id)) }
                sizes += "前 " + imageSizes(fixture, id, server, false)
                fixture.onActivity { it.loadUrl(fixture.tab(id), "citrus:resblock", false) }
                var screen: Activity? = null
                fixture.await("リソース割り込みの一覧") {
                    screen = fixture.ui { ActivityLifecycleMonitorRegistry.getInstance()
                        .getActivitiesInStage(Stage.RESUMED).firstOrNull { it.javaClass.simpleName == "ResourceBlockListActivity" } }
                    // 前面に出る途中で閉じると、ブラウザの画面が操作を受け取れるままで、戻ったことを見分けられない。
                    screen != null && fixture.ui { screen!!.hasWindowFocus() } && !fixture.onActivity { it.hasWindowFocus() }
                }
                save(listOf(NormalChecker(EmptyImageData(), ".png", false)))
                fixture.ui { screen!!.finish() }
                fixture.await("ブラウザの画面へ戻る") { fixture.onActivity { it.hasWindowFocus() } }
                sizes += "足した後 " + imageSizes(fixture, id, server, false)
            } finally {
                save(savedRules); AppPrefs.resblock_enable.set(savedEnabled); AppPrefs.commit(app, AppPrefs.resblock_enable)
                fixture.reapplyPreferences()
            }
        }
        assertEquals("前 \"$SIZE $SIZE\", 足した後 \"1 $SIZE\"", sizes.joinToString())
    }

    @Test(timeout = 60_000)
    fun adBlockSwitchAppliesWithoutClearingCache() = Server().use { server ->
        val denied = AdBlockManager.getProvider(app, AdBlockManager.TYPE_DENY_TABLE)
        val rule = "/images/ad.png"
        fun removeRule() = denied.allItems.filter { it.match == rule }.forEach { denied.delete(it.id) }
        val sizes = ArrayList<String>()
        withEngineNavigationFixture { fixture ->
            val saved = fixture.onActivity { it.isEnableAdBlock }
            try {
                val id = fixture.newTab()
                fixture.onActivity { it.isEnableAdBlock = false }
                denied.update(AdBlock(rule))
                sizes += "切 " + imageSizes(fixture, id, server, false)
                fixture.onActivity { it.isEnableAdBlock = true }
                sizes += "入 " + imageSizes(fixture, id, server, false)
                removeRule()
                fixture.onActivity { it.onAdBlockListUpdate() }
                sizes += "消した後 " + imageSizes(fixture, id, server, false)
                denied.update(AdBlock(rule))
                fixture.onActivity { it.onAdBlockListUpdate() }
                sizes += "足した後 " + imageSizes(fixture, id, server, false)
            } finally {
                removeRule()
                fixture.onActivity { it.isEnableAdBlock = saved; it.onAdBlockListUpdate() }
            }
        }
        assertEquals("切 \"$SIZE $SIZE\", 入 \"0 $SIZE\", 消した後 \"$SIZE $SIZE\", 足した後 \"0 $SIZE\"", sizes.joinToString())
    }

    /** 空にした画像が、ページの指定で広がって、大きな空間にならない（#237）。広告ブロックで止めた画像も同じ。 */
    @Test(timeout = 60_000)
    fun emptiedImagesDoNotLeaveLargeSpace() = Server().use { server ->
        val savedEnabled = AppPrefs.resblock_enable.get()
        val savedRules = ArrayList(ResourceBlockManager(app).list)
        val denied = AdBlockManager.getProvider(app, AdBlockManager.TYPE_DENY_TABLE)
        val rule = "/images/wide.png"
        fun removeRule() = denied.allItems.filter { it.match == rule }.forEach { denied.delete(it.id) }
        val sizes = LinkedHashMap<String, String>()
        withEngineNavigationFixture { fixture ->
            val savedAdBlock = fixture.onActivity { it.isEnableAdBlock }
            fun setRules(rules: List<ResourceChecker>) {
                ResourceBlockManager(app).apply { list.clear(); list.addAll(rules); save(app) }
                fixture.reapplyPreferences()
            }
            fun measure(id: Long): String {
                fixture.eval(id, "window.__old=1")
                fixture.onActivity { it.loadUrl(fixture.tab(id), server.sizesUrl, false) }
                fixture.await("ページの表示") { fixture.eval(id, "!window.__old && document.readyState=='complete' && !!document.images[3]") == "true" }
                // 広がりうる向きの長さ。読めなかった画像には ! を付ける。
                return fixture.eval(id, "[].map.call(document.images,function(i,n){var r=i.getBoundingClientRect();return Math.round(n<3?r.height:r.width)+(i.naturalWidth&&!i.failed?'':'!')}).join(' ')").trim('"')
            }
            try {
                AppPrefs.resblock_enable.set(true)
                fixture.onActivity { it.isEnableAdBlock = false }
                val id = fixture.newTab()
                setRules(emptyList())
                sizes["元の画像"] = if (measure(id).split(' ').all { it.toInt() >= SIZE }) "見える" else "見えない"
                setRules(listOf(NormalChecker(EmptyImageData(), rule, false)))
                sizes["リソース割り込み"] = measure(id)
                setRules(emptyList())
                denied.update(AdBlock(rule))
                fixture.onActivity { it.isEnableAdBlock = true; it.onAdBlockListUpdate() }
                sizes["広告ブロック"] = measure(id)
            } finally {
                removeRule()
                fixture.onActivity { it.isEnableAdBlock = savedAdBlock; it.onAdBlockListUpdate() }
                AppPrefs.resblock_enable.set(savedEnabled)
                setRules(savedRules)
            }
        }
        assertEquals("指定なしの高さ・幅いっぱいの高さ・300×75 と書いて高さは自動の高さ・高さだけ決めた幅",
            mapOf("元の画像" to "見える", "リソース割り込み" to "0 0 75 1", "広告ブロック" to "0 0 75 1"), sizes.toMap())
    }

    /** ページの通信を Service Worker が受け持つサイトの画像にも効く（#184）。 */
    @Test(timeout = 60_000)
    fun rulesApplyToRequestsOfServiceWorkers() = Server().use { server ->
        val savedEnabled = AppPrefs.resblock_enable.get()
        val savedRules = ArrayList(ResourceBlockManager(app).list)
        val sizes = ArrayList<String>()
        withEngineNavigationFixture { fixture ->
            fun setRules(rules: List<ResourceChecker>) {
                ResourceBlockManager(app).apply { list.clear(); list.addAll(rules); save(app) }
                fixture.reapplyPreferences()
            }
            try {
                AppPrefs.resblock_enable.set(true)
                setRules(emptyList())
                val id = fixture.newTab()
                sizes += "前 " + imageSizes(fixture, id, server, false)
                fixture.eval(id, "navigator.serviceWorker.register('/sw.js');navigator.serviceWorker.ready.then(function(){window.__ready=1})")
                fixture.await("Service Worker の準備") { fixture.eval(id, "window.__ready") == "1" }
                sizes += "Service Worker " + imageSizes(fixture, id, server, false)
                assertEquals("Service Worker が受け持っていない（テストの前提）", "true", fixture.eval(id, "!!navigator.serviceWorker.controller"))
                setRules(listOf(NormalChecker(EmptyImageData(), ".png", false)))
                sizes += "足した後 " + imageSizes(fixture, id, server, false)
            } finally {
                AppPrefs.resblock_enable.set(savedEnabled)
                setRules(savedRules)
            }
        }
        assertEquals("前 \"$SIZE $SIZE\", Service Worker \"$SIZE $SIZE\", 足した後 \"1 $SIZE\"", sizes.joinToString())
    }

    /** ページを開き（または読み込み直し）、2つの画像の幅を返す。止められた画像は 0、空の画像は 1。 */
    private fun imageSizes(fixture: WebViewEngineNavigationFixture, id: Long, server: Server, reload: Boolean): String {
        fixture.eval(id, "window.__old=1")
        fixture.onActivity {
            if (reload) fixture.tab(id).mWebView.reload() else it.loadUrl(fixture.tab(id), server.url, false)
        }
        fixture.await("ページの表示") { fixture.eval(id, "!window.__old && document.readyState=='complete' && !!document.images[1]") == "true" }
        return fixture.eval(id, "document.images[0].naturalWidth+' '+document.images[1].naturalWidth")
    }

    /** 長くキャッシュしてよい画像を2つ持つページを返す。 */
    private class Server : AutoCloseable {
        private val server = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        private val workers = Executors.newCachedThreadPool()
        private val image = ByteArrayOutputStream().also {
            Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
        }.toByteArray()
        val url = "http://127.0.0.1:${server.localPort}/page"
        val sizesUrl = "http://127.0.0.1:${server.localPort}/sizes"

        init {
            workers.execute { while (!server.isClosed) runCatching { server.accept() }.onSuccess { workers.execute { runCatching { serve(it) } } } }
        }

        private fun serve(socket: java.net.Socket) = socket.use {
            val path = it.getInputStream().bufferedReader().readLine().split(' ')[1]
            val (type, body) = if (path.startsWith("/images/")) "image/png\r\nCache-Control: max-age=3600" to image
            else if (path == "/sw.js") "text/javascript" to "self.addEventListener('fetch',function(e){e.respondWith(fetch(e.request))});".toByteArray()
            else if (path == "/sizes") "text/html" to ("<!doctype html>" + listOf("", "style='width:100%'", "width=300 height=75 style='max-width:100%;height:auto'", "style='height:75px'")
                .joinToString("<br>") { style -> "<img src='/images/wide.png' onerror='this.failed=1' $style>" }).toByteArray()
            else "text/html" to "<img src='/images/ad.png?w=100'><img src='/images/photo.jpg'>".toByteArray()
            it.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray() + body)
        }

        override fun close() {
            server.close()
            workers.shutdownNow()
        }
    }

    private companion object {
        const val SIZE = 40
    }
}
