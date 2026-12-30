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

import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import android.view.KeyEvent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import io.github.ajichama.citrusbrowser.browser.ActionExecutor
import io.github.ajichama.citrusbrowser.browser.BrowserActivity
import io.github.ajichama.citrusbrowser.legacy.action.SingleAction
import io.github.ajichama.citrusbrowser.legacy.action.manager.ActionController
import io.github.ajichama.citrusbrowser.legacy.browser.BrowserController
import io.github.ajichama.citrusbrowser.legacy.settings.activity.MainSettingsActivity
import io.github.ajichama.citrusbrowser.legacy.tab.manager.MainTabData
import io.github.ajichama.citrusbrowser.legacy.webkit.TabType
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.*
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * [startUrl] を渡すと、ほかのアプリからリンクを開いたときと同じく、起動と同時にその URL を開く。
 * [replayedUrl] を渡すと、アプリの更新の後にシステムがタスクを開き直すときと同じ Intent で起動する。
 */
internal fun withEngineNavigationFixture(
    startUrl: String? = null,
    replayedUrl: String? = null,
    test: (WebViewEngineNavigationFixture) -> Unit,
) {
    val fixture = WebViewEngineNavigationFixture(startUrl, replayedUrl)
    var failure: Throwable? = null
    try {
        fixture.start()
        test(fixture)
    } catch (error: Throwable) {
        failure = error
        throw error
    } finally {
        try { fixture.close() } catch (error: Throwable) {
            failure?.addSuppressed(error) ?: throw error
        }
    }
}

