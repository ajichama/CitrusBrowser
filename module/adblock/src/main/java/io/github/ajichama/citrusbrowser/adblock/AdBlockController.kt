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
import io.github.ajichama.citrusbrowser.core.utility.utils.BlankImage
import io.github.ajichama.citrusbrowser.core.utility.utils.IOUtils
import io.github.ajichama.citrusbrowser.core.utility.utils.getMimeType
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import androidx.annotation.VisibleForTesting
import io.github.ajichama.citrusbrowser.core.utility.log.ErrorReport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicInteger

class AdBlockController(private val context: Context, private val abpDao: AbpDao) {
    companion object {
        /** 文書の始まりのブリッジが、フィルタの読み込みを待つ上限。待つ間はレンダラーが止まる。 */
        const val SCRIPTLET_WAIT_MS = 200L

        // 読み込んだフィルタは、プロセスで1つにして共有する（#96）。この部品は、画面を作り直すたびと
        // 設定の画面から戻るたびに作り直されるが、読み込みの入力が前と同じなら読み直さない。
        private val loadGate = AdBlockLoadGate()
        @Volatile private var adBlocker: Blocker? = null
        @Volatile private var elementBlocker: CosmeticFiltering? = null

        private val lock = Any()
        /** 今のフィルタを読んだときの入力。null は、まだ読んでいない（または捨てた）こと。 */
        private var loadedInputs: String? = null
        /** 読み込み中の処理と、その入力。 */
        private var loading: Deferred<LoadedFilters>? = null
        private var loadingInputs: String? = null

        private val loads = AtomicInteger()

        /** フィルタを読み込んだ回数（読み直しが余分に起きていないかをテストで確かめるため）。 */
        @VisibleForTesting
        val filterLoadCount: Int get() = loads.get()

        /** 閉じるまで、フィルタの読み込み中と同じ状態にする（時間のかかる読み込みを、テストで確実に作るため）。 */
        @VisibleForTesting
        fun holdLoading(): AutoCloseable {
            val ticket = loadGate.begin()
            return AutoCloseable { loadGate.finish(ticket) }
        }

        /**
         * ブラウザの画面を組み立てる前に、フィルタを読み始める（#55）。
         * 起動の直後は、ページの通信がフィルタの読み込みを待つため、早く始めるほど表示が早くなる。
         * 後で作られる [AdBlockController] は、入力が同じなら、この読み込みの結果を待って使う。
         */
        fun preload(context: Context, abpDao: AbpDao) {
            refresh(context.applicationContext, abpDao, force = false)
        }

        /** 広告ブロックを止めたときに、読み込んだフィルタを捨ててメモリを返す。 */
        fun release() {
            synchronized(lock) {
                loading?.cancel()
                loading = null
                loadingInputs = null
                loadedInputs = null
                adBlocker = null
                elementBlocker = null
            }
        }

        /**
         * 読み込みの入力を調べ、前と変わっていれば読み直す。[force] は、入力に表れない変化（購読の中身の更新の通知など）で読み直すとき。
         * 入力を調べ終わるまでと、読み直しの間は、ページの通信の判定を待たせる（古いフィルタで判定しない）。
         */
        private fun refresh(context: Context, abpDao: AbpDao, force: Boolean) {
            val ticket = loadGate.begin()
            GlobalScope.launch(Dispatchers.IO) {
                try {
                    val manager = AdBlockManager(context)
                    val inputs = filterInputs(abpDao, manager)
                    val pending = synchronized(lock) {
                        when {
                            // 同じ入力を読み込み中なら、その結果を待つ（起動の直後の先読みと、画面の部品の作成が重なるとき）。
                            !force && inputs == loadingInputs -> loading
                            // 読み込み済みで入力も同じなら、読み直さない。
                            !force && loading == null && inputs == loadedInputs -> null
                            else -> {
                                // 前の読み込みは取り消し、新しい入力で読み直す。
                                loading?.cancel()
                                GlobalScope.async(Dispatchers.IO) { loadFilters(context, abpDao, manager) }.also {
                                    loading = it
                                    loadingInputs = inputs
                                }
                            }
                        }
                    } ?: return@launch
                    val loaded = try {
                        pending.await()
                    } catch (error: Throwable) {
                        synchronized(lock) {
                            if (loading === pending) {
                                loading = null
                                loadingInputs = null
                            }
                        }
                        // 取り消されたのは、新しい読み込みに替わったとき。それ以外の失敗は、今のフィルタのまま次の機会に読み直す。
                        if (error !is CancellationException) ErrorReport.printAndWriteLog(error)
                        return@launch
                    }
                    // 公開するのは、最後に始めた読み込みの結果だけ。同じ読み込みを待つ依頼が複数あれば、先に終わった方が公開する。
                    // 公開と「読み込み済み」の印を同じ鍵の中で行い、印があるのに結果が公開されていない間を作らない。
                    synchronized(lock) {
                        if (loading === pending) {
                            adBlocker = loaded.blocker
                            elementBlocker = loaded.cosmetic
                            loading = null
                            loadingInputs = null
                            loadedInputs = inputs
                        }
                    }
                } finally {
                    loadGate.finish(ticket)
                }
            }
        }

        /**
         * フィルタの読み込みの入力を、比べられる文字列にする。購読（有効・取得元・更新の時刻）、
         * ブロックリスト・許可リスト・除外ページの更新の時刻、要素の非表示の設定のどれかが変われば、違う値になる。
         */
        private suspend fun filterInputs(abpDao: AbpDao, manager: AdBlockManager): String = buildString {
            abpDao.getAll().sortedBy { it.entityId }.forEach {
                append(it.entityId).append(' ').append(it.enabled).append(' ').append(it.lastLocalUpdate).append(' ')
                    .append(it.lastModified).append(' ').append(it.url).append('\n')
            }
            append("deny ").append(manager.listUpdateTime(AdBlockManager.DENY_TABLE_NAME)).append('\n')
            append("allow ").append(manager.listUpdateTime(AdBlockManager.ALLOW_TABLE_NAME)).append('\n')
            append("allowPage ").append(manager.listUpdateTime(AdBlockManager.ALLOW_PAGE_TABLE_NAME)).append('\n')
            append("elementHide ").append(AppPrefs.isAbpUseElementHide.get())
        }

        private suspend fun loadFilters(context: Context, abpDao: AbpDao, manager: AdBlockManager): LoadedFilters {
            loads.incrementAndGet()
            return AbpLoader(context.getFilterDir(), abpDao.getAll()).use { abpLoader ->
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
                                // 新しい読み込みに替わったら、途中でやめる。
                                ensureActive()
                                if (Scriptlets.isStored(it.selector)) scriptlets += it else css += it
                            }
                            css to scriptlets
                        }
                        val (css, scriptlets) = elementFilter.await()
                        CosmeticFiltering(network.await().cosmetic, css, scriptlets)
                    } else null
                    val rules = network.await()
                    manager.getCachedMatcherList(AdBlockManager.DENY_TABLE_NAME).forEach(rules.deny::plusAssign)
                    manager.getCachedMatcherList(AdBlockManager.ALLOW_TABLE_NAME).forEach(rules.allow::plusAssign)
                    LoadedFilters(Blocker(allowPage.await(), rules.allow, rules.deny, rules.important, rules.redirectRules, rules.navigation), cosmetic)
                }
            }
        }
    }

    private class LoadedFilters(val blocker: Blocker, val cosmetic: CosmeticFiltering?)

    // フィルタが大きさを名指しして求める画像（1x1.gif など）。ページが大きさを調べることがあるので、形のある画像を返す。
    private val redirectImage: ByteArray = IOUtils.readByte(context.resources.assets.open("blank.png"))
    private val silentAudio: ByteArray by lazy { IOUtils.readByte(context.resources.assets.open("adblock/noop-0.1s.mp3")) }
    private val dummy = WebResourceResponse("text/plain", "UTF-8", EmptyInputStream())

    init {
        refresh(context, abpDao, force = false)
    }

    /** 購読の中身や除外ページを変えたときに呼び、入力が変わっていなくても読み直す。 */
    fun update() {
        refresh(context, abpDao, force = true)
    }

    fun isWhitePage(pageUrl: Uri): Boolean {
        loadGate.await()
        return adBlocker?.isWhitePage(pageUrl) ?: false
    }

    /** [isWhitePage] を、読み込み中は最大 [waitMs] だけ待って返す。間に合わなければ null。画面とレンダラーを長く止めないため。 */
    fun isWhitePageWithin(pageUrl: Uri, waitMs: Long): Boolean? =
        if (loadGate.awaitAtMost(waitMs)) adBlocker?.isWhitePage(pageUrl) ?: false else null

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
            BlankImage.response()
        } else {
            dummy
        }
    }

    // 原本の資源集を取り込まず、既知の空資源と独自の代替資源だけを種別に合わせて返す。毎回新しい応答を作る。
    private fun redirectResponse(filter: ContentFilter?): WebResourceResponse? =
        when (filter?.contentType?.and(ContentRequest.REDIRECT_MASK)) {
            ContentRequest.REDIRECT_SCRIPT -> WebResourceResponse("application/javascript", "UTF-8", EmptyInputStream())
            ContentRequest.REDIRECT_STYLE -> WebResourceResponse("text/css", "UTF-8", EmptyInputStream())
            ContentRequest.REDIRECT_IMAGE -> WebResourceResponse("image/png", null, ByteArrayInputStream(redirectImage))
            ContentRequest.REDIRECT_FRAME -> WebResourceResponse("text/html", "UTF-8", EmptyInputStream())
            ContentRequest.REDIRECT_AUDIO -> WebResourceResponse("audio/mpeg", null, ByteArrayInputStream(silentAudio))
            ContentRequest.REDIRECT_SURROGATE -> Surrogates.resource(filter.contentType)?.let { Surrogates.response(context, it) }
                ?: WebResourceResponse("text/plain", "UTF-8", EmptyInputStream())
            ContentRequest.REDIRECT_EMPTY -> WebResourceResponse("text/plain", "UTF-8", EmptyInputStream())
            else -> null
        }

    fun createMainFrameDummy(context: Context, uri: Uri, pattern: String): WebResourceResponse {
        // 遮断した URL とフィルタは、ページやフィルタの作者が決められる文字なので、HTML の文字として埋め込む。
        val html = BlockedPageHtml.build(
            context.getText(R.string.pref_ad_block), context.getText(R.string.ad_block_blocked_page), uri.toString(),
            context.getText(R.string.ad_block_blocked_filter), pattern,
        )

        return getNoCacheResponse("text/html", html)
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

    /**
     * 文書の始まりで隠す要素のセレクターを JSON 配列で返す（JavaScript ブリッジのスレッドから呼ぶ）。
     * 読み込み中は長く待たずに何も返さない。そのときは [loadScript] が後から補う。
     */
    fun hiddenSelectorsJson(pageUrl: String): String {
        if (!loadGate.awaitAtMost(SCRIPTLET_WAIT_MS)) return ScriptletInjection.EMPTY
        return elementBlocker?.selectorsJson(Uri.parse(pageUrl), AppPrefs.isAbpIgnoreGenericElement.get()) ?: ScriptletInjection.EMPTY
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
