/*
 * Copyright (C) 2017-2019 Hazuki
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

package io.github.ajichama.citrusbrowser.webview

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.net.http.SslError
import android.os.Message
import android.view.KeyEvent
import android.webkit.*

open class CustomWebViewClient : WebViewClient() {
    open fun doUpdateVisitedHistory(web: CustomWebView, url: String, isReload: Boolean) {}

    override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
        if (view is CustomWebView)
            doUpdateVisitedHistory(view as CustomWebView, url, isReload)
    }

    open fun onFormResubmission(web: CustomWebView, dontResend: Message, resend: Message) {
        dontResend.sendToTarget()
    }

    override fun onFormResubmission(view: WebView, dontResend: Message, resend: Message) {
        if (view is CustomWebView)
            onFormResubmission(view as CustomWebView, dontResend, resend)
        else
            dontResend.sendToTarget()
    }

    open fun onLoadResource(web: CustomWebView, url: String) {}

    override fun onLoadResource(view: WebView, url: String) {
        if (view is CustomWebView)
            onLoadResource(view as CustomWebView, url)
    }

    open fun onPageFinished(web: CustomWebView, url: String) {}

    override fun onPageFinished(view: WebView, url: String) {
        if (view is CustomWebView)
            onPageFinished(view as CustomWebView, url)
    }

    open fun onPageStarted(web: CustomWebView, url: String, favicon: Bitmap?) {}

    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
        if (view is CustomWebView)
            onPageStarted(view as CustomWebView, url, favicon)
    }

    open fun onDomContentLoaded(web: CustomWebView) {}

    open fun onPageChanged(web: CustomWebView, url: String, originalUrl: String, progress: Int, isLoading: Boolean) {}

    open fun onReceivedHttpAuthRequest(web: CustomWebView, handler: HttpAuthHandler, host: String, realm: String) {
        handler.cancel()
    }

    override fun onReceivedHttpAuthRequest(view: WebView, handler: HttpAuthHandler, host: String, realm: String) {
        if (view is CustomWebView)
            onReceivedHttpAuthRequest(view as CustomWebView, handler, host, realm)
        else
            handler.cancel()
    }

    open fun onReceivedLoginRequest(view: CustomWebView, realm: String, account: String?, args: String?) {}

    override fun onReceivedLoginRequest(view: WebView, realm: String, account: String?, args: String?) {
        if (view is CustomWebView)
            onReceivedLoginRequest(view as CustomWebView, realm, account, args)
    }

    open fun onReceivedSslError(web: CustomWebView, handler: SslErrorHandler, error: SslError) {
        handler.cancel()
    }

    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
        if (view is CustomWebView)
            onReceivedSslError(view as CustomWebView, handler, error)
        else
            handler.cancel()
    }

    open fun onReceivedError(view: CustomWebView, errorCode: Int, description: CharSequence, url: Uri) {}

    override fun onReceivedError(view: WebView?, request: WebResourceRequest, error: WebResourceError) {
        if (request.isForMainFrame && view is CustomWebView)
            onReceivedError(view as CustomWebView, error.errorCode, error.description, request.url)
    }

    @Suppress("OverridingDeprecatedMember")
    override fun onReceivedError(view: WebView?, errorCode: Int, description: String, failingUrl: String) {
        if (view is CustomWebView)
            onReceivedError(view as CustomWebView, errorCode, description, Uri.parse(failingUrl))
    }

    open fun onScaleChanged(view: CustomWebView, oldScale: Float, newScale: Float) {}

    override fun onScaleChanged(view: WebView, oldScale: Float, newScale: Float) {
        if (view is CustomWebView)
            onScaleChanged(view as CustomWebView, oldScale, newScale)
    }

    open fun onUnhandledKeyEvent(view: CustomWebView, event: KeyEvent) {}

    override fun onUnhandledKeyEvent(view: WebView, event: KeyEvent) {
        if (view is CustomWebView)
            onUnhandledKeyEvent(view as CustomWebView, event)
    }

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        return if (view is CustomWebView)
            shouldInterceptRequest(view as CustomWebView, view, request)
        else
            null
    }

    /** [page] は、要求を出したページの WebView。前のページを残すタブでは、裏のページのこともある。 */
    open fun shouldInterceptRequest(web: CustomWebView, page: WebView, request: WebResourceRequest): WebResourceResponse? = null

    /** [page] の主フレームが、リンクや転送で [url] への移動を始めた。アプリが処理した移動では呼ばない。 */
    open fun onMainFrameNavigation(web: CustomWebView, page: WebView, url: String) {}

    open fun shouldOverrideKeyEvent(web: CustomWebView, event: KeyEvent): Boolean = false

    override fun shouldOverrideKeyEvent(view: WebView, event: KeyEvent): Boolean {
        return if (view is CustomWebView)
            shouldOverrideKeyEvent(view as CustomWebView, event)
        else
            false
    }

    open fun shouldOverrideUrlLoading(web: CustomWebView, url: String, uri: Uri): Boolean = false

    /** 要求の方式と、主フレームの移動かが分かる場合の入口。既定では従来の入口へ渡す。 */
    open fun shouldOverrideUrlLoading(web: CustomWebView, url: String, uri: Uri, method: String?, isForMainFrame: Boolean): Boolean =
        shouldOverrideUrlLoading(web, url, uri)

    /** 利用者の操作（タップ等）を伴う移動か、サーバーのリダイレクトかも分かる場合の入口。 */
    open fun shouldOverrideUrlLoading(web: CustomWebView, url: String, uri: Uri, method: String?, isForMainFrame: Boolean, userGesture: Boolean, isRedirect: Boolean): Boolean =
        shouldOverrideUrlLoading(web, url, uri, method, isForMainFrame)

    @Suppress("OverridingDeprecatedMember")
    override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
        return if (view is CustomWebView)
            shouldOverrideUrlLoading(view as CustomWebView, url, Uri.parse(url))
        else
            false
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        return if (view is CustomWebView)
            shouldOverrideUrlLoading(view as CustomWebView, request.url.toString(), request.url, request.method, request.isForMainFrame,
                request.hasGesture(), request.isRedirect).also { handled ->
                if (!handled && request.isForMainFrame) onMainFrameNavigation(view as CustomWebView, view, request.url.toString())
            }
        else
            false
    }

    open fun onPageCommitVisible(web: CustomWebView, url: String) {}

    override fun onPageCommitVisible(view: WebView?, url: String?) {
        // 新しいタブの表示は、開く瞬間のちらつきを防ぐために背景を透明にしてある。ページが見えたら WebView の初期値の白に戻す。
        // 透明のままでは、背景を指定しないページで後ろの色が透け、文字と同じ色になることがある（#115）。暗い配色のページは WebView が暗く塗る。
        if (url != "about:blank") view?.setBackgroundColor(Color.WHITE)
        if (view is CustomWebView && url != null) {
            onPageCommitVisible(view as CustomWebView, url)
        }
    }
}
