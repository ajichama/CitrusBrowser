/*
 * Copyright (C) 2027 CitrusBrowser contributors
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
 */

package io.github.ajichama.citrusbrowser.legacy.webkit

import android.webkit.ServiceWorkerClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import androidx.annotation.MainThread
import io.github.ajichama.citrusbrowser.webview.PrivateBrowsing

/**
 * Service Worker の通信の受け取り口。Service Worker の通信は WebView の受け取り口（WebViewClient）に来ないので、
 * プロキシの待ち（#81）と、広告ブロックなどの規則（#184）をここで当てる。
 *
 * 受け取り口はプロファイルごとに1つで、プライベートタブは通常のタブと別になる。どのタブの通信かは分からない。
 */
object ServiceWorkerRequests {
    fun interface Handler {
        /** 代わりに返す応答。そのまま通信させるなら null。通信のスレッドで呼ぶ。 */
        fun handle(request: WebResourceRequest, isPrivate: Boolean): WebResourceResponse?
    }

    /** 規則を当てる処理。画面が持つので、画面を閉じるときに [release] で外す。 */
    @Volatile
    private var handler: Handler? = null

    private val client = Client(false)
    private val privateClient = Client(true)

    fun handleWith(handler: Handler) {
        this.handler = handler
    }

    /** [handler] を外す。作り直した画面がもう替えていれば、何もしない。 */
    fun release(handler: Handler) {
        if (this.handler === handler) this.handler = null
    }

    /**
     * WebView を作ったときに、何かを読み込む前に呼ぶ。
     * プライベートタブのプロファイルは、使い終わると消えて作り直されるので、そのたびに付け直す。
     */
    @MainThread
    fun install(isPrivate: Boolean) {
        PrivateBrowsing.serviceWorkerController(isPrivate).setServiceWorkerClient(if (isPrivate) privateClient else client)
    }

    private class Client(private val isPrivate: Boolean) : ServiceWorkerClient() {
        override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? =
            WebViewProxy.blockUntilApplied() ?: handler?.handle(request, isPrivate)
    }
}
