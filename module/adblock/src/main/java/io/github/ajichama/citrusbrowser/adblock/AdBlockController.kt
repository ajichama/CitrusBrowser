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

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import io.github.ajichama.citrusbrowser.adblock.core.*
import io.github.ajichama.citrusbrowser.adblock.filter.ContentFilter
import io.github.ajichama.citrusbrowser.adblock.filter.unified.element.ElementContainer
import io.github.ajichama.citrusbrowser.adblock.filter.unified.getFilterDir
import io.github.ajichama.citrusbrowser.adblock.repository.abp.AbpDao
import io.github.ajichama.citrusbrowser.adblock.repository.original.AdBlockManager
import io.github.ajichama.citrusbrowser.core.utility.extensions.getNoCacheResponse
import io.github.ajichama.citrusbrowser.core.utility.utils.IOUtils
import io.github.ajichama.citrusbrowser.core.utility.utils.getMimeType
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import java.io.ByteArrayInputStream

class AdBlockController(private val context: Context, private val abpDao: AbpDao) {
    companion object {
        private const val SCRIPTLET_WAIT_MS = 200L

        @Volatile private var preloaded: Deferred<LoadedFilters>? = null

        /**
         * ブラウザの画面を組み立てる前に、フィルタを読み始める（#55）。
         * 起動の直後は、ページの通信がフィルタの読み込みを待つため、早く始めるほど表示が早くなる。
         * 結果は、最初に作られる [AdBlockController] が1回だけ受け取る。
         */
        fun preload(context: Context, abpDao: AbpDao) {
            if (preloaded != null) return
            val app = context.applicationContext
            preloaded = GlobalScope.async(Dispatchers.IO) { loadFilters(app, abpDao, AdBlockManager(app)) }
        }

        @Synchronized private fun takePreloaded(): Deferred<LoadedFilters>? = preloaded?.also { preloaded = null }

        private suspend fun loadFilters(context: Context, abpDao: AbpDao, manager: AdBlockManager): LoadedFilters =
            AbpLoader(context.getFilterDir(), abpDao.getAll()).use { abpLoader ->
                // 子の読込処理がすべて完了・取消されてから ZIP のファイル記述子を閉じる。
                coroutineScope {
                    val network = async { abpLoader.loadNetworkRules() }
                    val allowPage = async {
                        FilterContainer().also {
                            manager.getCachedMatcherList(AdBlockManager.ALLOW_PAGE_TABLE_NAME).forEach(it::plusAssign)
                        }
                    }
                    val cosmetic = if (AppPrefs.isAbpUseElementHide.get()) {
                        // scriptlet は別の入れ物に分け、フレームごとの照合で汎用 CSS 規則をたどらない。
                        val elementFilter = async {
                            val css = ElementContainer()
                            val scriptlets = ElementContainer()
                            abpLoader.loadAllElementFilter().forEach {
                                if (Scriptlets.isStored(it.selector)) scriptlets += it else css += it
                            }
                            css to scriptlets
                        }
                        val (css, scriptlets) = elementFilter.await()
                        CosmeticFiltering(network.await().cosmetic, css, scriptlets)
                    } else null
                    val rules = network.await()
                    LoadedFilters(Blocker(allowPage.await(), rules.allow, rules.deny, rules.important, rules.redirectRules, rules.navigation), cosmetic)
                }
            }
    }

    private class LoadedFilters(val blocker: Blocker, val cosmetic: CosmeticFiltering?)

    private val dummyImage: ByteArray = IOUtils.readByte(context.resources.assets.open("blank.png"))
    private val silentAudio: ByteArray by lazy { IOUtils.readByte(context.resources.assets.open("adblock/noop-0.1s.mp3")) }
    private val dummy = WebResourceResponse("text/plain", "UTF-8", EmptyInputStream())

    private val manager: AdBlockManager = AdBlockManager(context)
    @Volatile private var adBlocker: Blocker? = null
    @Volatile private var elementBlocker: CosmeticFiltering? = null
    private val loadGate = AdBlockLoadGate()

    init {
        update()
    }

    fun update() {
        val ticket = loadGate.begin()
        val pending = takePreloaded()
        GlobalScope.launch(Dispatchers.IO) {
            try {
                // 起動時に読み始めた分があれば使う。失敗していたら、ここで読み直す。
                val loaded = pending?.let { runCatching { it.await() }.getOrNull() }
                    ?: loadFilters(context, abpDao, manager)
                loadGate.publish(ticket) {
                    adBlocker = loaded.blocker
                    elementBlocker = loaded.cosmetic
                }
            } finally {
                loadGate.finish(ticket)
            }
        }
    }

