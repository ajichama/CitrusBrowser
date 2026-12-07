/*
 * Copyright (C) 2026 CitrusBrowser contributors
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

package io.github.ajichama.citrusbrowser.browser

import io.github.ajichama.citrusbrowser.core.utility.utils.BrowserSchemeCompat
import java.util.Locale

/**
 * ページの中から始まった移動（リンク・スクリプト・リダイレクト）で、アプリの内部の機能をどこまで使わせるかの判定。
 * 利用者が URL 欄やブックマークから開いた URL には使わない（今までどおり、すべての内部の URL を開ける）。
 */
internal object PageNavigationPolicy {

    /** ページから開かせてよい citrus: の項目。download-file は、アプリが渡した秘密の鍵で別に守っている。 */
    private val ACTIONS_ALLOWED_FROM_PAGES = setOf("download-file", "speeddial", "home")

    /**
     * 移動の元のページが、アプリの内部のページ（citrus:）でなければ true。
     * 元のページが無い（新しいウィンドウの最初の移動）、about:blank（ページが書き込める）、data:・file: も外部として扱う。
     */
    fun isFromWebContent(sourceUrl: String?): Boolean {
        val scheme = sourceUrl?.substringBefore(':', "")?.takeIf { it.isNotEmpty() } ?: return true
        return !"citrus".equals(BrowserSchemeCompat.normalizeScheme(scheme), ignoreCase = true)
    }

    /** citrus: の項目（citrus:settings なら settings）を、この元のページからの移動で開いてよいか。 */
    fun allowsInternalAction(action: String, fromWebContent: Boolean): Boolean =
        !fromWebContent || action.lowercase(Locale.ENGLISH) in ACTIONS_ALLOWED_FROM_PAGES

    /**
     * intent: をほかのアプリへ渡してよいか。ページからの intent: は、開く先のデータ（URL）かアプリの指定を持つものだけを渡す。
     * どちらも無いと、データの無い移動を受け付ける端末の画面が無差別に候補になり、アプリを選ぶ画面などが出るため。
     */
    fun allowsExternalIntent(fromWebContent: Boolean, hasData: Boolean, hasPackage: Boolean): Boolean =
        !fromWebContent || hasData || hasPackage

    /** intent: の browser_fallback_url として読み込んでよいか。ページへの移動（http・https）だけを許す。 */
    fun isAllowedFallbackUrl(url: String?): Boolean {
        val scheme = url?.trim()?.substringBefore(':', "")?.lowercase(Locale.ENGLISH) ?: return false
        return scheme == "http" || scheme == "https"
    }
}