/** 設定値・保存履歴を変更せず、実 Activity が既に所有する executor を使う。 */
internal class WebViewEngineNavigationFixture(
    private val startUrl: String? = null,
    private val replayedUrl: String? = null,
) : AutoCloseable {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val lifecycle = ActivityLifecycleMonitorRegistry.getInstance()
    private val browser = AtomicReference<BrowserActivity>()
    private val createdBrowser = AtomicReference<BrowserActivity>()
    private val owned = linkedSetOf<Long>()
    private var initialIds = emptyList<Long>()
    private var initialCurrent: Long? = null
    private var initialPreferences: Map<String, *>? = null
    private var monitoring = false
    private var baselineReady = false
    private lateinit var activity: BrowserActivity
    private lateinit var executor: ActionExecutor
    val server = EngineNavigationServer()
    private val callback = ActivityLifecycleCallback { found, stage ->
        if (found is BrowserActivity && stage != Stage.DESTROYED) {
            browser.set(found)
            if (stage == Stage.CREATED) createdBrowser.compareAndSet(null, found)
        }
    }

    fun start() {
        ui {
            lifecycle.addLifecycleCallback(callback)
            monitoring = true
            for (stage in listOf(Stage.RESUMED, Stage.STARTED, Stage.PAUSED, Stage.STOPPED, Stage.CREATED)) {
                val existing = lifecycle.getActivitiesInStage(stage).filterIsInstance<BrowserActivity>()
                    .firstOrNull { !it.isDestroyed && !it.isFinishing }
                if (existing != null) { browser.set(existing); break }
            }
            // Browser が起動 Intent を消費するため、Intent 照合に依存する Scenario は使わない。
            instrumentation.targetContext.startActivity(Intent(instrumentation.targetContext, BrowserActivity::class.java).apply {
                val url = startUrl ?: replayedUrl
                action = if (url == null) Intent.ACTION_MAIN else Intent.ACTION_VIEW
                if (url != null) data = android.net.Uri.parse(url)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (replayedUrl != null) addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
            })
        }
        await("本体が RESUMED") {
            ui { browser.get()?.let { !it.isDestroyed && !it.isFinishing && lifecycle.getLifecycleStageOf(it) == Stage.RESUMED } == true }
        }
        activity = requireNotNull(browser.get())
        ui {
            initialIds = ids()
            initialCurrent = activity.tabManager.currentTabData.id
            if (startUrl != null) {
                // 起動と同時に開いたタブは最後に足されて選ばれている。専用のタブとして後始末する。
                val opened = initialCurrent!!
                owned += opened
                // ほかにタブが無いと閉じられないので、残すタブを足しておく。
                if (initialIds.size == 1) activity.openInNewTab("about:blank", TabType.DEFAULT, true)
                activity.setCurrentTab(activity.indexOf(opened))
                initialIds = ids() - opened
                initialCurrent = initialIds.lastOrNull()
            }
            initialPreferences = AppPrefs.getPreference(activity).all.mapValues { (_, value) ->
                if (value is Set<*>) value.toSet() else value
            }
            baselineReady = true
            // 既存インスタンスを読むだけで、DI・cache・公開製品APIをテスト用に変更しない。
            executor = BrowserActivity::class.java.getDeclaredField("actionController").apply { isAccessible = true }
                .get(activity) as ActionExecutor
        }
    }

    fun newTab(): Long = ui {
        val before = ids().toSet()
        try {
            activity.openInNewTab("about:blank", TabType.WINDOW, true)
        } finally {
            // 追加後の例外でも、生成された専用タブを後始末の対象へ先に登録する。
            owned.addAll(ids().filterNot { it in before })
        }
        val additions = ids().filterNot { it in before }
        assertEquals("作成した専用タブは一件です", 1, additions.size)
        additions.single().also { id ->
            tab(id).isNavLock = false
            tab(id).isPinning = false
            // 専用Viewだけでfixtureを有効化する。全体prefsや他タブには書き込まない。
            tab(id).mWebView.webSettings.javaScriptEnabled = true
        }
    }

    fun tab(id: Long): MainTabData {
        check(id in owned) { "既存タブを操作対象にできません。" }
        val index = activity.indexOf(id)
        check(index >= 0) { "専用タブがありません。" }
        return activity.getTab(index)
    }

    fun ids(): List<Long> = activity.tabManager.indexDataList.map { it.id }

    /** 設定の画面から戻ったときと同じ、設定の当て直しを行う（#59）。 */
    fun reapplyPreferences() {
        ui {
            BrowserActivity::class.java.getDeclaredMethod("onPreferenceReset").apply { isAccessible = true }.invoke(activity)
        }
    }

    /** 操作（RENDER_SETTING）で選んだときと同じく、そのタブの描画モードを変える。 */
    fun applyRenderingMode(id: Long, mode: Int) {
        ui { activity.applyRenderingMode(tab(id), mode) }
    }

    /** 利用者の操作と同じく、設定の画面を実際に開いて「戻る」で閉じ、ブラウザが当て直しを終えるまで待つ（#59）。 */
    fun openSettingsAndReturn() {
        ui { activity.startActivity(Intent(activity, MainSettingsActivity::class.java), BrowserController.REQUEST_SETTING) }
        await("設定の画面が前面") {
            ui { lifecycle.getActivitiesInStage(Stage.RESUMED).any { it is MainSettingsActivity } }
        }
        pressBack()
        await("ブラウザが前面に戻る") {
            ui { lifecycle.getActivitiesInStage(Stage.RESUMED).any { it === activity } }
        }
    }

    /**
     * 前面の画面で、端末の「戻る」を押す。画面が RESUMED になっても、窓がフォーカスを得る前に送ったキーは
     * 捨てられて、いくら待っても戻らないので、フォーカスを待ってから送る。
     */
    fun pressBack() {
        await("前面の画面がキーを受け取れる") {
            ui { lifecycle.getActivitiesInStage(Stage.RESUMED).any { it.hasWindowFocus() } }
        }
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
    }

    /** 本体の Activity を main で読む（窓の余白などを確かめるため。状態は変えない）。 */
    fun <T> onActivity(action: (BrowserActivity) -> T): T = ui { action(activity) }

    /** 内部の URL（citrus:speeddial など）を専用のタブで開き、読み込みが終わるまで待つ。 */
    fun loadInternal(id: Long, url: String) {
        // URL と読み込み中の印だけでは、同じ URL を開き直したときに、新しいページの要素がまだ無いうちに待ちが終わることがある。
        // 前のページに印を付け、印の無い新しいページの読み込みが終わるまで待つ。
        eval(id, "window.__beforeInternalLoad=1")
        ui {
            activity.setCurrentTab(activity.indexOf(id))
            activity.loadUrl(tab(id), url, false)
        }
        await("内部のページ $url の読み込み") {
            ui { !tab(id).isInPageLoad && (tab(id).url ?: "").startsWith(url) } &&
                eval(id, "!window.__beforeInternalLoad && document.readyState === 'complete'") == "true"
        }
    }

    /** テストの操作で増えたタブを後始末の対象に入れ、その ID を返す（増えてはならない場合の確認にも使う）。 */
    fun adoptNewTabs(before: Collection<Long>): List<Long> = ui {
        ids().filterNot { it in before }.also { owned.addAll(it) }
    }

    /** 指定した画面が前面になるまで待ち、「戻る」で閉じてブラウザが前面に戻るまで待つ。 */
    fun awaitScreenAndReturn(screen: Class<out android.app.Activity>) {
        await("${screen.simpleName} が前面") {
            ui { lifecycle.getActivitiesInStage(Stage.RESUMED).any { screen.isInstance(it) } }
        }
        pressBack()
        await("ブラウザが前面に戻る") {
            ui { lifecycle.getActivitiesInStage(Stage.RESUMED).any { it === activity } }
        }
    }

    /**
     * ブラウザの画面を作り直す（Activity の recreate）。起動し直したときと同じく、保存したタブの一覧から見出しを作り直す。
     * 作り直した後の Activity を、以降の操作と後始末の対象にする（#77）。
     */
    fun recreate() {
        val old = activity
        ui { activity.tabManager.saveData() }
        ui { old.recreate() }
        // 遅い環境では、作り直しの最中に main が数秒ふさがり、確認の操作そのものが期限切れになる。そのときは待ちを続ける。
        await("作り直したブラウザが RESUMED", timeout = 30_000) {
            try {
                ui { browser.get()?.let { it !== old && !it.isDestroyed && lifecycle.getLifecycleStageOf(it) == Stage.RESUMED } == true }
            } catch (error: AssertionError) {
                if (error.cause is TimeoutException) false else throw error
            }
        }
        val renewed = requireNotNull(browser.get())
        createdBrowser.compareAndSet(old, renewed)
        ui {
            activity = renewed
            executor = BrowserActivity::class.java.getDeclaredField("actionController").apply { isAccessible = true }
                .get(activity) as ActionExecutor
        }
    }

    /** 今選んでいるタブの ID。 */
    fun currentId(): Long = ui { activity.tabManager.currentTabData.id }

    fun load(id: Long, page: EngineNavigationServer.Page) {
        ui {
            activity.setCurrentTab(activity.indexOf(id))
            activity.loadUrl(tab(id), page.url, false)
        }
        awaitPage(id, page)
    }

    fun loadUntilGated(id: Long, page: EngineNavigationServer.Page) {
        ui {
            activity.setCurrentTab(activity.indexOf(id))
            activity.loadUrl(tab(id), page.url, false)
        }
        await("未完の fixture 応答を読込中") {
            server.requests(page) > 0 && ui { tab(id).isInPageLoad && tab(id).title == page.title }
        }
        await("停止前の DOM marker") { marker(id).optString("nonce") == page.nonce }
    }

    fun run(id: Long, action: SingleAction): List<Long> = ui {
        val target = activity.indexOf(id)
        check(target >= 0 && id in owned)
        activity.setCurrentTab(target)
        val before = ids().toSet()
        try {
            assertTrue("公開 ActionExecutor が操作を受け付けません", executor.run(action, ActionController.TargetInfo(target), null))
        } finally {
            // false/例外を返す前にタブが追加された場合も、所有登録を欠かさない。
            owned.addAll(ids().filterNot { it in before })
        }
        ids().filterNot { it in before }
    }

    fun runAndExpectOneNewTab(id: Long, action: SingleAction): Long = run(id, action).also {
        assertEquals("履歴ロックで新規タブが一件開きます", 1, it.size)
    }.single()

    fun reloadAndAwaitOneRequest(id: Long, page: EngineNavigationServer.Page, action: Int) {
        val before = server.requests(page)
        assertTrue("対象は読込完了後です", ui { !tab(id).isInPageLoad })
        run(id, SingleAction.makeInstance(action))
        awaitPage(id, page, before + 1)
        assertEquals("更新で送った要求は一回です", before + 1, server.requests(page))
    }

    fun awaitPage(id: Long, page: EngineNavigationServer.Page, expectedRequests: Int? = null) {
        val deadline = SystemClock.elapsedRealtime() + 10_000
        var loaded = false
        var missingCallbacks = 0
        while (SystemClock.elapsedRealtime() < deadline) {
            val hits = server.requests(page)
            if (expectedRequests != null) {
                assertTrue("fixture=${page.name}: 更新要求が予定回数を超えています", hits <= expectedRequests)
            }
            // reload直後は旧titleと旧loading=falseが残る。まず新しい実要求の到達を待つ。
            if (expectedRequests == null || hits >= expectedRequests) {
                loaded = ui(remaining(deadline)) { tab(id).title == page.title && !tab(id).isInPageLoad }
                if (loaded) {
                    val result = try {
                        readMarker(id, deadline, callbackLimit = 500)
                    } catch (_: TimeoutException) {
                        // navigationで旧contextのcallbackが破棄されることがある。成功扱いにはしない。
                        missingCallbacks++
                        null
                    }
                    if (result != null && result.optString("nonce") == page.nonce && result.optBoolean("finished") &&
                        result.optInt("scriptRuns") == 1 && (expectedRequests == null ||
                        result.optString("marker") == "${page.name}:$expectedRequests")) {
                        Log.i("EngineNavigationFixture", "fixture=${page.name}, hits=${server.requests(page)}, loaded=$loaded, missingCallbacks=$missingCallbacks")
                        return
                    }
                }
            }
            val wait = (deadline - SystemClock.elapsedRealtime()).coerceIn(0, 50)
            if (wait > 0) Thread.sleep(wait)
        }
        throw AssertionError("文書待機期限: fixture=${page.name}, hits=${server.requests(page)}, loaded=$loaded, missingCallbacks=$missingCallbacks")
    }

    fun marker(id: Long): JSONObject = readMarker(id, SystemClock.elapsedRealtime() + 5_000, callbackLimit = 5_000)

    /** ページの JavaScript の式を評価し、結果を JSON の文字列のまま返す。 */
    fun eval(id: Long, script: String): String {
        val result = java.util.concurrent.CompletableFuture<String>()
        ui { tab(id).mWebView.evaluateJavascript(script) { value -> result.complete(value ?: "null") } }
        return result.get(5, TimeUnit.SECONDS)
    }

    private fun readMarker(id: Long, deadline: Long, callbackLimit: Long): JSONObject {
        val result = java.util.concurrent.CompletableFuture<String>()
        ui(remaining(deadline)) {
            tab(id).mWebView.evaluateJavascript("JSON.stringify(window.__engineFixture || null)") { value ->
                result.complete(value ?: "null")
            }
        }
        return try {
            val value = JSONTokener(result.get(minOf(callbackLimit, remaining(deadline)), TimeUnit.MILLISECONDS)).nextValue()
            if (value is String && value != "null") JSONObject(value) else JSONObject()
        } catch (error: TimeoutException) {
            result.cancel(false)
            throw error
        }
    }

    private fun remaining(deadline: Long): Long = (deadline - SystemClock.elapsedRealtime()).let {
        if (it <= 0) throw TimeoutException("文書確認の全体待機期限を超えました。")
        it.coerceAtMost(5_000)
    }

    fun await(label: String, timeout: Long = 10_000, predicate: () -> Boolean) {
        var end = SystemClock.elapsedRealtime() + timeout
        var isExtended = false
        do {
            // ページが替わる最中に WebView へ聞いた値は、返事が来ないことがある。待った分を1度だけ足して、聞き直す。
            try {
                if (predicate()) return
            } catch (error: TimeoutException) {
                if (!isExtended) end = SystemClock.elapsedRealtime() + timeout
                isExtended = true
            }
            Thread.sleep(50)
        } while (SystemClock.elapsedRealtime() < end)
        throw AssertionError("待機期限を超えました: $label")
    }

    fun <T> ui(timeout: Long = 5_000, action: () -> T): T {
        require(timeout in 1..5_000)
        val task = FutureTask(Callable { action() })
        check(Handler(Looper.getMainLooper()).post(task))
        return try { task.get(timeout, TimeUnit.MILLISECONDS) }
        catch (error: TimeoutException) { task.cancel(false); throw AssertionError("main の操作が${timeout}msで完了しません。", error) }
        catch (error: InterruptedException) { task.cancel(false); throw error }
        catch (error: ExecutionException) { throw requireNotNull(error.cause) }
    }

    override fun close() {
        var failure: Throwable? = null
        fun cleanup(action: () -> Unit) {
            try { action() } catch (error: Throwable) {
                if (failure == null) failure = error else failure!!.addSuppressed(error)
            }
        }
        if (baselineReady) {
            cleanup { ui { owned.forEach { id -> if (activity.indexOf(id) >= 0) tab(id).mWebView.stopLoading() } } }
            cleanup { server.close() }
            cleanup {
                // executor の50/500ms後の処理を、専用タブを表示したまま消化する。
                val drained = FutureTask(Callable { Unit })
                check(Handler(Looper.getMainLooper()).postDelayed(drained, 650))
                try { drained.get(3, TimeUnit.SECONDS) } catch (error: Exception) { drained.cancel(false); throw error }
            }
            cleanup { ui {
                if (!activity.isDestroyed) {
                    initialCurrent?.let { id -> activity.indexOf(id).takeIf { it >= 0 }?.let(activity::setCurrentTab) }
                    // removeTab は閉じたタブ履歴を増やすため、非currentの所有タブだけを公開managerから除く。
                    owned.toList().asReversed().forEach { id ->
                        val index = activity.indexOf(id)
                        if (index >= 0) {
                            check(activity.tabManager.currentTabData.id != id)
                            val web = tab(id).mWebView
                            web.onPause()
                            activity.tabManager.remove(index)
                            web.destroy()
                        }
                    }
                    initialCurrent?.let { id -> activity.indexOf(id).takeIf { it >= 0 }?.let(activity::setCurrentTab) }
                    assertEquals("既存のタブID・順序が変わりました", initialIds, ids())
                    assertEquals("既存の選択タブを復旧できません", initialCurrent, activity.tabManager.currentTabData.id)
                    // 値を失敗メッセージへ出さず、後続writerを全prefs復元で巻き戻すこともしない。
                    assertTrue("本テストは永続設定を変更していません", initialPreferences == AppPrefs.getPreference(activity).all)
                    activity.tabManager.saveData()
                }
            } }
        } else cleanup { server.close() }
        cleanup { ui { createdBrowser.get()?.takeUnless { it.isDestroyed }?.finish() } }
        if (monitoring) cleanup { ui { lifecycle.removeLifecycleCallback(callback) } }
        failure?.let { throw it }
    }
}