    fun isWhitePage(pageUrl: Uri): Boolean {
        loadGate.await()
        return adBlocker?.isWhitePage(pageUrl) ?: false
    }

    fun isBlock(contentRequest: ContentRequest): ContentFilter? {
        loadGate.await()
        return adBlocker?.isBlock(contentRequest)
    }

    /**
     * 遮断した要求への応答。redirect の資源があればそれを返す。
     * origin（要求元のオリジン）を渡すと、別オリジンへの fetch・XHR でもページが資源を読めるよう CORS のヘッダーを付ける。
     */
    fun createDummy(uri: Uri, filter: ContentFilter? = null, origin: String? = null): WebResourceResponse {
        redirectResponse(filter)?.let { return it.allowingOrigin(origin) }
        val mimeType = getMimeType(uri.toString())
        return if (mimeType.startsWith("image/")) {
            WebResourceResponse("image/png", null, ByteArrayInputStream(dummyImage))
        } else {
            dummy
        }
    }

    // 原本の資源集を取り込まず、既知の空資源と独自の代替資源だけを種別に合わせて返す。毎回新しい応答を作る。
    private fun redirectResponse(filter: ContentFilter?): WebResourceResponse? =
        when (filter?.contentType?.and(ContentRequest.REDIRECT_MASK)) {
            ContentRequest.REDIRECT_SCRIPT -> WebResourceResponse("application/javascript", "UTF-8", EmptyInputStream())
            ContentRequest.REDIRECT_STYLE -> WebResourceResponse("text/css", "UTF-8", EmptyInputStream())
            ContentRequest.REDIRECT_IMAGE -> WebResourceResponse("image/png", null, ByteArrayInputStream(dummyImage))
            ContentRequest.REDIRECT_FRAME -> WebResourceResponse("text/html", "UTF-8", EmptyInputStream())
            ContentRequest.REDIRECT_AUDIO -> WebResourceResponse("audio/mpeg", null, ByteArrayInputStream(silentAudio))
            ContentRequest.REDIRECT_SURROGATE -> Surrogates.resource(filter.contentType)?.let { Surrogates.response(context, it) }
                ?: WebResourceResponse("text/plain", "UTF-8", EmptyInputStream())
            ContentRequest.REDIRECT_EMPTY -> WebResourceResponse("text/plain", "UTF-8", EmptyInputStream())
            else -> null
        }

    fun createMainFrameDummy(context: Context, uri: Uri, pattern: String): WebResourceResponse {
        val builder = StringBuilder("<meta charset=utf-8>" +
            "<meta content=\"width=device-width,initial-scale=1,minimum-scale=1\"name=viewport>" +
            "<style>body{padding:5px 15px;background:#fafafa}body,p{text-align:center}p{margin:20px 0 0}" +
            "pre{margin:5px 0;padding:5px;background:#ddd}</style><title>")
            .append(context.getText(R.string.pref_ad_block))
            .append("</title><p>")
            .append(context.getText(R.string.ad_block_blocked_page))
            .append("<pre>")
            .append(uri)
            .append("</pre><p>")
            .append(context.getText(R.string.ad_block_blocked_filter))
            .append("<pre>")
            .append(pattern)
            .append("</pre>")

        return getNoCacheResponse("text/html", builder)
    }

    /**
     * フレームの URL に適用する scriptlet を JSON 配列で返す（JavaScript ブリッジのスレッドから呼ぶ）。
     * 要素フィルタを無効にしている場合は、scriptlet も適用しない。
     */
    fun scriptletsJson(frameUrl: String): String {
        val uri = Uri.parse(frameUrl)
        val scheme = uri.scheme?.lowercase()
        if ((scheme != "http" && scheme != "https") || uri.host.isNullOrEmpty()) return ScriptletInjection.EMPTY
        // 同期呼び出しの間はレンダラーが止まるため、読み込み中は長く待たずに何も適用しない。
        if (!loadGate.awaitAtMost(SCRIPTLET_WAIT_MS)) return ScriptletInjection.EMPTY
        val calls = elementBlocker?.scriptlets(uri) ?: return ScriptletInjection.EMPTY
        return if (calls.isEmpty()) ScriptletInjection.EMPTY else Scriptlets.toJson(calls)
    }

    /** 主フレームの GET の移動先を書き換える（removeparam・urlskip）。UI スレッドから呼ぶため、読み込み中は待たない。 */
    fun rewriteNavigation(url: Uri): String? {
        if (!loadGate.awaitAtMost(0)) return null
        return adBlocker?.rewriteNavigation(url)
    }

    fun loadScript(url: Uri): String? {
        val cosmetic = elementBlocker ?: return null

        return cosmetic.loadScript(url, AppPrefs.isAbpIgnoreGenericElement.get())
    }
}
