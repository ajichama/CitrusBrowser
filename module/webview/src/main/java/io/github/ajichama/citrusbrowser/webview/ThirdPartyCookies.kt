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

@file:JvmName("ThirdPartyCookies")

package io.github.ajichama.citrusbrowser.webview

import android.webkit.CookieManager
import android.webkit.WebView

/**
 * ほかのサイトの Cookie を許すかを、この WebView に当てる。
 * 書き込むと、値が同じでも、戻る操作のために残してある前のページを WebView が捨てるので、違うときだけ書き込む（#125）。
 */
fun WebView.applyThirdPartyCookies(manager: CookieManager, accept: Boolean) {
    if (manager.acceptThirdPartyCookies(this) != accept) manager.setAcceptThirdPartyCookies(this, accept)
}
