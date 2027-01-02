package io.github.ajichama.citrusbrowser

import android.os.SystemClock
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkInfo
import io.github.ajichama.citrusbrowser.adblock.AdBlockController
import io.github.ajichama.citrusbrowser.adblock.repository.original.AdBlock
import io.github.ajichama.citrusbrowser.adblock.repository.original.AdBlockManager
import io.github.ajichama.citrusbrowser.legacy.webkit.TabType
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/**
 * 広告ブロック（通信の遮断と要素の非表示）が、ページの開き方によらず、最初の表示から効くこと。
 * 読み込みが一瞬で終わるページでは時機の違いが隠れるので、途中で待つページで確かめる。
 */
@RunWith(AndroidJUnit4::class)
class AdBlockOpeningTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val wrong = mutableListOf<String>()

    @Test(timeout = 120_000) fun newTabs() = check(false, ::openTabs)
    @Test(timeout = 120_000) fun newTabsWhileBusy() = check(false) { it.server.busy = true; openTabs(it) }
    @Test(timeout = 120_000) fun restoredTabsWhileBusy() = check(false) { it.server.busy = true; restoreTabs(it) }
    @Test(timeout = 120_000) fun restoredTabs() = check(false, ::restoreTabs)
    @Test(timeout = 120_000) fun restoredTabsWithFastBack() = check(true, ::restoreTabs)
    @Test(timeout = 120_000) fun serviceWorkerPages() = check(false, ::openServiceWorkerPages)

    /** 読み込みに時間のかかるページでも、読み込みの途中から広告の要素を見せない。 */
    @Test(timeout = 120_000) fun slowPages() = check(false, ::openSlowPages)
    @Test(timeout = 120_000) fun slowPagesWhileBusy() = check(false) { it.server.busy = true; openSlowPages(it) }

    /** 除外したページは、新しいタブで開いても止めない。前のページの扱いも残らない。 */
    @Test(timeout = 120_000)
    fun excludedPages() = check(false) { s ->
        val pages = AdBlockManager.getProvider(instrumentation.targetContext.applicationContext, AdBlockManager.TYPE_ALLOW_PAGE_TABLE)
        val excluded = AdBlock(s.url("/excluded/ad"))
        pages.update(excluded)
        try {
            s.fixture.onActivity { it.onAdBlockListUpdate() }
            repeat(2) { count ->
                s.open(s.id, "/excluded/blank")
                val before = s.fixture.ui { s.fixture.ids() }
                s.tap(s.id)
                s.fixture.await("除外したページのタブ") { s.fixture.ui { s.fixture.ids().size } > before.size }
                s.expectShownAndClose(s.fixture.adoptNewTabs(before).single(), "除外したページの新しいタブ$count")
                s.open(s.id, "/excluded/ad"); s.expectShown(s.id, "除外したページ$count")
                s.open(s.id, "/ad"); s.expectBlocked(s.id, "除外したページの次のページ$count")
            }
        } finally {
            pages.allItems.filter { it.match == excluded.match }.forEach { pages.delete(it.id) }
        }
    }

    /** 開いたままのページにも、除外ページの変更がその後の通信から効く。 */
    @Test(timeout = 120_000)
    fun openPagesFollowTheExcludedPages() = check(false) { s ->
        s.open(s.id, "/ad"); s.expectBlocked(s.id, "除外する前")
        excluding(s, "/ad") {
            if (!s.loadsAdScript()) wrong += "除外した後も、開いたままのページの通信を止めている"
            // 除外している間に開いたページ。
            s.reload(s.id); s.expectShown(s.id, "除外している間")
        }
        if (s.loadsAdScript()) wrong += "除外をやめた後も、開いたままのページの通信を止めない"
    }

    /** 前のページを残すタブを復元しても、裏のページと表のページの扱いが混ざらない。 */
    @Test(timeout = 120_000) fun pagesKeptBehind() = check(true, 0, ::restorePagesKeptBehind)
    @Test(timeout = 120_000) fun limitedPagesKeptBehind() = check(true, 3, ::restorePagesKeptBehind)

    private fun restorePagesKeptBehind(s: Session) = excluding(s, "/excluded/ad") {
        repeat(2) { count ->
            for ((behind, front) in listOf("/excluded/ad" to "/ad", "/ad" to "/excluded/ad")) {
                val name = "$behind の上の $front $count"
                fun expect(path: String, state: String) = if (path == "/ad") s.expectBlocked(s.id, "$name $state") else s.expectShown(s.id, "$name $state")
                s.open(s.id, behind); s.open(s.id, front)
                s.fixture.recreate()
                s.awaitPath(s.id, front); expect(front, "復元")
                s.fixture.onActivity { s.fixture.tab(s.id).mWebView.goBack() }
                s.awaitPath(s.id, behind); expect(behind, "戻ったページ")
            }
        }
    }

    /** ページ本体の要求が通知されないページを復元しても、読み込みの途中から広告の要素を見せない。 */
    @Test(timeout = 120_000)
    fun slowServiceWorkerPages() = check(false) { s ->
        registerServiceWorker(s)
        s.server.busy = true
        s.open(s.id, "/worker/slow/ad"); s.expectNeverShown(s.id, "Service Worker のページ")
        repeat(2) { count -> s.fixture.recreate(); s.expectNeverShown(s.id, "Service Worker のページの復元$count") }
    }

    /** ページの通信をすべて Service Worker が受け持つサイトでも、広告の通信を止める（#184）。 */
    @Test(timeout = 120_000)
    fun requestsOfServiceWorkers() = check(false) { s ->
        registerServiceWorker(s, "/all")
        repeat(2) { count ->
            val tab = s.fixture.newTab()
            s.select(tab)
            s.fixture.onActivity { it.loadUrl(s.fixture.tab(tab), s.url("/all/ad"), false) }
            s.expectBlockedAndClose(tab, "Service Worker の通信$count")
        }
        for (path in listOf("/all/ad", "/all/second/ad", "/all/second/ad")) {
            s.open(s.id, path); s.expectBlocked(s.id, "Service Worker の通信 $path")
            val counted = s.blockedCount(s.id)
            if (counted != 2) wrong += "$path の遮断数が $counted になっている（2つ止めた）"
        }
    }

    /** プライベートタブの Service Worker は、通常のタブと別に動く。 */
    @Test(timeout = 120_000)
    fun requestsOfPrivateServiceWorkers() = check(false) { s ->
        val before = s.fixture.ui { s.fixture.ids() }
        s.fixture.onActivity { it.openInNewPrivateTab(s.url("/all/register")) }
        val tab = s.fixture.adoptNewTabs(before).single()
        assertTrue("プライベートタブではありません（テストの前提）", s.fixture.ui { s.fixture.tab(tab).mWebView.isPrivate })
        s.select(tab)
        s.awaitServiceWorker(tab)
        s.open(tab, "/all/ad"); s.expectBlockedAndClose(tab, "プライベートタブの Service Worker の通信")
    }

    /** どのタブの通信かは分からないので、除外したページを同じサイトで開いている間は止めない。閉じた後は止める。 */
    @Test(timeout = 120_000)
    fun requestsOfServiceWorkersOnExcludedPages() = check(false) { s ->
        registerServiceWorker(s, "/all")
        excluding(s, "/all/excluded/ad") {
            repeat(2) { count ->
                s.open(s.id, "/all/excluded/ad"); s.expectShown(s.id, "除外したページ$count")
                s.open(s.id, "/all/ad"); s.expectBlocked(s.id, "除外したページの次のページ$count")
            }
            val tab = s.fixture.newTab()
            s.select(tab)
            s.open(tab, "/all/excluded/ad"); s.expectShown(tab, "別のタブの除外したページ")
            s.select(s.id)
            if (!s.loadsAdScript()) wrong += "除外したページを開いている間に、同じサイトの通信を止めている"
            s.fixture.onActivity { it.removeTab(it.indexOf(tab)) }
            s.fixture.await("閉じた後に止まる") { !s.loadsAdScript() }
        }
    }

    /** フィルタの読み込み中にページが表示されても、画面の処理を止めず、読み終わったら広告の要素を隠す。 */
    @Test(timeout = 120_000)
    fun screenStaysResponsiveWhileFiltersLoad() = check(false) { s ->
        registerServiceWorker(s)
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val longest = java.util.concurrent.atomic.AtomicLong()
        val end = SystemClock.uptimeMillis() + 3_000
        val watching = thread {
            while (SystemClock.uptimeMillis() < end) {
                val asked = SystemClock.uptimeMillis()
                val answered = java.util.concurrent.CountDownLatch(1)
                main.post { answered.countDown() }
                answered.await()
                longest.accumulateAndGet(SystemClock.uptimeMillis() - asked, ::maxOf)
                Thread.sleep(20)
            }
        }
        val loading = AdBlockController.holdLoading()
        // 画面が止まっても読み込みが終わるよう、別のスレッドで終える。
        val finishing = thread { Thread.sleep(3_000); loading.close() }
        s.fixture.onActivity { it.loadUrl(s.fixture.tab(s.id), s.url("/worker/plain"), false) }
        finishing.join(); watching.join()
        android.util.Log.i("AdBlockOpening", "読み込み中に画面が止まった長さ ${longest.get()}ms")
        if (longest.get() > 1_000) wrong += "フィルタの読み込み中に、画面が ${longest.get()}ms 止まった"
        s.awaitPath(s.id, "/worker/plain")
        val hidden = runCatching {
            s.fixture.await("広告の要素が隠れる") { s.value(s.id, "getComputedStyle(document.querySelector('.citrus-hide')).display") == "none" }
        }.isSuccess
        android.util.Log.i("AdBlockOpening", "読み込みの後に隠れるまで ${SystemClock.uptimeMillis() - end}ms")
        if (!hidden) wrong += "読み込みが終わっても、広告の要素が残っている"
    }

    private fun excluding(s: Session, path: String, action: () -> Unit) {
        val pages = AdBlockManager.getProvider(instrumentation.targetContext.applicationContext, AdBlockManager.TYPE_ALLOW_PAGE_TABLE)
        val excluded = AdBlock(s.url(path))
        fun remove() = pages.allItems.filter { it.match == excluded.match }.forEach { pages.delete(it.id) }
        pages.update(excluded)
        try {
            s.fixture.onActivity { it.onAdBlockListUpdate() }
            action()
        } finally {
            remove()
            s.fixture.onActivity { it.onAdBlockListUpdate() }
        }
    }

    private fun openTabs(s: Session) {
        s.open(s.id, "/ad"); s.expectBlocked(s.id, "同じタブ")
        repeat(2) { count ->
            s.open(s.id, "/go"); s.tap(s.id); s.expectBlocked(s.id, "転送のリンク$count")
            val tab = s.fixture.newTab()
            s.select(tab)
            s.fixture.onActivity { it.loadUrl(s.fixture.tab(tab), s.url("/ad"), false) }
            s.expectBlockedAndClose(tab, "新しいタブで直接$count")
        }
        for ((path, name) in listOf("/blank" to "新しいタブのリンク", "/popup" to "ポップアップ", "/late" to "空のページから移るポップアップ")) repeat(2) { count ->
            s.select(s.id)
            s.open(s.id, path)
            val before = s.fixture.ui { s.fixture.ids() }
            s.tap(s.id)
            s.fixture.await("$name のタブ") { s.fixture.ui { s.fixture.ids().size } > before.size }
            s.expectBlockedAndClose(s.fixture.adoptNewTabs(before).single(), "$name$count")
        }
        repeat(2) { count ->
            val before = s.fixture.ui { s.fixture.ids() }
            s.fixture.onActivity { it.openInBackground(s.url("/ad"), TabType.WINDOW) }
            s.expectBlockedAndClose(s.fixture.adoptNewTabs(before).single(), "裏のタブ$count")
        }
    }

    private fun restoreTabs(s: Session) {
        for (path in listOf("/ad", "/cached/ad")) {
            s.open(s.id, path); s.expectBlocked(s.id, "復元の前 $path")
            repeat(2) { count -> s.fixture.recreate(); s.expectBlocked(s.id, "復元 $path$count") }
        }
    }

    private fun openSlowPages(s: Session) {
        s.open(s.id, "/slow/ad"); s.expectNeverShown(s.id, "同じタブ")
        s.reload(s.id); s.expectNeverShown(s.id, "再読み込み")
        s.fixture.recreate(); s.expectNeverShown(s.id, "復元")
        val direct = s.fixture.newTab()
        s.select(direct)
        s.fixture.onActivity { it.loadUrl(s.fixture.tab(direct), s.url("/slow/ad"), false) }
        s.expectNeverShown(direct, "新しいタブで直接")
        s.select(s.id)
        s.fixture.onActivity { it.removeTab(it.indexOf(direct)) }
        s.open(s.id, "/slow/blank")
        val before = s.fixture.ui { s.fixture.ids() }
        s.tap(s.id)
        s.fixture.await("新しいタブのリンクのタブ") { s.fixture.ui { s.fixture.ids().size } > before.size }
        s.expectNeverShown(s.fixture.adoptNewTabs(before).single(), "新しいタブのリンク")
    }

    private fun registerServiceWorker(s: Session, directory: String = "/worker") {
        s.open(s.id, "$directory/register")
        s.awaitServiceWorker(s.id)
    }

    private fun openServiceWorkerPages(s: Session) {
        registerServiceWorker(s)
        repeat(3) { count ->
            val tab = s.fixture.newTab()
            s.select(tab)
            s.fixture.onActivity { it.loadUrl(s.fixture.tab(tab), s.url("/worker/ad"), false) }
            s.expectBlockedAndClose(tab, "Service Worker のページの新しいタブ$count")
        }
    }

    private fun check(fastBack: Boolean, scenario: (Session) -> Unit) = check(fastBack, null, scenario)

    private fun check(fastBack: Boolean, keptPages: Int?, scenario: (Session) -> Unit) = runBlocking<Unit> {
        val app = instrumentation.targetContext.applicationContext
        val saved = listOf(AppPrefs.ad_block, AppPrefs.isAbpUseElementHide, AppPrefs.fast_back).map { it to it.get() }
        val savedSize = AppPrefs.fast_back_cache_size.get()
        fun save() = AppPrefs.commit(app, AppPrefs.ad_block, AppPrefs.isAbpUseElementHide, AppPrefs.fast_back, AppPrefs.fast_back_cache_size)
        try {
            AppPrefs.ad_block.set(true)
            AppPrefs.isAbpUseElementHide.set(true)
            AppPrefs.fast_back.set(fastBack)
            keptPages?.let { AppPrefs.fast_back_cache_size.set(it) }
            save()
            withHttpSubscription(extraRules = "/citrus-ad.js\$domain=127.0.0.1\n127.0.0.1##.citrus-hide\n") { subscription ->
                assertEquals(WorkInfo.State.SUCCEEDED, subscription.awaitFinished(subscription.enqueueManual()).state)
                withEngineNavigationFixture { fixture ->
                    Server().use { server ->
                        val session = Session(fixture, server, fixture.newTab())
                        session.select(session.id)
                        fixture.reapplyPreferences()
                        fixture.onActivity { it.onAdBlockListUpdate() }
                        scenario(session)
                    }
                }
            }
            assertEquals("最初の表示で広告ブロックが効かない開き方があります", emptyList<String>(), wrong)
        } finally {
            saved.forEach { (preference, value) -> preference.set(value) }
            AppPrefs.fast_back_cache_size.set(savedSize)
            save()
        }
    }

    private inner class Session(val fixture: WebViewEngineNavigationFixture, val server: Server, val id: Long) {
        fun url(path: String) = server.url(path)
        fun select(tab: Long) = fixture.onActivity { it.setCurrentTab(it.indexOf(tab)) }
        fun value(tab: Long, expression: String) = fixture.eval(tab, "String($expression)").trim('"')

        fun open(tab: Long, path: String) = replace(tab) { fixture.onActivity { it.loadUrl(fixture.tab(tab), url(path), false) } }

        private fun replace(tab: Long, action: () -> Unit) {
            fixture.eval(tab, "window.__old=1")
            action()
            fixture.await("ページの入れ替わり", timeout = 15_000) { runCatching { value(tab, "window.__old") }.getOrNull() == "undefined" }
            awaitLoaded(tab)
        }

        private fun awaitLoaded(tab: Long) = fixture.await("ページの表示", timeout = 15_000) {
            runCatching { value(tab, "(location.protocol=='http:')+document.readyState") }.getOrNull() == "truecomplete" &&
                fixture.ui { !fixture.tab(tab).isInPageLoad }
        }

        fun awaitServiceWorker(tab: Long) =
            fixture.await("Service Worker の準備") { runCatching { value(tab, "window.__worker") }.getOrNull() == "ready" }

        /** ページの情報に出す遮断数。 */
        fun blockedCount(tab: Long): Int = fixture.ui {
            val data = Class.forName("io.github.ajichama.citrusbrowser.browser.SiteData")
            data.getMethod("blockedCount", Any::class.java).invoke(data.getField("INSTANCE").get(null), fixture.tab(tab).mWebView) as Int
        }

        fun awaitPath(tab: Long, path: String) {
            fixture.await("$path の表示", timeout = 15_000) { runCatching { value(tab, "location.pathname") }.getOrNull() == path }
            awaitLoaded(tab)
        }

        /** 今のページのまま、広告のスクリプトを足して、動いたかを見る。 */
        fun loadsAdScript(): Boolean {
            fixture.eval(id, "window.__late=0;window.__done=0;(function(s){s.onload=s.onerror=function(){window.__done=1};" +
                "s.src='/citrus-ad.js?late'+Math.random();document.head.appendChild(s)})(document.createElement('script'))")
            fixture.await("足したスクリプトの読み込み") { value(id, "window.__done") == "1" }
            return value(id, "window.__late") == "1"
        }

        private fun state(tab: Long): String {
            awaitLoaded(tab)
            Thread.sleep(500)
            return value(tab, "(window.__early?'前半の広告が動いた ':'')+(window.__late?'後半の広告が動いた ':'')+" +
                "(getComputedStyle(document.querySelector('.citrus-hide')).display=='none'?'':'要素が見える')").trim()
        }

        fun expectBlocked(tab: Long, name: String) {
            fixture.await("$name のページ", timeout = 15_000) { runCatching { value(tab, "!!document.querySelector('.citrus-hide')") }.getOrNull() == "true" }
            val first = state(tab)
            if (first.isEmpty()) return
            replace(tab) { fixture.ui { fixture.tab(tab).mWebView.reload() } }
            wrong += "$name: $first（再読み込みの後: ${state(tab).ifEmpty { "効く" }}）"
        }

        fun reload(tab: Long) = replace(tab) { fixture.ui { fixture.tab(tab).mWebView.reload() } }

        /** 読み込みを始めてから終わるまでに、広告の要素が画面に描かれていた時間を見る。 */
        fun expectNeverShown(tab: Long, name: String) {
            fixture.await("$name のページ", timeout = 15_000) { runCatching { value(tab, "window.__shown>=0") }.getOrNull() == "true" }
            awaitLoaded(tab)
            val shown = value(tab, "Math.round(window.__shown)").toInt()
            android.util.Log.i("AdBlockOpening", "$name: 広告の要素が見えていた時間 ${shown}ms")
            if (shown > SHOWN_LIMIT_MS) wrong += "$name: 広告の要素が ${shown}ms 見えていた"
        }

        fun expectShown(tab: Long, name: String) {
            fixture.await("$name のページ", timeout = 15_000) { runCatching { value(tab, "!!document.querySelector('.citrus-hide')") }.getOrNull() == "true" }
            val shown = state(tab)
            if (shown != "前半の広告が動いた 後半の広告が動いた 要素が見える") wrong += "$name: 除外したのに止めている（$shown）"
        }

        fun expectShownAndClose(tab: Long, name: String) {
            expectShown(tab, name)
            select(id)
            fixture.onActivity { it.removeTab(it.indexOf(tab)) }
        }

        fun expectBlockedAndClose(tab: Long, name: String) {
            expectBlocked(tab, name)
            select(id)
            fixture.onActivity { it.removeTab(it.indexOf(tab)) }
        }

        /** 利用者と同じく、画面の下の半分に置いたリンクやボタンを指で押す。 */
        fun tap(tab: Long) {
            fixture.await("画面が操作を受け取れる") { fixture.onActivity { it.hasWindowFocus() } }
            Thread.sleep(150)
            val (x, y) = fixture.ui {
                val view = fixture.tab(tab).mWebView.webView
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

    private companion object {
        /** 最初の描画と同時に隠れなくても、目に留まらない長さ。 */
        const val SHOWN_LIMIT_MS = 100

        /** 広告の要素が見える状態で描かれた時間を、描画のたびに足す。 */
        const val SHOWN_PROBE = "<script>window.__shown=0;(function(last){requestAnimationFrame(function frame(now){" +
            "var ad=document.querySelector('.citrus-hide');if(ad&&ad.offsetHeight>0)window.__shown+=now-last;" +
            "last=now;requestAnimationFrame(frame)})})(performance.now())</script>"
    }

    private class Server : AutoCloseable {
        private val server = ServerSocket(0, 32, InetAddress.getByName("127.0.0.1"))
        /** 広告のあるページを返すときに、画面の処理を少しの間ふさぐ。起動の直後など、画面の処理が遅れるときにあたる。 */
        @Volatile var busy = false
        private val area = "style='position:fixed;left:0;top:50%;width:100%;height:50%;background:#cde'"
        private val listener = thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { runCatching { socket.use(::answer) } }
            }
        }

        private fun page(body: String) = "<!doctype html><meta name=viewport content='width=device-width'><title>試験</title>$body"

        private fun answer(socket: java.net.Socket) {
            val reader = socket.getInputStream().bufferedReader()
            val path = (reader.readLine() ?: return).split(' ')[1].substringBefore('?')
            while (!reader.readLine().isNullOrEmpty()) Unit
            if (path == "/redirect") {
                socket.getOutputStream().write("HTTP/1.1 302 Found\r\nLocation: /ad\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                return
            }
            val isAd = path.endsWith("/ad")
            // 実際の回線のように、応答が少し遅れて届く。
            if (isAd) Thread.sleep(300)
            if (isAd && busy) android.os.Handler(android.os.Looper.getMainLooper()).post { Thread.sleep(400) }
            val isSlow = path.startsWith("/slow/") || path.startsWith("/worker/slow/")
            if (path == "/late.png") Thread.sleep(1_500)
            val first = when {
                isAd && isSlow -> page(SHOWN_PROBE + "<div class=citrus-hide style='height:200px;background:#fc8'>広告</div>" + "<p>本文</p>".repeat(200))
                path == "/slow/blank" -> page("<a href=/slow/ad target=_blank $area>開く</a>")
                isAd -> page("<script src='/citrus-ad.js?early$path'></script><div class=citrus-hide>広告</div>" + "<p>本文</p>".repeat(200))
                path == "/go" -> page("<a href=/redirect $area>開く</a>")
                path == "/excluded/blank" -> page("<a href=/excluded/ad target=_blank $area>開く</a>")
                path == "/blank" -> page("<a href=/ad target=_blank $area>開く</a>")
                path == "/popup" -> page("<button $area onclick=\"window.open('/ad')\">開く</button>")
                path == "/late" -> page("<button $area onclick=\"var w=window.open('about:blank');setTimeout(function(){w.location.href='/ad'},300)\">開く</button>")
                path == "/worker/plain" -> page("<div class=citrus-hide>広告</div><p>本文")
                path.endsWith("/register") -> page("<script>navigator.serviceWorker.register('${path.substringBeforeLast('/')}/sw.js').then(function(){return navigator.serviceWorker.ready})" +
                    ".then(function(){window.__worker='ready'},function(error){window.__worker=String(error)})</script>")
                // ページ本体だけを Service Worker が返す。
                path == "/worker/sw.js" -> "self.addEventListener('fetch',function(e){if(e.request.mode==='navigate')e.respondWith(fetch(e.request))});"
                // ページのすべての通信を Service Worker が受け持つ。
                path == "/all/sw.js" -> "self.addEventListener('fetch',function(e){e.respondWith(fetch(e.request))});"
                path == "/citrus-ad.js" -> "window[document.currentScript.src.indexOf('early')>0?'__early':'__late']=1"
                else -> ""
            }.toByteArray()
            // スクリプトのアドレスはページごとに分ける。同じだと、ほかのページで止めた空の応答を WebView が使い回す。
            // 広告のあるページは、途中まで送って待つ。読み込みの途中で表示が始まる、ふつうの大きさのページにあたる。
            // Service Worker が受け持つページでは、別のサイトへの通信も見る。ページのアドレスはサイトの名前までしか付いてこない。
            val lateHost = if (path.startsWith("/all/")) "http://localhost:${server.localPort}" else ""
            val second = if (isAd && isSlow) "<img src=/late.png><p>終わり".toByteArray() else if (isAd) "<script src='$lateHost/citrus-ad.js?late$path'></script><p>終わり".toByteArray() else ByteArray(0)
            val type = if (path.endsWith(".js")) "text/javascript" else "text/html; charset=utf-8"
            val cache = if (path.startsWith("/cached/")) "max-age=600" else "no-store"
            val output = socket.getOutputStream()
            output.write("HTTP/1.1 200 OK\r\nCache-Control: $cache\r\nContent-Type: $type\r\nContent-Length: ${first.size + second.size}\r\nConnection: close\r\n\r\n".toByteArray())
            output.write(first)
            output.flush()
            if (isAd) Thread.sleep(if (isSlow) 2_000 else 600)
            output.write(second)
            output.flush()
        }

        fun url(path: String) = "http://127.0.0.1:${server.localPort}$path"

        override fun close() {
            server.close()
            listener.join(2_000)
        }
    }
}
