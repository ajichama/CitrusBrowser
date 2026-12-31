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

package io.github.ajichama.citrusbrowser.webview

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.util.LongSparseArray
import android.view.KeyEvent
import android.webkit.WebBackForwardList
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import io.github.ajichama.citrusbrowser.core.cache.LRUCache
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import io.github.ajichama.citrusbrowser.webview.page.Page
import io.github.ajichama.citrusbrowser.webview.page.WebViewPage
import io.github.ajichama.citrusbrowser.webview.utility.WebViewUtility
import java.util.*

@SuppressLint("ViewConstructor")
internal class LimitCacheWebView(context: Context, private val moshi: Moshi) : AbstractCacheWebView(context), LRUCache.OnCacheOverFlowListener<WebViewPage>, WebViewUtility {
    private val tabIndexList = ArrayList<Page>()
    private val tabSaveData = LongSparseArray<Bundle>()
    private val tabCache: LRUCache<Long, WebViewPage> = LRUCache(AppPrefs.fast_back_cache_size.get(), this)
    override var currentPage: WebViewPage = NormalWebView(context).let { web ->
        val data = WebViewPage(web)
        tabIndexList.add(data.page)
        tabCache[data.id] = data
        addView(web)
        data
    }

    override val tabs: Collection<WebViewPage>
        get() = tabCache.values

    override val tabSize: Int
        get() = tabIndexList.size

    override val webChromeClientWrapper = object : CustomWebChromeClientWrapper(this) {
        override fun onProgressChanged(web: CustomWebView, newProgress: Int) {
            if (web != currentPage.webView) return
            super.onProgressChanged(web, newProgress)
        }

        override fun onReceivedTitle(web: CustomWebView, title: String) {
            val data = webView2data(web)
            data?.title = title
            if (web != currentPage.webView) return
            super.onReceivedTitle(web, title)
        }

        override fun onReceivedIcon(web: CustomWebView, icon: Bitmap) {
            if (web != currentPage.webView) return
            super.onReceivedIcon(web, icon)
        }
    }

    override val webViewClientWrapper = object : CustomWebViewClientWrapper(this) {
        override fun onScaleChanged(view: CustomWebView, oldScale: Float, newScale: Float) {
            if (view != currentPage.webView) return
            super.onScaleChanged(view, oldScale, newScale)
        }

        override fun onUnhandledKeyEvent(view: CustomWebView, event: KeyEvent) {
            if (view != currentPage.webView) return
            super.onUnhandledKeyEvent(view, event)
        }

        override fun onPageFinished(web: CustomWebView, url: String) {
            val data = webView2data(web)
            data?.onPageFinished()
            if (web != currentPage.webView) return
            super.onPageFinished(web, url)
        }

        override fun onPageStarted(web: CustomWebView, url: String, favicon: Bitmap?) {
            val data = webView2data(web)
            data?.onPageStarted(url)
            if (web != currentPage.webView) return
            super.onPageStarted(web, url, favicon)
        }

        override fun shouldOverrideUrlLoading(web: CustomWebView, url: String, uri: Uri, method: String?, isForMainFrame: Boolean, userGesture: Boolean, isRedirect: Boolean): Boolean {
            if (url.shouldLoadSameTabAuto()) return false
            return super.shouldOverrideUrlLoading(web, url, uri, method, isForMainFrame, userGesture, isRedirect) ||
                openInNextPage(web, url, uri, method, isForMainFrame, isRedirect)
        }

        override fun onDomContentLoaded(web: CustomWebView) {
            if (web != currentPage.webView) return
            super.onDomContentLoaded(web)
        }

        override fun onPageCommitVisible(web: CustomWebView, url: String) {
            if (web != currentPage.webView) return
            super.onPageCommitVisible(web, url)
        }
    }

    override fun removeCurrentTab(tab: WebViewPage) {
        takePages { it == current }
        moveTo(tab, false)
    }

    private fun webView2data(web: CustomWebView): WebViewPage? = tabCache[web.identityId]

    override fun createTab(url: String, additionalHttpHeaders: Map<String, String>) {
        val from = currentPage
        val to = makeWebView()
        val currentUrl = from.url
        to.url = url

        discard(takePages { it > current })

        tabIndexList.add(to.page)
        tabCache[to.id] = to
        moveTo(from, true)

        if (emptyMap == additionalHttpHeaders || additionalHttpHeaders.isEmpty()) {
            to.webView.loadUrl(url, getReferrerMap(currentUrl))
        } else {
            to.webView.loadUrl(url, additionalHttpHeaders.getHeaderMap(currentUrl))
        }
    }

    private fun makeWebView(): WebViewPage {
        val to = WebViewPage(NormalWebView(context))
        currentPage.webView.copySettingsTo(to.webView)
        return to
    }

    /**
     * 条件に合う位置のページを、一覧・保持しているページ・保存した状態のすべてから外す。WebView を保持していたページを
     * 返すので、使い終わったら [discard] へ渡す。
     */
    private fun takePages(filter: (Int) -> Boolean): List<WebViewPage> {
        return tabIndexList.indices.filter(filter).asReversed().mapNotNull {
            val page = tabIndexList.removeAt(it)
            tabSaveData.remove(page.id)
            tabCache.remove(page.id)
        }
    }