/**
 * data:文書は既存history managerの対象外。要求計数用scriptだけをloopbackで返す。
 * 見える結果で確かめるため、画像の要求数と、scriptの要求で送られた User-Agent も扱う（#59）。
 */
internal class EngineNavigationServer : AutoCloseable {
    class Page(val name: String, val nonce: String, val title: String, val url: String, val path: String, val gated: Boolean) {
        internal val gate = CountDownLatch(if (gated) 1 else 0)
        internal val responded = CountDownLatch(1)
        internal val hits = AtomicInteger()
        internal val imageHits = AtomicInteger()
        internal val lastUserAgent = AtomicReference<String?>()
    }

    private val server = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
    private val pages = ConcurrentHashMap<String, Page>()
    private val images = ConcurrentHashMap<String, Page>()
    private val sockets = ConcurrentHashMap.newKeySet<Socket>()
    private val closed = AtomicBoolean()
    private val executor = Executors.newFixedThreadPool(4) { runnable -> Thread(runnable, "engine-fixture-response").apply { isDaemon = true } }
    private val listener = Thread({
        while (!closed.get()) {
            try {
                val socket = server.accept()
                sockets.add(socket)
                executor.execute { respond(socket) }
            } catch (error: IOException) { if (!closed.get()) throw error }
        }
    }, "engine-fixture-listen").apply { isDaemon = true; start() }

