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

package io.github.ajichama.citrusbrowser.adblock

import android.net.Uri
import android.webkit.WebResourceRequest
import io.github.ajichama.citrusbrowser.adblock.core.ContentRequest
import io.github.ajichama.citrusbrowser.adblock.core.RequestClassification
import io.github.ajichama.citrusbrowser.adblock.core.requestOrigin

const val BROADCAST_ACTION_UPDATE_AD_BLOCK_DATA = "io.github.ajichama.citrusbrowser.adblock.broadcast.update.adblock"

fun WebResourceRequest.isThirdParty(pageUri: Uri): Boolean {
    return RequestClassification.isThirdParty(url.host, pageUri.host)
}


/** 主文書では遷移前の内部ページに依存せず、要求先をページの基準にする。 */
fun WebResourceRequest.getAdBlockPageUri(currentPageUri: Uri): Uri = if (isForMainFrame) url else currentPageUri

fun WebResourceRequest.getContentRequest(pageUri: Uri): ContentRequest {
    val effectivePageUri = getAdBlockPageUri(pageUri)
    return ContentRequest(url, effectivePageUri, RequestClassification.contentType(isForMainFrame, url.scheme, url.path, requestHeaders),
        isThirdParty(effectivePageUri), method ?: "GET")
}

/** Service Worker の通信の、元のページ。別のサイトへの通信では、サイトの名前（オリジン）までしか分からない。分からなければ null。 */
fun WebResourceRequest.getServiceWorkerPageUri(): Uri? = RequestClassification.workerPage(requestHeaders)?.let(Uri::parse)

/** Service Worker の通信が、ページ本体か枠のページの読み込みか。Service Worker の通信では isForMainFrame は常に false になる。 */
val WebResourceRequest.isServiceWorkerNavigation: Boolean get() = RequestClassification.isNavigation(requestHeaders)

/** 差し替えた応答に付ける、要求元のオリジン（Origin ヘッダー、なければページのオリジン）。 */
fun WebResourceRequest.getRequestOrigin(pageUri: Uri): String? = requestOrigin(requestHeaders, getAdBlockPageUri(pageUri))
