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

package io.github.ajichama.citrusbrowser.legacy.tab.manager

import io.github.ajichama.citrusbrowser.webview.CustomWebView
import io.github.ajichama.citrusbrowser.webview.WebViewType

interface WebViewProvider {
    /** [privateTab] が true なら、プライベートタブの WebView を作る（#15）。 */
    fun makeWebView(@WebViewType cacheType: Int, privateTab: Boolean): CustomWebView

    /** 操作でそのタブだけ切り替えた設定を、ページを開き直す前の WebView に当てる（#69）。 */
    fun applyTabSwitches(web: CustomWebView, data: TabIndexData)
}