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

package io.github.ajichama.citrusbrowser.legacy.pattern.action

import android.webkit.CookieManager
import io.github.ajichama.citrusbrowser.legacy.tab.manager.MainTabData

class WebSettingResetAction(tabData: MainTabData) {
    private val userAgent: String?
    var javaScriptEnable: Boolean
        private set
    private val navLockEnable: Boolean
    var loadImage: Boolean
        private set
    private val thirdCookie: Boolean
    private val renderingMode: Int
    private val webTheme: Int
    var patternAction: WebSettingPatternAction? = null

    init {
        val settings = tabData.mWebView.webSettings
        userAgent = settings.userAgentString
        javaScriptEnable = settings.javaScriptEnabled
        navLockEnable = tabData.isNavLock
        loadImage = settings.loadsImagesAutomatically
        thirdCookie = CookieManager.getInstance().acceptThirdPartyCookies(tabData.mWebView.webView)
        renderingMode = tabData.mWebView.renderingMode
        webTheme = settings.webTheme
    }

    /**
     * 操作でそのタブのスクリプトを切り替えた。サイトごとの設定が決めている項目でなければ、設定が外れた後もその値を続ける（#69）。
     * [patternAction] が null なのは、ヘルプのページのためにスクリプトを動かしている間。
     */
    fun onJavaScriptSwitched(enabled: Boolean) {
        if (patternAction?.javaScriptSetting == WebSettingPatternAction.UNDEFINED) javaScriptEnable = enabled
    }

    /** 操作でそのタブの画像を切り替えた。扱いは [onJavaScriptSwitched] と同じ。 */
    fun onLoadImageSwitched(enabled: Boolean) {
        val pattern = patternAction
        if (pattern == null || pattern.loadImage == WebSettingPatternAction.UNDEFINED) loadImage = enabled
    }

    fun reset(tab: MainTabData) {
        val settings = tab.mWebView.webSettings

        settings.userAgentString = userAgent
        settings.javaScriptEnabled = javaScriptEnable
        tab.isNavLock = navLockEnable
        settings.loadsImagesAutomatically = loadImage
        tab.cookieMode = MainTabData.COOKIE_UNDEFINED
        CookieManager.getInstance().run {
            setAcceptCookie(tab.isEnableCookie)
            setAcceptThirdPartyCookies(tab.mWebView.webView, thirdCookie)
        }
        tab.renderingMode = renderingMode
        settings.webTheme = webTheme
    }
}
