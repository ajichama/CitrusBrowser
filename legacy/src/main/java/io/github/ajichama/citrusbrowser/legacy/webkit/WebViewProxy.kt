/*
 * Copyright (C) 2017-2021 Hazuki
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.github.ajichama.citrusbrowser.legacy.webkit

import android.webkit.ServiceWorkerClient
import android.webkit.ServiceWorkerController
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import androidx.annotation.MainThread
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import io.github.ajichama.citrusbrowser.core.utility.log.ErrorReport
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

/**
 * プロキシの設定を WebView に当てる。
 * 当て終わるのは少し後（非同期）で、その前に始まった要求はプロキシを通らずに直接つながる（#81）。
 * そのため、ページの要求は [blockUntilApplied] で待たせる。
 */
object WebViewProxy {
    private const val TIMEOUT_SECONDS = 15L

    private var current: ProxySetting? = null
    private var guardsServiceWorker = false
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    @Volatile
    private var applied = CountDownLatch(0)

    /** 今の設定。無効のときと、書き方が誤っていて使えないときは null。 */
    fun setting(): ProxySetting? = saved()?.takeIf { it.isValid }

    private fun saved() = ProxySetting.of(AppPrefs.proxy_set.get(), AppPrefs.proxy_address.get(),
        AppPrefs.proxy_https_set.get(), AppPrefs.proxy_https_address.get())

    /** 設定が変わったときの処理を足す。 */
    fun addOnChangedListener(listener: () -> Unit) {
        listeners += listener
    }

    /** 保存してある設定を WebView に当てる。変わっていなければ何もしない。設定の書き方が誤っていて使えないときは false。 */
    @MainThread
    fun sync(): Boolean {
        val usable = saved()?.isValid != false
        val next = setting()
        if (next == current) return usable
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) return false

        val previous = applied
        val latch = CountDownLatch(1)
        val executor = Executor { it.run() }
        applied = latch
        try {
            if (next == null) {
                ProxyController.getInstance().clearProxyOverride(executor) { latch.countDown() }
            } else {
                guardServiceWorker()
                ProxyController.getInstance().setProxyOverride(next.toConfig(), executor) { latch.countDown() }
            }
        } catch (e: IllegalArgumentException) {
            ErrorReport.printAndWriteLog(e)
            applied = previous
            return false
        }
        current = next
        listeners.forEach { it() }
        return usable
    }

    /**
     * プロキシを当て終わるまで待つ。main 以外のスレッドで呼ぶ。
     * 待っても終わらないときは、直接つながないように、要求の代わりに返すエラーの応答を返す。
     */
    fun blockUntilApplied(): WebResourceResponse? {
        val latch = applied
        if (latch.count == 0L || latch.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)) return null
        return WebResourceResponse("text/plain", "UTF-8", 503, "Proxy is not ready", emptyMap(), "Proxy is not ready".byteInputStream())
    }

    /** Service Worker の要求はページの要求と別の口を通るので、同じように待たせる。 */
    private fun guardServiceWorker() {
        if (guardsServiceWorker) return
        guardsServiceWorker = true
        ServiceWorkerController.getInstance().setServiceWorkerClient(object : ServiceWorkerClient() {
            override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? = blockUntilApplied()
        })
    }

    private fun ProxySetting.toConfig() = ProxyConfig.Builder().apply {
        if (https == null) {
            addProxyRule(http)
        } else {
            addProxyRule(http, ProxyConfig.MATCH_HTTP)
            addProxyRule(https, ProxyConfig.MATCH_HTTPS)
        }
    }.build()
}