    private fun getWebView(index: Int): WebViewPage {
        val now = tabIndexList[index]
        var data: WebViewPage? = tabCache[now.id]
        if (data == null) {
            data = WebViewPage(NormalWebView(context, id = now.id), now)
            currentPage.webView.copySettingsTo(data.webView)
            val state = tabSaveData.get(now.id)
            if (state != null) {
                data.webView.restoreState(state)
            } else {
                now.url?.let { data.webView.loadUrl(it) }
            }
            tabCache[now.id] = data
        }
        return data
    }

    @Synchronized override fun clearHistory() {
        currentPage.webView.clearHistory()
        discard(takePages { it != current })
        current = 0
    }

    override fun copyMyBackForwardList(): CustomWebBackForwardList {
        val list = CustomWebBackForwardList(current, tabIndexList.size)
        tabIndexList.forEach {
            val data = tabCache[it.id]
            val item: CustomWebHistoryItem
            item = if (data == null) {
                CustomWebHistoryItem(it.url ?: "", it.url, it.title, null)
            } else {
                CustomWebHistoryItem(data.url
                        ?: "", data.originalUrl, data.title, data.webView.favicon)
            }
            list.add(item)
        }
        return list
    }

    override fun resetCurrentTab(): WebViewPage {
        currentPage = getWebView(current)
        return currentPage
    }

    @Synchronized override fun restoreState(inState: Bundle): WebBackForwardList? {
        isFirst = false

        val from = currentPage
        val replaced = takePages { true }
        removeAllViews()

        current = inState.getInt(BUNDLE_CURRENT)
        val data = inState.getString(BUNDLE_TAB_DATA)
        loadIndexData(data)

        val restored = ArrayList<WebViewPage>()
        for (i in tabIndexList.indices) {
            val indexData = tabIndexList[i]
            val state = inState.getBundle(BUNDLE_WEB_NO + i)
            checkNotNull(state)
            tabSaveData.put(indexData.id, state)

            if (inState.getBoolean(BUNDLE_LOADED + indexData.id, false)) {
                val web = WebViewPage(NormalWebView(context, id = indexData.id), indexData)
                web.webView.onPause()
                restored.add(web)
                if (i == current) {
                    addView(web.webView.view)
                    currentPage = web
                }

                // 復元するとすぐに読み込みが始まるので、設定を先に引き継ぐ。後にすると、変える前の UserAgent で要求してから読み直す。
                from.webView.copySettingsTo(web.webView)
                web.webView.restoreState(state)
            }
        }
        // 残すページの数の上限を超えると古いものから捨てるので、表示中のページは最後に入れる（#165）。
        restored.sortBy { it === currentPage }
        restored.forEach { tabCache[it.id] = it }

        move(from, currentPage)
        discard(replaced)
        return null
    }

    @Synchronized override fun saveState(outState: Bundle): WebBackForwardList? {
        outState.putBoolean(BUNDLE_IS_FAST_BACK, true)
        outState.putInt(BUNDLE_CURRENT, current)
        outState.putString(BUNDLE_TAB_DATA, saveIndexData())

        for (tabData in tabCache.values) {
            val state = Bundle()
            tabData.webView.saveState(state)
            tabSaveData.put(tabData.id, state)
            outState.putBoolean(BUNDLE_LOADED + tabData.id, true)
        }

        var i = 0
        while (tabIndexList.size > i) {
            val state = tabSaveData.get(tabIndexList[i].id)
            outState.putBundle(BUNDLE_WEB_NO + i, state)
            i++
        }

        return null
    }

    private fun saveIndexData(): String {
        val type = Types.newParameterizedType(List::class.java, Page::class.java)
        val adapter = moshi.adapter<List<Page>>(type)
        return adapter.toJson(tabIndexList)
    }

    private fun loadIndexData(data: String?) {
        tabIndexList.clear()
        if (data != null) {
            val type = Types.newParameterizedType(List::class.java, Page::class.java)
            val adapter = moshi.adapter<List<Page>>(type)
            val list = adapter.fromJson(data)
            if (list != null) {
                tabIndexList.addAll(list)
            }
        }
    }

    override val isBackForwardListEmpty: Boolean
        get() = isFirst || current == 0 && tabIndexList.size == 1 && tabIndexList[0].url == null

    override fun onPreferenceReset() {
        tabCache.cacheSize = AppPrefs.fast_back_cache_size.get()
    }

    override fun onCacheOverflow(tabData: WebViewPage) {
        val bundle = Bundle()
        tabData.webView.saveState(bundle)
        tabSaveData.put(tabData.id, bundle)
        tabData.webView.destroy()
    }

    companion object {
        private const val BUNDLE_TAB_DATA = "FastBack.TAB_DATA"
        private const val BUNDLE_WEB_NO = "FastBack.WEB_NO"
        private const val BUNDLE_LOADED = "FastBack.LOADED_"
        private const val BUNDLE_IS_FAST_BACK = "FastBack.IsFastBack"
        private const val BUNDLE_CURRENT = "FastBack.WEB_CURRENT_COUNT"

        @JvmStatic
        fun isBundleFastBackWebView(state: Bundle): Boolean =
                state.getBoolean(BUNDLE_IS_FAST_BACK, false)

        private const val JSON_NAME_ID = "id"
        private const val JSON_NAME_URL = "url"
        private const val JSON_NAME_TITLE = "t"
    }
}