    /** [image] が true なら、id="fixtureImage" の画像（要求を数える）を文書に入れる。 */
    fun page(name: String, gated: Boolean = false, image: Boolean = false): Page {
        require(name.matches(Regex("[a-z_]+")))
        val nonce = UUID.randomUUID().toString()
        val path = "/$nonce/$name.js"
        val imagePath = "/$nonce/$name.png"
        val title = "engine-$name-$nonce"
        val img = if (image) """<img id="fixtureImage" src="http://127.0.0.1:${server.localPort}$imagePath">""" else ""
        val html = """<!doctype html><html><head><title>$title</title></head><body>
            <p id="fixtureText">エンジン操作専用文書</p>$img<script>window.__engineFixture={nonce:'$nonce',finished:false,scriptRuns:0};</script>
            <script src="http://127.0.0.1:${server.localPort}$path"></script>
            <script>window.__engineFixture.finished=true;</script></body></html>""".trimIndent()
        val url = "data:text/html;charset=utf-8;base64," + Base64.encodeToString(html.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        return Page(name, nonce, title, url, path, gated).also {
            pages[path] = it
            if (image) images[imagePath] = it
        }
    }

    fun requests(page: Page): Int = page.hits.get()

    fun imageRequests(page: Page): Int = page.imageHits.get()

    /** 最後の script の要求で送られた User-Agent。 */
    fun lastUserAgent(page: Page): String? = page.lastUserAgent.get()

    fun releaseAndAwait(page: Page) {
        page.gate.countDown()
        assertTrue("fixture 応答の解放が完了しません", page.responded.await(5, TimeUnit.SECONDS))
    }

    private fun respond(socket: Socket) {
        var page: Page? = null
        try {
            socket.soTimeout = 5_000
            socket.use {
                val request = ByteArrayOutputStream()
                val input = socket.getInputStream()
                var tail = 0
                var complete = false
                while (request.size() < 8192) {
                    val next = input.read()
                    if (next < 0) return
                    request.write(next)
                    tail = (tail shl 8) or next
                    if (tail == 0x0d0a0d0a) { complete = true; break }
                }
                if (!complete) return
                val lines = request.toString("ISO-8859-1").lineSequence().toList()
                val path = lines.first().split(' ').getOrNull(1)
                val image = path?.let(images::get)
                if (image != null) {
                    image.imageHits.incrementAndGet()
                    socket.getOutputStream().apply {
                        write(("HTTP/1.1 200 OK\r\nContent-Type: image/png\r\nCache-Control: no-store\r\n" +
                            "Content-Length: ${PNG.size}\r\nConnection: close\r\n\r\n").toByteArray())
                        write(PNG)
                        flush()
                    }
                    return
                }
                page = path?.let(pages::get)
                page?.lastUserAgent?.set(lines.firstOrNull { it.startsWith("User-Agent:", ignoreCase = true) }
                    ?.substringAfter(':')?.trim())
                val selected = page
                if (selected == null) {
                    socket.getOutputStream().write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                    return
                }
                val hit = selected.hits.incrementAndGet()
                if (!selected.gate.await(20, TimeUnit.SECONDS)) return
                val body = "window.__engineFixture.scriptRuns++;window.__engineFixture.marker='${selected.name}:$hit';".toByteArray()
                socket.getOutputStream().apply {
                    write(("HTTP/1.1 200 OK\r\nContent-Type: application/javascript\r\nCache-Control: no-store\r\n" +
                        "Content-Length: ${body.size}\r\nConnection: close\r\n\r\n").toByteArray())
                    write(body)
                    flush()
                }
            }
        } catch (_: IOException) {
            // stopLoadingで閉じた専用socketへの書込み失敗は、fixtureの正常な取消経路。
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } finally {
            page?.responded?.countDown()
            sockets.remove(socket)
            runCatching { socket.close() }
        }
    }

    private companion object {
        /** 1x1 の PNG。 */
        val PNG: ByteArray = Base64.decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==", Base64.DEFAULT)
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        pages.values.forEach { it.gate.countDown() }
        server.close()
        sockets.forEach { runCatching { it.close() } }
        executor.shutdownNow()
        listener.join(2_000)
        assertFalse("fixture listener が終了しません", listener.isAlive)
        assertTrue("fixture 応答処理が終了しません", executor.awaitTermination(3, TimeUnit.SECONDS))
    }
}
