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

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.SystemClock
import android.webkit.PermissionRequest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.browser.BrowserActivity
import io.github.ajichama.citrusbrowser.favicon.FaviconManager
import io.github.ajichama.citrusbrowser.legacy.speeddial.SpeedDial
import io.github.ajichama.citrusbrowser.legacy.tab.manager.MainTabData
import io.github.ajichama.citrusbrowser.legacy.speeddial.SpeedDialManager
import io.github.ajichama.citrusbrowser.legacy.webrtc.WebPermissionsDatabase
import io.github.ajichama.citrusbrowser.legacy.webrtc.WebRtcPermission
import io.github.ajichama.citrusbrowser.legacy.webrtc.core.WebRtcRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/**
 * プライベートタブで開いたサイトの痕跡を残さないことを確かめる。
 * 履歴に加えて、サイトのアイコン（ファビコン）とスピードダイヤルのアイコンも保存せず、
 * カメラ・マイクの許可も保存しない（保存済みの選択も使わず、毎回聞く）。
 */
@RunWith(AndroidJUnit4::class)
class PrivateTabTracesTest {
    @Test(timeout = 180_000)
    fun privateTabDoesNotFetchOrSaveSiteIcons() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val server = LoopbackFilterServer()
        val dials = SpeedDialManager(app)
        try {
            // スピードダイヤルに登録する。サイトのアイコンを使う登録は、次にそのサイトを開いたときにアイコンを取りに行く。
            dials.update(SpeedDial(server.pageUrl, "private-tab-traces", null, true))
            withEngineNavigationFixture { fixture ->
                val favicons = fixture.onActivity {
                    BrowserActivity::class.java.getDeclaredField("faviconManager").apply { isAccessible = true }.get(it) as FaviconManager
                }

                // プライベートタブから開いたタブはプライベートになるので、比べる通常のタブは先に作っておく。
                val normalTab = fixture.newTab()
                assertFalse("比べるタブが通常のタブではありません", fixture.ui { fixture.tab(normalTab).mWebView.isPrivate })

                val before = fixture.onActivity { fixture.ids() }
                fixture.onActivity { it.openInNewPrivateTab(server.pageUrl) }
                val privateTab = fixture.adoptNewTabs(before).single()
                assertTrue("プライベートタブとして開いていません", fixture.ui { fixture.tab(privateTab).mWebView.isPrivate })
                fixture.await("プライベートタブの読み込み", timeout = 30_000) {
                    server.pageRequests() > 0 && fixture.ui { !fixture.tab(privateTab).isInPageLoad }
                }
                // ファビコンは、WebView がアプリへ知らせるかどうかがタイミングで揺れるので、知らせたときと同じ経路（タブの ChromeClient）へ渡す。
                val icon = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
                fixture.ui { receiveIcon(fixture.tab(privateTab), icon) }
                // スピードダイヤルのアイコンの取得と、ファビコンの保存（別のスレッド）が走る時間を与える。
                SystemClock.sleep(ICON_WAIT_MS)
                assertEquals("プライベートタブから、スピードダイヤルのアイコンを取りに行きました", 0, server.touchIconRequests())
                assertNull("プライベートタブで開いたサイトのファビコンが保存されました", favicons[server.pageUrl])

                // 通常のタブでは、アイコンを取りに行き、ファビコンを保存する（テストの前提が成り立つことの確認）。
                fixture.onActivity {
                    it.setCurrentTab(it.indexOf(normalTab))
                    it.loadUrl(fixture.tab(normalTab), server.pageUrl, false)
                }
                fixture.await("通常のタブでスピードダイヤルのアイコンを取りに行く", timeout = 30_000) { server.touchIconRequests() > 0 }
                fixture.ui { receiveIcon(fixture.tab(normalTab), icon) }
                fixture.await("通常のタブでファビコンを保存する", timeout = 10_000) { favicons[server.pageUrl] != null }
            }
        } finally {
            dials.all.filter { it.url == server.pageUrl }.forEach { dials.delete(it.id) }
            server.close()
        }
    }

    @Test(timeout = 60_000)
    fun privateTabAsksForCameraEveryTimeAndSavesNothing() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val database = WebPermissionsDatabase.newInstance(app)
        try {
            val dao = database.webPermissionsDao()
            // 共有のものを使うと、ほかのタブで選んだ結果が入っていることがあるので、このテストだけのものを作る。
            val permission = WebRtcPermission(dao)
            val host = "webrtc-private-${UUID.randomUUID()}.invalid"
            val asker = GrantingRequest()
            repeat(2) {
                val request = FakePermissionRequest(Uri.parse("https://$host/"))
                permission.requestPermission(request, asker, isPrivate = true)
                assertArrayEquals(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE), withTimeout(10_000) { request.result.await() })
            }
            assertEquals("プライベートタブでは、要求のたびに利用者に聞く", 2, asker.asked.get())
            assertNull("プライベートタブで選んだ許可が保存されました", dao.get(host))
        } finally {
            database.close()
        }
    }

    /** WebView がページのアイコンを受け取ったときと同じく、タブの ChromeClient へ渡す。 */
    private fun receiveIcon(tab: MainTabData, icon: Bitmap) {
        val web = tab.mWebView.webView
        requireNotNull(web.webChromeClient).onReceivedIcon(web, icon)
    }

    /** 利用者が毎回「許可」を選び、端末の権限もある場合。 */
    private class GrantingRequest : WebRtcRequest {
        val asked = AtomicInteger()
        override suspend fun requestPermissions(permissions: List<String>): Boolean = true
        override fun requestPagePermission(host: String, resources: Array<String>, onGrant: (Boolean) -> Unit) {
            asked.incrementAndGet()
            onGrant(true)
        }
    }

    /** ページがカメラを求めたときの要求。許可した資源（拒否なら null）を [result] に入れる。 */
    private class FakePermissionRequest(private val uri: Uri) : PermissionRequest() {
        val result = CompletableDeferred<Array<String>?>()
        override fun getOrigin(): Uri = uri
        override fun getResources(): Array<String> = arrayOf(RESOURCE_VIDEO_CAPTURE)
        override fun grant(resources: Array<String>) { result.complete(resources) }
        override fun deny() { result.complete(null) }
    }

    private companion object {
        const val ICON_WAIT_MS = 3_000L
    }
}
