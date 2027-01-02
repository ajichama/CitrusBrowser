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

package io.github.ajichama.citrusbrowser.browser

import android.annotation.SuppressLint
import android.Manifest
import android.app.AlertDialog
import io.github.ajichama.citrusbrowser.browser.speeddial.SpeedDialPageHandler
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Message
import android.view.View
import android.webkit.*
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import jp.hazuki.asyncpermissions.AsyncPermissions
import jp.hazuki.asyncpermissions.PermissionResult
import androidx.webkit.WebViewFeature
import io.github.ajichama.citrusbrowser.adblock.*
import io.github.ajichama.citrusbrowser.adblock.core.ScriptletInjection
import io.github.ajichama.citrusbrowser.adblock.filter.mining.MiningProtector
import io.github.ajichama.citrusbrowser.adblock.repository.abp.AbpDatabase
import io.github.ajichama.citrusbrowser.adblock.ui.abp.AbpFilterSubscribeDialog
import io.github.ajichama.citrusbrowser.adblock.ui.original.AdBlockActivity
import io.github.ajichama.citrusbrowser.bookmark.view.BookmarkActivity
import io.github.ajichama.citrusbrowser.core.cache.SoftCache
import io.github.ajichama.citrusbrowser.core.utility.extensions.*
import io.github.ajichama.citrusbrowser.core.utility.log.Logger
import io.github.ajichama.citrusbrowser.core.utility.utils.ui
import io.github.ajichama.citrusbrowser.core.utility.utils.migrateLegacyBrowserIntentUri
import io.github.ajichama.citrusbrowser.core.utility.utils.BrowserSchemeCompat
import io.github.ajichama.citrusbrowser.core.utility.utils.PageColorMode
import io.github.ajichama.citrusbrowser.download.*
import io.github.ajichama.citrusbrowser.download.core.data.DownloadFile
import io.github.ajichama.citrusbrowser.download.core.data.DownloadRequest
import io.github.ajichama.citrusbrowser.download.core.data.EncodedImage
import io.github.ajichama.citrusbrowser.download.ui.DownloadListActivity
import io.github.ajichama.citrusbrowser.download.ui.FastDownloadActivity
import io.github.ajichama.citrusbrowser.download.ui.fragment.DownloadDialog
import io.github.ajichama.citrusbrowser.favicon.FaviconAsyncManager
import io.github.ajichama.citrusbrowser.favicon.FaviconManager
import io.github.ajichama.citrusbrowser.history.presenter.BrowserHistoryActivity
import io.github.ajichama.citrusbrowser.history.repository.BrowserHistoryAsyncManager
import io.github.ajichama.citrusbrowser.legacy.Constants
import io.github.ajichama.citrusbrowser.legacy.R
import io.github.ajichama.citrusbrowser.legacy.browser.*
import io.github.ajichama.citrusbrowser.legacy.debug.DebugActivity
import io.github.ajichama.citrusbrowser.legacy.help.getHelpResponse
import io.github.ajichama.citrusbrowser.legacy.help.isHelpUrl
import io.github.ajichama.citrusbrowser.legacy.pattern.action.OpenOthersPatternAction
import io.github.ajichama.citrusbrowser.legacy.pattern.action.WebSettingPatternAction
import io.github.ajichama.citrusbrowser.legacy.pattern.action.WebSettingResetAction
import io.github.ajichama.citrusbrowser.legacy.pattern.url.PatternUrlManager
import io.github.ajichama.citrusbrowser.legacy.readitlater.ReadItLaterActivity
import io.github.ajichama.citrusbrowser.legacy.resblock.ResourceBlockListActivity
import io.github.ajichama.citrusbrowser.legacy.resblock.ResourceBlockManager
import io.github.ajichama.citrusbrowser.legacy.resblock.ResourceChecker
import io.github.ajichama.citrusbrowser.legacy.settings.activity.MainSettingsActivity
import io.github.ajichama.citrusbrowser.legacy.speeddial.SpeedDialAsyncManager
import io.github.ajichama.citrusbrowser.legacy.speeddial.SpeedDialHtml
import io.github.ajichama.citrusbrowser.legacy.tab.manager.MainTabData
import io.github.ajichama.citrusbrowser.legacy.tab.manager.TabIndexData
import io.github.ajichama.citrusbrowser.legacy.toolbar.sub.GeolocationPermissionToolbar
import io.github.ajichama.citrusbrowser.legacy.userjs.UserScript
import io.github.ajichama.citrusbrowser.legacy.userjs.UserScriptDatabase
import io.github.ajichama.citrusbrowser.legacy.utils.DisplayUtils
import io.github.ajichama.citrusbrowser.legacy.utils.WebDownloadUtils
import io.github.ajichama.citrusbrowser.legacy.utils.WebUtils
import io.github.ajichama.citrusbrowser.legacy.utils.extensions.setClipboardWithToast
import io.github.ajichama.citrusbrowser.legacy.webkit.ServiceWorkerRequests
import io.github.ajichama.citrusbrowser.legacy.webkit.TabType
import io.github.ajichama.citrusbrowser.legacy.webkit.WebUploadHandler
import io.github.ajichama.citrusbrowser.legacy.webkit.WebViewProxy
import io.github.ajichama.citrusbrowser.legacy.webrtc.WebPermissionsDao
import io.github.ajichama.citrusbrowser.legacy.webrtc.WebRtcPermission
import io.github.ajichama.citrusbrowser.ui.dialog.JsAlertDialog
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import io.github.ajichama.citrusbrowser.ui.settings.PreferenceConstants
import io.github.ajichama.citrusbrowser.ui.theme.ThemeData
import io.github.ajichama.citrusbrowser.ui.widget.longToast
import io.github.ajichama.citrusbrowser.webview.CustomWebChromeClient
import io.github.ajichama.citrusbrowser.webview.CustomWebView
import io.github.ajichama.citrusbrowser.webview.CustomWebViewClient
import io.github.ajichama.citrusbrowser.webview.WebViewRenderingManager
import io.github.ajichama.citrusbrowser.webview.utility.WebViewUtility
import io.github.ajichama.citrusbrowser.webview.utility.getUserAgent
import io.github.ajichama.citrusbrowser.legacy.webkit.CookiePolicy
import io.github.ajichama.citrusbrowser.webview.CitrusWebSettings
import io.github.ajichama.citrusbrowser.webview.JvmWebViewBridge
import io.github.ajichama.citrusbrowser.webview.PrivateBrowsing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import java.net.URISyntaxException
import java.text.DateFormat
import java.util.*
import kotlin.concurrent.thread

class WebClient(
    private val activity: BrowserBaseActivity,
    private val controller: BrowserController,
    private val abpDatabase: AbpDatabase,
    private val webPermissionsDao: WebPermissionsDao,
    faviconManager: FaviconManager
) : WebViewUtility {
    private val patternManager = PatternUrlManager(activity.applicationContext)
    private val speedDialManager = SpeedDialAsyncManager(activity.applicationContext)
    private val speedDialHtml = SpeedDialHtml(activity.applicationContext)
    private val speedDialPage = SpeedDialPageHandler(controller)
    private val faviconManager = FaviconAsyncManager(faviconManager)
    private val webViewRenderingManager = WebViewRenderingManager()
    private val scrollableToolbarHeight = { controller.appBarLayout.totalScrollRange + controller.pagePaddingHeight }
    private var browserHistoryManager: BrowserHistoryAsyncManager? = null
    private var resourceCheckerList: ArrayList<ResourceChecker>? = null
    // scriptlet のブリッジ（JavaBridge のスレッド）からも読む。
    @Volatile private var adBlockController: AdBlockController? = null
    private var miningProtector: MiningProtector? = null
    private var userScriptList: ArrayList<UserScript>? = null
    private var webUploadHandler: WebUploadHandler? = null
    // 文書開始時の注入に対応しない WebView では scriptlet を使わない（ブリッジをページに残さないため）。
    private val isDocumentStartSupported by lazy { WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) }
    private val scriptletScript by lazy { ScriptletInjection.script(activity.applicationContext) }
    // ズーム禁止を無視するスクリプト（#17）。ページ（WebView）ごとに登録の有無を持ち、設定の切り替えで付け外しする。
    private val forceZoomScript by lazy { activity.readAssetsText("scripts/force-zoom.js") }
    private val forceZoomHandlers = WeakHashMap<WebView, ScriptHandler?>()
    private val invertEnableJs by SoftCache {
        activity.readAssetsText("scripts/invert-min.js").replace("%s", "true")
    }
    private val invertDisableJs by SoftCache {
        activity.readAssetsText("scripts/invert-min.js").replace("%s", "false")
    }

    var isEnableHistory
        get() = browserHistoryManager != null
        set(enable) {
            if (enable == (browserHistoryManager != null)) return

            browserHistoryManager = if (enable) {
                BrowserHistoryAsyncManager(activity)
            } else {
                browserHistoryManager?.destroy()
                null
            }
        }

    var isEnableUserScript
        get() = userScriptList != null
        set(value) {
            if (value == isEnableUserScript) return

            resetUserScript(value)
        }

    var isEnableAdBlock
        get() = adBlockController != null
        set(value) {
            if (value == isEnableAdBlock) return

            // 読み込みは画面より長く続くことがあるので、画面ではなくアプリの Context を渡す（#93）。
            adBlockController = if (value) {
                AdBlockController(activity.applicationContext, abpDatabase.abpDao())
            } else {
                // 読み込んだフィルタはプロセスで共有しているので、止めたときに捨ててメモリを返す（#96）。
                AdBlockController.release()
                null
            }
            onBlockingRulesChanged()
        }

    /** 前回の [onPreferenceReset] で当てた、タブごとに変えられる設定の全体の値（#59）。null はまだ一度も当てていないこと。 */
    private var appliedTabSettings: TabWebSettings? = null

    private val switchableSettings = SwitchableSettings(AppPrefs.getPreference(activity.applicationContext))
    private val renderingSetting = switchableSettings.add(AppPrefs.rendering)
    private val adBlockSetting = switchableSettings.add(AppPrefs.ad_block)
    private val userScriptSetting = switchableSettings.add(AppPrefs.userjs_enable)

    fun updateAdBlockList() {
        adBlockController?.update()
        onBlockingRulesChanged()
    }

    /**
     * 広告ブロックやリソース割り込みの内容が変わったことがあるときに呼ぶ。
     * 一度表示した画像などは、WebView がメモリから出し、通信の割り込みに問い合わせない。次に開くページから新しい内容が効くように、
     * メモリの分だけを消す。ディスクの分は、割り込みの後に使われるので残す（#70）。
     */
    private fun onBlockingRulesChanged() {
        blockingPages.invalidate()
        controller.tabManager.loadedData.forEach { it.mWebView.webView.clearCache(false) }
    }

    fun destroy() {
        ServiceWorkerRequests.release(serviceWorkerHandler)
        switchableSettings.close()
        browserHistoryManager?.destroy()
        browserHistoryManager = null
        webUploadHandler?.destroy()
        webUploadHandler = null
        speedDialManager.destroy()
        faviconManager.destroy()
    }

    fun webUploadResult(resultCode: Int, data: Intent?) {
        webUploadHandler?.onActivityResult(resultCode, data)
    }

    fun onPreferenceReset() {
        patternManager.load(activity.applicationContext)
        webViewRenderingManager.onPreferenceReset(
            renderingSetting.resolve(AppPrefs.rendering.get(), webViewRenderingManager.defaultMode),
            AppPrefs.night_mode_color.get(),
            AppPrefs.night_mode_bright.get())

        applyHistorySetting()

        resourceCheckerList = if (AppPrefs.resblock_enable.get()) {
            ResourceBlockManager(activity.applicationContext).list
        } else {
            null
        }

        // 作り直しても、読み込みの入力（購読・除外ページ・要素の非表示の設定）が前と同じなら、フィルタは読み直さない（#96）。
        adBlockController = if (adBlockSetting.resolve(AppPrefs.ad_block.get(), isEnableAdBlock)) {
            AdBlockController(activity.applicationContext, abpDatabase.abpDao())
        } else {
            AdBlockController.release()
            null
        }
        onBlockingRulesChanged()
        if (AppPrefs.mining_protect.get()) {
            if (miningProtector == null) {
                miningProtector = MiningProtector()
            }
        } else {
            miningProtector = null
        }

        // タブごとに変えた設定（TabWebSettings の項目）は、設定の画面から戻っても保つ（#59）。
        // 前回当てた全体の値と違う項目を、タブで変えたものとみなして残し、その値を直接当てる。
        // 全体の値をいったん当ててから戻すと、その間に画像が読み込まれるなどの副作用が残るため、経由しない。
        val previous = appliedTabSettings
        val global = globalTabSettings()
        controller.tabManager.loadedData.forEach {
            val webView = it.mWebView
            val oldInverted = webView.isInvertMode
            initWebSetting(webView, TabWebSettings.resolve(webView.tabSettings(), previous, global))
            webView.onPreferenceReset()

            if (oldInverted != webView.isInvertMode) {
                webView.evaluateJavascript(if (webView.isInvertMode) invertEnableJs else invertDisableJs, null)
            }
        }

        appliedTabSettings = global
        // まだ開き直していないタブも、書き留めた値が全体の値と同じになったら、開いているタブと同じく全体の設定に従わせる（#69）。
        controller.tabManager.indexDataList.forEach {
            if (it.javaScriptOverride == global.javaScript) it.javaScriptOverride = null
            if (it.loadImagesOverride == global.loadImages) it.loadImagesOverride = null
        }

        forceZoomHandlers.keys.toList().forEach { applyForceZoom(it) }

        controller.tabManager.currentTabData?.let {
            controller.toolbarManager.notifyChangeWebState(it)
        }

        applyCookies()

        reloadUserScript()
    }

    /** プライベートモードを切り替えた後に、履歴・保存領域・Cookie の扱いを当て直す。 */
    fun applyPrivateMode() {
        applyHistorySetting()
        controller.tabManager.loadedData.forEach { applyStorageSettings(it.mWebView.webSettings) }
        applyCookies()
    }

    private fun applyHistorySetting() {
        isEnableHistory = !controller.isPrivateMode && AppPrefs.save_history.get()
    }

    /** ページが端末に保存する領域などを使えるようにするか。プライベートモードでは使わせない。 */
    private fun applyStorageSettings(setting: CitrusWebSettings) {
        val allowed = !controller.isPrivateMode
        setting.databaseEnabled = allowed && AppPrefs.web_db.get()
        setting.domStorageEnabled = allowed && AppPrefs.web_dom_db.get()
        setting.geolocationEnabled = allowed && AppPrefs.web_geolocation.get()
        setting.appCacheEnabled = allowed && AppPrefs.web_app_cache.get()
        setting.setAppCachePath(activity.appCacheFilePath)
    }

    /** Cookie の扱いを、開いているすべてのタブへ当て直す。 */
    fun applyCookies() {
        controller.tabManager.loadedData.forEach(::applyThirdPartyCookies)
        applyCookiePermission()
    }

    /**
     * Cookie の許可を当てる。許可は保存先（通常のタブ・プライベートタブ）ごとに1つで、タブごとには変えられないので、
     * 表示中のタブに合わせる。表示中のタブが使わない保存先は、全体の設定に合わせる。
     * サイトごとの設定が決まる裏のタブに合わせると、表示中のタブの扱いまで変わってしまう。
     */
    fun applyCookiePermission() {
        val current = controller.tabManager.currentTabData
        fun apply(private: Boolean) {
            val accept = if (current != null && current.mWebView.isPrivate == private) current.isEnableCookie(controller.isPrivateMode)
            else CookiePolicy.current().accepts(controller.isPrivateMode || private)
            PrivateBrowsing.cookieManager(private).setAcceptCookie(accept)
        }
        apply(false)
        if (controller.tabManager.loadedData.any { it.mWebView.isPrivate }) apply(true)
    }

    private fun applyThirdPartyCookies(tab: MainTabData) =
        tab.mWebView.setAcceptThirdPartyCookies(tab.isEnableThirdPartyCookie(controller.isPrivateMode))

    /** 作ったばかりのタブの WebView に、全体の設定の Cookie の扱いを当てる。 */
    fun initCookies(web: CustomWebView) {
        // 許可は保存先ごとに1つなので、開いているプライベートタブがあれば、そのタブに合わせた値を変えない。
        if (web.isPrivate && controller.tabManager.loadedData.none { it.mWebView.isPrivate }) {
            PrivateBrowsing.cookieManager(true).setAcceptCookie(CookiePolicy.current().accepts(true))
        }
        web.setAcceptThirdPartyCookies(CookiePolicy.current().acceptsThirdParty(controller.isPrivate(web)))
    }

    /** ユーザースクリプトの一覧を読み直す。操作で切り替えた有効・無効は続ける（#164）。 */
    fun reloadUserScript() {
        resetUserScript(userScriptSetting.resolve(AppPrefs.userjs_enable.get(), isEnableUserScript))
    }

    /**
     * タブごとに変えられる設定の、今の全体の値。描画モードは設定の当て直しの後の既定の値を使う。
     * タブの値と比べるため、WebView が読み出しで返す形にそろえる（既定のユーザーエージェントは null で当てても
     * 既定の文字列が返り、改行は除かれる。ページの配色は正規化される）。
     */
    private fun globalTabSettings() = TabWebSettings(
        javaScript = AppPrefs.javascript.get(),
        loadImages = !AppPrefs.block_web_images.get(),
        userAgent = (activity.getRealUserAgent(AppPrefs.user_agent.get(), AppPrefs.fake_chrome.get())
            ?.takeIf { it.isNotEmpty() } ?: WebSettings.getDefaultUserAgent(activity)).replace(Regex("[\r\n]"), ""),
        textZoom = AppPrefs.text_size.get(),
        encoding = AppPrefs.default_encoding.get(),
        rendering = webViewRenderingManager.defaultMode,
        webTheme = PageColorMode.normalize(AppPrefs.webTheme.get()),
    )

    private fun CustomWebView.tabSettings() = TabWebSettings(
        javaScript = webSettings.javaScriptEnabled,
        loadImages = webSettings.loadsImagesAutomatically,
        userAgent = webSettings.userAgentString,
        textZoom = webSettings.textZoom,
        encoding = webSettings.defaultTextEncodingName,
        rendering = renderingMode,
        webTheme = webSettings.webTheme,
    )

    /**
     * 操作でそのタブだけ切り替えたスクリプト・画像を、タブの一覧に書き留める（#69）。
     * サイトごとの設定が当てている間は、当てる前の値を見る（そのサイトの値を、ほかのページへ持ち越さないため）。
     */
    fun rememberTabSwitches(tab: MainTabData) {
        val settings = tab.mWebView.webSettings
        val beforePattern = tab.resetAction
        val applied = appliedTabSettings
        tab.tabIndexData.javaScriptOverride = TabWebSettings.overrideOf(
            beforePattern?.javaScriptEnable ?: settings.javaScriptEnabled, applied?.javaScript, AppPrefs.javascript.get())
        tab.tabIndexData.loadImagesOverride = TabWebSettings.overrideOf(
            beforePattern?.loadImage ?: settings.loadsImagesAutomatically, applied?.loadImages, !AppPrefs.block_web_images.get())
    }

    /** [rememberTabSwitches] で書き留めた値を、ページを開き直す前の WebView に当てる（#69）。 */
    fun applyTabSwitches(web: CustomWebView, data: TabIndexData) {
        data.javaScriptOverride?.let { web.webSettings.javaScriptEnabled = it }
        data.loadImagesOverride?.let { web.webSettings.loadsImagesAutomatically = it }
    }

    /**
     * WebView に設定を当てる。タブごとに変えられる項目は [tabSettings] の値を当て、
     * 値が変わらない項目には書き込まない（書き込んだ瞬間に効く設定があるため。#59）。
     */
    internal fun initWebSetting(web: CustomWebView, tabSettings: TabWebSettings = globalTabSettings()) {
        ServiceWorkerRequests.install(web.isPrivate)
        web.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY)
        web.setOverScrollModeMethod(View.OVER_SCROLL_IF_CONTENT_SCROLLS)

        applyRenderingMode(web, tabSettings.rendering)
        web.setScrollableHeight(scrollableToolbarHeight)

        web.setMyWebChromeClient(MyWebChromeClient())
        web.setMyWebViewClient(mWebViewClient)

        web.setDownloadListener { url, userAgent, contentDisposition, mimetype, contentLength ->
            onDownloadStart(web, url, userAgent, contentDisposition, mimetype, contentLength)
        }

        val setting = web.webSettings
        setting.setNeedInitialFocus(false)
        setting.defaultFontSize = 16
        setting.defaultFixedFontSize = 13
        setting.minimumLogicalFontSize = AppPrefs.minimum_font.get()
        setting.minimumFontSize = AppPrefs.minimum_font.get()

        setting.mixedContentMode = AppPrefs.mixed_content.get()
        setting.setSupportMultipleWindows(AppPrefs.newtab_blank.get() != BrowserManager.LOAD_URL_TAB_CURRENT)
        if (setting.textZoom != tabSettings.textZoom) setting.textZoom = tabSettings.textZoom
        if (setting.javaScriptEnabled != tabSettings.javaScript) setting.javaScriptEnabled = tabSettings.javaScript

        setting.allowContentAccess = AppPrefs.allow_content_access.get()
        if (setting.defaultTextEncodingName != tabSettings.encoding) setting.defaultTextEncodingName = tabSettings.encoding
        if (setting.userAgentString != tabSettings.userAgent) setting.userAgentString = tabSettings.userAgent
        setting.loadWithOverviewMode = AppPrefs.load_overview.get()
        setting.useWideViewPort = AppPrefs.web_wideview.get()
        setting.displayZoomButtons = AppPrefs.show_zoom_button.get()
        setting.cacheMode = AppPrefs.web_cache.get()
        // 戻る・進むで、前のページを状態ごと保持する（#125）。
        setting.backForwardCacheEnabled = true
        // ポップアップは onCreateWindow で判定する（ブロックしたことを知らせ、その場で許可できるようにするため）。
        setting.javaScriptCanOpenWindowsAutomatically = true
        setting.layoutAlgorithm = WebSettings.LayoutAlgorithm.valueOf(AppPrefs.layout_algorithm.get())
        if (setting.loadsImagesAutomatically != tabSettings.loadImages) setting.loadsImagesAutomatically = tabSettings.loadImages

        applyStorageSettings(setting)
        // ページの配色は、書き込んだときにだけ WebView へ反映される（読み出しは包みの側の値）ので、常に書き込む。
        setting.webTheme = tabSettings.webTheme

        setting.safeBrowsingEnabled = AppPrefs.safe_browsing.get()

        var webViewTheme: CustomWebView.WebViewTheme? = null
        val theme = ThemeData.getInstance()
        if (theme != null && theme.progressColor != 0) {
            val color = theme.progressColor
            val isDark = if (theme.refreshUseDark) activity.getResColor(R.color.deep_gray) else 0
            webViewTheme = CustomWebView.WebViewTheme(color, isDark)
        }
        web.setWebViewTheme(webViewTheme)
        web.swipeEnable = AppPrefs.pull_to_refresh.get()
        installScriptletInjection(web)

        //if add to this, should also add to AbstractCacheWebView#settingWebView
    }

    /**
     * scriptlet を全フレームの文書開始時に実行する。適用する scriptlet は、フレームの URL から
     * 要素フィルタと同じドメイン照合で決める。要素の非表示も、主フレームの文書開始時に当てる。広告ブロックが無効な間と、許可したページでは何も適用しない。
     */
    // ブリッジ（ScriptletInjection.Bridge）の get には @JavascriptInterface を付けている。型を外へ見せないので Lint から見えない。
    @SuppressLint("JavascriptInterface")
    private fun installScriptletInjection(web: CustomWebView) {
        if (!isDocumentStartSupported) return
        web.setPageInitializer { view ->
            // 除外ページかどうかは、適用するものがあるときだけ調べる（フィルタの読み込みを長く待たないため）。
            fun allowed(json: String?) = json
                ?.takeIf { it != ScriptletInjection.EMPTY && isBlockingEnabledWithin(view, AdBlockController.SCRIPTLET_WAIT_MS) == true }
                ?: ScriptletInjection.EMPTY
            val bridge = ScriptletInjection.createBridge(
                hidden = { pageUrl ->
                    // 主フレームの始まりで最初に呼ばれる。主文書の要求が通知されないページも、ここで分かる。
                    if (blockingPages.start(view, pageUrl) && isFront(web, view)) SiteData.resetBlocked(web)
                    allowed(adBlockController?.hiddenSelectorsJson(pageUrl))
                },
                resolver = { frameUrl -> allowed(adBlockController?.scriptletsJson(frameUrl)) },
            )
            view.addJavascriptInterface(bridge, ScriptletInjection.interfaceName)
            // 全フレームで固定スクリプトが先に動き、ブリッジを受け取ってからページから外す。
            WebViewCompat.addDocumentStartJavaScript(view, scriptletScript, setOf("*"))
            forceZoomHandlers[view] = null
            applyForceZoom(view)
        }
    }

    /** 設定に合わせて、ズーム禁止を無視するスクリプトを付け外しする。切り替えた後に読み込んだページから効く。 */
    private fun applyForceZoom(view: WebView) {
        val enable = AppPrefs.force_enable_zoom.get()
        val handler = forceZoomHandlers[view]
        // 破棄済みの WebView では例外になることがあるので、その WebView は対象から外す。
        try {
            if (enable && handler == null) {
                forceZoomHandlers[view] = WebViewCompat.addDocumentStartJavaScript(view, forceZoomScript, setOf("*"))
            } else if (!enable && handler != null) {
                handler.remove()
                forceZoomHandlers[view] = null
            }
        } catch (e: RuntimeException) {
            forceZoomHandlers.remove(view)
        }
    }

    fun loadUrl(tab: MainTabData, url: String, handleOpenInBrowser: Boolean) {
        if (tab.isNavLock && !url.shouldLoadSameTabUser()) {
            controller.performNewTabLink(BrowserManager.LOAD_URL_TAB_NEW_RIGHT, tab, url, TabType.WINDOW)
            return
        }
        if (!checkUrl(tab, url, Uri.parse(url))) {
            if (!checkLoadPagePatternMatch(tab, url, handleOpenInBrowser)) {
                tab.mWebView.loadUrl(url)
                // 前のページを残すタブでは、読み込みを始めると内側の WebView が替わるので、その後に覚える。
                openBlockingPage(tab.mWebView, tab.mWebView.webView, url)
            }
        }
    }

    fun loadUrl(tab: MainTabData, url: String, target: Int, type: Int) {
        if (!checkNewTabLinkUser(target, tab, url, type))
            loadUrl(tab, url, target == BrowserManager.LOAD_URL_TAB_CURRENT_FORCE)
    }

    private fun checkNewTabLinkUser(perform: Int, tab: MainTabData, url: String, @TabType type: Int): Boolean {
        if (perform < 0)
            return false

        return when (perform) {
            BrowserManager.LOAD_URL_TAB_CURRENT, BrowserManager.LOAD_URL_TAB_CURRENT_FORCE -> false
            else -> !url.shouldLoadSameTabUser() && controller.performNewTabLink(perform, tab, url, type)
        }
    }

    private val lastRewrites = java.util.WeakHashMap<CustomWebView, Pair<String, Long>>()

    /** 最後に要求した主文書の URL。通信の横取り（IO スレッド）で書き、ページの表示の始まりで読む。 */
    private val mainFrameRequests = java.util.Collections.synchronizedMap(java.util.WeakHashMap<WebView, String>())

    /**
     * 広告ブロックの判定に使う今のページ。前のページを残すタブ（ファストバック）は内側に WebView をいくつも持つので、
     * タブごとではなく内側の WebView ごとに覚え、裏のページの通信が表のページの判定を変えないようにする。
     */
    private val blockingPages = BlockingPages<WebView>()

    /** ページで広告ブロックが働くか（広告ブロックが有効で、除外ページでない）。読み込み中は待つので、画面のスレッドでは呼ばない。 */
    private fun isBlockingEnabled(page: WebView): Boolean {
        val adBlock = adBlockController ?: return false
        return blockingPages.isEnabled(page) { !adBlock.isWhitePage(Uri.parse(it)) } == true
    }

    /** [isBlockingEnabled] を、最大 [waitMs] だけ待って返す。フィルタの読み込みに間に合わなければ null。 */
    private fun isBlockingEnabledWithin(page: WebView, waitMs: Long): Boolean? {
        val adBlock = adBlockController ?: return false
        return blockingPages.isEnabled(page) { adBlock.isWhitePageWithin(Uri.parse(it), waitMs)?.not() }
    }

    /** 新しいページへ移る。除外ページかどうかを決め直し、表のページなら遮断数を0に戻す。 */
    private fun openBlockingPage(web: CustomWebView, page: WebView, url: String) {
        if (blockingPages.open(page, url) && isFront(web, page)) SiteData.resetBlocked(web)
    }

    private fun countBlocked(web: CustomWebView, page: WebView) {
        if (isFront(web, page)) SiteData.countBlocked(web)
    }

    /**
     * 広告ブロックとマイニングの防止。止めるなら、代わりに返す応答を返す。ページの通信と Service Worker の通信で同じものを使う。
     * [pageUri] は通信の元のページ。[blocksAds] は広告ブロックがそのページで働くか（フィルタの読み込みを待つことがある）。
     */
    private fun block(request: WebResourceRequest, pageUri: Uri, blocksAds: () -> Boolean, onBlocked: () -> Unit): WebResourceResponse? {
        val adBlock = adBlockController
        if (adBlock != null && pageUri.host != null && blocksAds()) {
            val filter = adBlock.isBlock(request.getContentRequest(pageUri))
            if (filter != null) {
                if (request.isForMainFrame) return adBlock.createMainFrameDummy(activity, request.url, filter.pattern)
                onBlocked()
                return adBlock.createDummy(request.url, filter, request.getRequestOrigin(pageUri))
            }
        }
        val mining = miningProtector ?: return null
        if (!mining.isBlock(request.getContentRequest(pageUri))) return null
        onBlocked()
        return mining.dummy
    }

    /** リソース割り込みの一覧に合えば、置き換える中身を返す。 */
    private fun replaceResource(request: WebResourceRequest): WebResourceResponse? {
        resourceCheckerList?.forEach {
            when (it.check(request.url)) {
                ResourceChecker.SHOULD_RUN -> return it.getResource(activity.applicationContext)
                ResourceChecker.SHOULD_BREAK -> return null
                ResourceChecker.SHOULD_CONTINUE -> return@forEach
                else -> throw RuntimeException("unknown : " + it.check(request.url))
            }
        }
        return null
    }

    /**
     * Service Worker の通信にも、ページの通信と同じ規則を当てる（#184）。どのタブの通信かは分からないので、見出しにある元のサイトで決める。
     * 元のサイトが分からない通信と、ページ本体・枠の読み込み（見分けがつかない）は、広告ブロックでは止めない。
     */
    private val serviceWorkerHandler = ServiceWorkerRequests.Handler { request, isPrivate ->
        val source = request.getServiceWorkerPageUri()
        val blocked = if (source == null || request.isServiceWorkerNavigation) null else {
            block(request, source, { isBlockingEnabledFor(source.toString(), isPrivate) }) { countServiceWorkerBlocked(source.toString(), isPrivate) }
        }
        blocked ?: replaceResource(request)
    }

    /** Service Worker が受け持つサイト [source] で、広告ブロックが働くか。 */
    private fun isBlockingEnabledFor(source: String, isPrivate: Boolean): Boolean {
        val adBlock = adBlockController ?: return false
        return blockingPages.isEnabledFor(source, { (it as? JvmWebViewBridge)?.run { !isReleased && this.isPrivate == isPrivate } == true }) {
            !adBlock.isWhitePage(Uri.parse(it))
        }
    }

    /** Service Worker の通信を止めた数は、そのサイトを開いているタブが1つのときだけ、そのタブに足す。 */
    private fun countServiceWorkerBlocked(source: String, isPrivate: Boolean) = activity.runOnUiThread {
        controller.tabManager.loadedData.map { it.mWebView }
            .filter { it.isPrivate == isPrivate && blockingPages.isShowing(it.webView, source) }
            .singleOrNull()?.let(SiteData::countBlocked)
    }

    init {
        ServiceWorkerRequests.handleWith(serviceWorkerHandler)
    }

    /** [page] が表のページか。通信のスレッドからも呼ぶ。画面の側でページの一覧を書き換えている間は調べられないことがある。 */
    private fun isFront(web: CustomWebView, page: WebView) = runCatching { web.webView === page }.getOrDefault(false)

    private val mWebViewClient = object : CustomWebViewClient() {
        override fun shouldOverrideUrlLoading(web: CustomWebView, url: String, uri: Uri, method: String?, isForMainFrame: Boolean, userGesture: Boolean, isRedirect: Boolean): Boolean {
            if (isForMainFrame) {
                // 押したリンクから始まった移動は、続くリダイレクト先も対象にする（Chrome と同じ）。
                // 例: m.x.com → mobile.twitter.com（X アプリの既定ドメイン）→ Play ストア。
                val now = android.os.SystemClock.elapsedRealtime()
                if (userGesture && !isRedirect) gestureNavigations[web] = now
                // 操作を伴わない新しい移動（ページの script による自動遷移など）では、押した記録を引き継がない。
                if (!userGesture && !isRedirect) gestureNavigations.remove(web)
                val fromGesture = userGesture || (isRedirect && gestureNavigations[web]?.let { now - it < GESTURE_REDIRECT_WINDOW_MS } == true)
                if (fromGesture && openInDefaultApp(web, uri)) {
                    gestureNavigations.remove(web)
                    return true
                }
            }
            return shouldOverrideUrlLoading(web, url, uri, method, isForMainFrame)
        }

        /**
         * Chrome と同じく、リンクを押した移動の行き先に App Links の既定アプリ（ブラウザ以外）があれば、そのアプリで開く。
         * 例: X の「アプリで開く」は https://m.x.com/…?launch_app_store=true へのリンクで、ブラウザで読むと Play ストアへ転送される。
         * FLAG_ACTIVITY_REQUIRE_NON_BROWSER は、ブラウザ以外の既定の対応アプリがある場合だけ起動し、なければ例外になる（選択画面は出さない）。
         * 同じホスト内の移動は、サイト内の閲覧を妨げないよう対象外にする。
         */
        private val gestureNavigations = java.util.WeakHashMap<CustomWebView, Long>()

        private fun openInDefaultApp(web: CustomWebView, uri: Uri): Boolean {
            // Android 12 以降は、検証済みのドメイン（App Links）だけが既定のアプリになる。11 以前は対象外にする。
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !AppPrefs.open_app_links.get()) return false
            // プライベートモードとプライベートタブでは、閲覧先を外部のアプリへ渡さない。
            if (controller.isPrivate(web)) return false
            val scheme = uri.scheme?.lowercase(Locale.ENGLISH)
            if (scheme != "http" && scheme != "https") return false
            val url = uri.toString()
            // 同じサイト（登録可能ドメイン。www と m 等のサブドメイン違いを含む）の中の移動は対象外。
            val site = SiteData.site(url) ?: uri.host ?: return false
            val currentSite = web.url?.let { SiteData.site(it) ?: Uri.parse(it).host }
            if (currentSite != null && currentSite.equals(site, ignoreCase = true)) return false
            // URL パターン（新しいタブ・他アプリで開く等）に当たる移動は、その設定を優先する。
            if (patternManager.list.any { it.action !is WebSettingPatternAction && it.isMatchUrl(url) }) return false
            // removeparam・urlskip を当てた URL を渡し、追跡用の引数を外部のアプリへ渡さない。
            val target = adBlockController?.rewriteNavigation(uri)?.let(Uri::parse) ?: uri
            val intent = Intent(Intent.ACTION_VIEW, target)
                .addCategory(Intent.CATEGORY_BROWSABLE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER)
            return try {
                activity.startActivity(intent)
                true
            } catch (e: ActivityNotFoundException) {
                false
            } catch (e: SecurityException) {
                false
            }
        }

        override fun shouldOverrideUrlLoading(web: CustomWebView, url: String, uri: Uri, method: String?, isForMainFrame: Boolean): Boolean {
            // removeparam・urlskip: 主フレームの GET のページ移動だけを書き換える（iframe の移動・POST は変えない）。
            if (isForMainFrame && method.equals("GET", ignoreCase = true)) {
                val scheme = uri.scheme?.lowercase()
                if (scheme == "http" || scheme == "https") {
                    rewriteNavigation(web, uri)?.let { rewritten ->
                        // 書き換えた URL にも、新規タブ・URL パターン・他アプリの判定を通常どおり適用する。
                        if (shouldOverrideUrlLoading(web, rewritten, Uri.parse(rewritten))) return true
                        web.loadUrl(rewritten)
                        return true
                    }
                }
            }
            return shouldOverrideUrlLoading(web, url, uri)
        }

        /** 転送の先と、Service Worker が返すページは、主文書の要求が通知されないので、移動を始めるときに覚える。 */
        override fun onMainFrameNavigation(web: CustomWebView, page: WebView, url: String) = openBlockingPage(web, page, url)

        /**
         * 書き換え後の URL。サーバーが外した引数を付け直してリダイレクトし続ける場合などに備え、
         * 同じタブで同じ書き換えを短い間に繰り返さない。
         */
        private fun rewriteNavigation(web: CustomWebView, uri: Uri): String? {
            val rewritten = adBlockController?.rewriteNavigation(uri) ?: return null
            val now = android.os.SystemClock.elapsedRealtime()
            val last = lastRewrites[web]
            if (last != null && last.first == rewritten && now - last.second < REWRITE_REPEAT_WINDOW_MS) return null
            lastRewrites[web] = rewritten to now
            return rewritten
        }

        override fun shouldOverrideUrlLoading(web: CustomWebView, url: String, uri: Uri): Boolean {
            // スピードダイヤルのページの長押しからの依頼（#39）。新しいタブで開く設定などより先に受ける
            if (speedDialPage.handle(web, uri)) return true
            val data = controller.getTabOrNull(web) ?: return true

            val patternResult = checkLoadPagePatternMatch(data, url, false)

            if (patternResult || checkNewTabLinkAuto(getNewTabPerformType(data), data, url)) {
                if (web.url == null || data.mWebView.isBackForwardListEmpty) {
                    controller.removeTab(controller.indexOf(data.id))
                }
                return true
            }

            // ページの中から始まった移動。元のページで、アプリの内部の機能をどこまで使わせるかを決める。
            return checkUrl(data, url, uri, fromWebContent = PageNavigationPolicy.isFromWebContent(web.url))
        }

        override fun onPageStarted(web: CustomWebView, url: String, favicon: Bitmap?) {
            val data = controller.getTabOrNull(web) ?: return
            // 戻る・進むで、保持していたページをそのまま表示したとき（back/forward cache）。読み込みの終わりの通知は来ない。
            val page = web.webView
            val requestedUrl = mainFrameRequests.remove(page)
            val restored = RestoredPage.isRestored(url, web.progress, requestedUrl) {
                web.copyMyBackForwardList().run { current == size - 1 }
            }
            when {
                // 残していたページを表示したとき（#125）。移動先のページの扱いが残らないようにする。
                restored && blockingPages.url(page) != url -> openBlockingPage(web, page, url)
                // 要求が通知されずに始まった（Service Worker が返したページの再読み込みなど）。もう数えた遮断数は残す。
                requestedUrl == null -> blockingPages.reopen(page, url)
                else -> blockingPages.show(page, url)
            }

            if (AppPrefs.toolbar_auto_open.get()) {
                controller.expandToolbar()
                data.mWebView.isToolbarLocked = true
            }
            if (controller.isEnableFindOnPage && controller.isFindOnPageAutoClose) {
                controller.isEnableFindOnPage = false
            }
            checkSettingsPatternMatch(data, url)

            applyStartUserScript(web, url, mayBeKept = restored)

            data.onPageStarted(url, favicon)

            if (data === controller.currentTabData) {
                controller.notifyChangeWebState(data)
            }

            if (controller.isActivityPaused) {
                resumeWebViewTimers(data)
            }

            controller.stopAutoScroll()

            data.onStartPage()

            if (AppPrefs.save_tabs_for_crash.get())
                controller.tabManager.saveData()

            controller.tabManager.removeThumbnailCache(url)

            if (restored) {
                gestureNavigations.remove(web)
                controller.onPageFinished()
                onPageShown(data, web, url)
            }
        }

        override fun onDomContentLoaded(web: CustomWebView) {
            val data = controller.getTabOrNull(web) ?: return
            applyJavascriptInjection(data, web, data.url ?: web.url ?: "")
        }

        override fun onPageFinished(web: CustomWebView, url: String) {
            // ページが確定したら、押したリンクの記録（リダイレクトをアプリで開く判定）を終える。
            gestureNavigations.remove(web)
            controller.onPageFinished()
            val data = controller.getTabOrNull(web) ?: return
            // DOMContentLoaded の橋渡しが間に合わなかったページでも要素フィルタを適用する。
            applyCosmeticFiltering(web, url)
            // 小さなページでは DOMContentLoaded の通知がまだ届いていないので、終わりのスクリプトを先に実行する（#185）。
            applyEndUserScript(web, url, finishedUrl = url)
            applyIdleUserScript(web, url)
            onPageShown(data, web, url)

            // プライベートモードとプライベートタブでは、スピードダイヤルのアイコンを取りに行かない（通常のタブの Cookie を使い、痕跡も残るため）。
            if (!controller.isPrivate(web) && speedDialManager.isNeedUpdate(data.originalUrl)) {
                web.evaluateJavascript(Scripts.GET_ICON_URL) {
                    val iconUrl = if (it.startsWith('"') && it.endsWith('"')) it.substring(1, it.length - 1) else it

                    if (iconUrl.isEmpty() || iconUrl == "null") {
                        speedDialManager.updateAsync(data.originalUrl, faviconManager[data.originalUrl])
                    } else {
                        if (iconUrl.startsWith("data", ignoreCase = true)) {
                            EncodedImage(iconUrl)?.let { image ->
                                speedDialManager.updateAsync(data.originalUrl, image.image)
                            }
                        } else {
                            val userAgent = data.mWebView.getUserAgent()
                            GlobalScope.launch(Dispatchers.IO) {
                                val cookie = CookieManager.getInstance().getCookie(url)
                                val icon = controller.okHttpClient
                                    .getImage(iconUrl, userAgent, url, cookie)
                                speedDialManager.updateAsync(data.originalUrl, icon)
                            }
                        }
                    }
                }
            }
        }

        /** ページの表示が終わったときの、タブと画面の更新。保持していたページを表示したときも通る。 */
        private fun onPageShown(data: MainTabData, web: CustomWebView, url: String) {
            if (controller.isActivityPaused) {
                pauseWebViewTimers(data)
            }

            data.onPageFinished(web, url)

            controller.requestAdjustWebView()

            if (data === controller.currentTabData) {
                controller.notifyChangeWebState(data)

                web.view.postDelayed({ controller.adjustBrowserPadding(data) }, 50)
            }

            controller.tabManager.takeThumbnailIfNeeded(data)

            if (AppPrefs.save_tabs_for_crash.get())
                controller.tabManager.saveData()
        }

        private fun applyJavascriptInjection(tab: MainTabData, web: CustomWebView, url: String) {
            if (tab.renderingMode >= 0) {
                applyRenderingMode(web, tab.renderingMode)
                tab.resetRenderingMode()
            }
            if (web.isInvertMode) {
                web.evaluateJavascript(invertEnableJs, null)
            }
            applyCosmeticFiltering(web, url)

            applyEndUserScript(web, url)
        }

        private fun applyCosmeticFiltering(web: CustomWebView, url: String) {
            // 除外したページでは、通信の遮断・scriptlet と同じく要素の非表示も当てない（#103）。
            val page = web.webView
            when (isBlockingEnabledWithin(page, 0)) {
                true -> Unit
                false -> return
                // フィルタの読み込み中は画面を止めずに待ち、読み終わったときに同じページなら当てる。
                null -> {
                    val pageUrl = blockingPages.url(page)
                    GlobalScope.launch(Dispatchers.IO) {
                        if (!isBlockingEnabled(page)) return@launch
                        page.post {
                            if (web.webView === page && blockingPages.url(page) == pageUrl) applyCosmeticFiltering(web, url)
                        }
                    }
                    return
                }
            }
            adBlockController?.loadScript(Uri.parse(url))?.let {
                web.evaluateJavascript(it, null)
            }
        }

        override fun onPageChanged(web: CustomWebView, url: String, originalUrl: String, progress: Int, isLoading: Boolean) {
            controller.getTabOrNull(web)?.let { tab ->
                tab.onStateChanged(web.title, url, originalUrl, progress, isLoading, faviconManager)
                if (tab == controller.currentTabData) {
                    controller.notifyChangeWebState(tab)
                }
                checkSettingsPatternMatch(tab, url)
            }
            // ファストバックで残していたページを表示したとき。裏に回ったページの要求は、このページの判定に使わない。
            mainFrameRequests.remove(web.webView)
            openBlockingPage(web, web.webView, url)
            if (controller.isEnableFindOnPage && controller.isFindOnPageAutoClose) {
                controller.isEnableFindOnPage = false
            }
        }

        override fun onFormResubmission(web: CustomWebView, dontResend: Message, resend: Message) {
            AlertDialog.Builder(activity)
                .setTitle(web.url)
                .setMessage(R.string.form_resubmit)
                .setPositiveButton(android.R.string.ok) { _, _ -> resend.sendToTarget() }
                .setNegativeButton(android.R.string.cancel) { _, _ -> dontResend.sendToTarget() }
                .setOnCancelListener { dontResend.sendToTarget() }
                .show()
        }

        override fun doUpdateVisitedHistory(web: CustomWebView, url: String, isReload: Boolean) {
            // プライベートモードとプライベートタブは履歴に残さない（#15）。
            if (controller.isPrivate(web)) return
            val data = controller.getTabOrNull(web)?.originalUrl ?: return

            browserHistoryManager?.add(data)
        }

        override fun onReceivedHttpAuthRequest(web: CustomWebView, handler: HttpAuthHandler, host: String, realm: String) {
            HttpAuthRequestDialog(activity).requestHttpAuth(web, handler, host, realm)
        }

        override fun onReceivedError(view: CustomWebView, errorCode: Int, description: CharSequence, url: Uri) {
            if (errorCode == ERROR_UNSUPPORTED_SCHEME && url.toString().equals("citrus:speeddial", true)) {
                view.view.postDelayed({ view.reload() }, 50)
            }
        }

        override fun onReceivedSslError(web: CustomWebView, handler: SslErrorHandler, error: SslError) {
            if (!AppPrefs.ssl_error_alert.get()) {
                handler.cancel()
                return
            }

            if (activity.isFinishing) {
                handler.cancel()
                return
            }
            showSslErrorWarning(handler, error)
        }

        override fun shouldInterceptRequest(web: CustomWebView, page: WebView, request: WebResourceRequest): WebResourceResponse? {
            if ("citrus".equals(BrowserSchemeCompat.normalizeScheme(request.url.scheme), ignoreCase = true)) {
                if (request.url.isHelpUrl()) {
                    return request.url.getHelpResponse(activity)
                }
                val action = request.url.schemeSpecificPart

                if (action != null) {
                    when {
                        "speeddial".equals(action, ignoreCase = true) -> return speedDialHtml.createResponse()
                        "speeddial/base.css" == action -> return speedDialHtml.baseCss
                        "speeddial/custom.css" == action -> return speedDialHtml.customCss
                        "speeddial/speeddial.js" == action -> return speedDialHtml.script
                        action.startsWith("speeddial/img/") -> return speedDialHtml.getImage(action)
                    }
                }
            }

            if ("file".equals(request.url.scheme, ignoreCase = true)) {
                return WebResourceResponse("text/text", "UTF-8", EmptyInputStream())
            }

            WebViewProxy.blockUntilApplied()?.let { return it }

            if (request.isForMainFrame) mainFrameRequests[page] = request.url.toString()

            if (request.isForMainFrame) openBlockingPage(web, page, request.url.toString())
            // 判定にタブの一覧を使わない。一覧は画面の側で同時に書き換わるので、見つからない間の通信を通してしまう。
            val uri = request.getAdBlockPageUri(Uri.parse(blockingPages.url(page) ?: ""))

            return block(request, uri, { isBlockingEnabled(page) }) { countBlocked(web, page) } ?: replaceResource(request)
        }
    }

    fun checkLoadPagePatternMatch(tab: MainTabData, url: String?, handleOpenInBrowser: Boolean): Boolean {
        if (url == null) return false

        if (BrowserSchemeCompat.normalizeUrl(url).startsWith("citrus://help")) {
            if (!tab.mWebView.webSettings.javaScriptEnabled) {
                if (tab.resetAction == null) {
                    tab.resetAction = WebSettingResetAction(tab)
                }
                tab.mWebView.webSettings.javaScriptEnabled = true
            }
        }

        for (item in patternManager.list) {
            if (item.action is WebSettingPatternAction) continue
            if (!item.isMatchUrl(url)) continue

            if (handleOpenInBrowser && item.action is OpenOthersPatternAction) {
                continue
            } else if (item.action.run(activity, tab, url))
                return true
        }
        return false
    }

    fun checkSettingsPatternMatch(tab: MainTabData, url: String?) {
        if (url == null) return
        var normalSettings = true
        var changeSetting = false

        if (BrowserSchemeCompat.normalizeUrl(url).startsWith("citrus://help")) {
            normalSettings = false
            changeSetting = true
        }

        for (item in patternManager.list) {
            if (item.action !is WebSettingPatternAction) continue
            if (!item.isMatchUrl(url)) continue

            if (tab.resetAction != null && tab.resetAction.patternAction == item.action) {
                normalSettings = false
                continue
            }

            /* save normal settings */
            if (tab.resetAction == null)
                tab.resetAction = WebSettingResetAction(tab)
            tab.resetAction.patternAction = item.action as WebSettingPatternAction

            /* change web settings */
            item.action.run(activity, tab, url)
            changeSetting = true
        }

        if (changeSetting) {
            applyThirdPartyCookies(tab)
            applyCookiePermission()
            return
        }

        /* reset to normal */
        if (normalSettings && tab.resetAction != null) {
            tab.resetAction.reset(tab)
            applyThirdPartyCookies(tab)
            applyCookiePermission()
            tab.resetAction = null
            controller.notifyChangeWebState()
        }
    }

    private fun onDownloadStart(web: CustomWebView, url: String, userAgent: String, contentDisposition: String, mimetype: String, contentLength: Long) {
        val referrer = web.url
        if (url.startsWith("blob")) {
            web.evaluateJavascript(activity.getBlobDownloadJavaScript(url, controller.secretKey), null)
            return
        }

        when (AppPrefs.download_action.get()) {
            PreferenceConstants.DOWNLOAD_DO_NOTHING -> {
            }
            PreferenceConstants.DOWNLOAD_AUTO -> if (WebDownloadUtils.shouldOpen(contentDisposition)) {
                actionOpen(url, referrer, userAgent, contentDisposition, mimetype, contentLength)
            } else {
                actionDownload(url, referrer, userAgent, contentDisposition, mimetype, contentLength)
            }
            PreferenceConstants.DOWNLOAD_DOWNLOAD -> actionDownload(url, referrer, userAgent, contentDisposition, mimetype, contentLength)
            PreferenceConstants.DOWNLOAD_OPEN -> actionOpen(url, referrer, userAgent, contentDisposition, mimetype, contentLength)
            PreferenceConstants.DOWNLOAD_SHARE -> actionShare(url)
            PreferenceConstants.DOWNLOAD_SELECT -> {

                AlertDialog.Builder(activity)
                    .setTitle(R.string.download)
                    .setItems(
                        arrayOf(getString(R.string.download), getString(R.string.open), getString(R.string.share))
                    ) { _, which ->
                        when (which) {
                            0 -> actionDownload(url, referrer, userAgent, contentDisposition, mimetype, contentLength)
                            1 -> actionOpen(url, referrer, userAgent, contentDisposition, mimetype, contentLength)
                            2 -> actionShare(url)
                        }
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        }

        if (web.isBackForwardListEmpty) {
            controller.removeTab(controller.indexOf(web.identityId))
        }
    }

    private fun actionDownload(url: String, referrer: String?, userAgent: String, contentDisposition: String, mimetype: String, contentLength: Long) {
        activity.showDialog(DownloadDialog(url, userAgent, contentDisposition, mimetype, contentLength, referrer), "download")
    }

    private fun actionOpen(url: String, referrer: String?, userAgent: String, contentDisposition: String, mimetype: String, contentLength: Long) {
        if (!WebDownloadUtils.openFile(activity, url, mimetype)) {
            //application not found
            Toast.makeText(activity.applicationContext, R.string.app_notfound, Toast.LENGTH_SHORT).show()
            actionDownload(url, referrer, userAgent, contentDisposition, mimetype, contentLength)
        }
    }

    private fun actionShare(url: String) {
        WebUtils.shareWeb(activity, url, null)
    }

    private inner class MyWebChromeClient : CustomWebChromeClient() {
        private var geoView: GeolocationPermissionToolbar? = null

        override fun onProgressChanged(web: CustomWebView, newProgress: Int) {
            val data = controller.getTabOrNull(web) ?: return

            data.onProgressChanged(newProgress)

            if (data === controller.currentTabData) {
                if (data.isInPageLoad)
                    controller.notifyChangeProgress(data)
                else
                    controller.notifyChangeWebState(data)
            }

            if (data.isStartDocument) {
                data.isStartDocument = false
                web.onPageDocumentStart()
            }
        }

        override fun onReceivedTitle(web: CustomWebView, title: String) {
            val data = controller.getTabOrNull(web) ?: return

            data.onReceivedTitle(title)

            if (!controller.isPrivate(web)) browserHistoryManager?.update(data.originalUrl, title)
        }

        override fun onReceivedIcon(web: CustomWebView, icon: Bitmap) {
            val data = controller.getTabOrNull(web) ?: return

            // プライベートモードとプライベートタブのファビコンは、タブの表示にだけ使い、保存しない。
            if (!controller.isPrivate(web)) faviconManager.updateAsync(data.originalUrl, icon)

            data.onReceivedIcon(icon)
        }

        override fun onRequestFocus(web: CustomWebView) {
            val i = controller.indexOf(web.identityId)
            if (i >= 0)
                controller.setCurrentTab(i)
        }


        override fun onCreateWindow(view: CustomWebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
            // 利用者の操作によらないポップアップは、設定で許可したとき・許可したサイトだけ開く（Issue #11）。
            if (!isUserGesture && !AppPrefs.web_popup.get()) {
                val site = SiteData.popupSite(view.url)
                if (site == null || !SiteData.isPopupAllowed(controller.activity, site)) {
                    notifyPopupBlocked(site)
                    return false
                }
            }
            controller.checkNewTabLink(AppPrefs.newtab_blank.get(), resultMsg.obj as WebView.WebViewTransport)
            resultMsg.sendToTarget()
            return true
        }

        private fun notifyPopupBlocked(site: String?) {
            val root = controller.activity.findViewById<android.view.View>(android.R.id.content) ?: return
            val bar = com.google.android.material.snackbar.Snackbar.make(root, R.string.popup_blocked, com.google.android.material.snackbar.Snackbar.LENGTH_LONG)
            if (site != null) {
                bar.setAction(R.string.popup_allow) {
                    SiteData.setPopupAllowed(controller.activity, site, true)
                    Toast.makeText(controller.activity, controller.activity.getString(R.string.popup_allowed_retry, site), Toast.LENGTH_LONG).show()
                }
            }
            bar.show()
        }

        override fun onCloseWindow(web: CustomWebView) {
            val i = controller.indexOf(web.identityId)
            if (i >= 0)
                controller.removeTab(i)
        }

        override fun onShowFileChooser(webView: WebView, filePathCallback: ValueCallback<Array<Uri>?>, fileChooserParams: FileChooserParams): Boolean {
            val handler = webUploadHandler ?: WebUploadHandler().also { webUploadHandler = it }
            handler.start(filePathCallback)

            ui {
                // 画像・動画を受け付ける入力欄では、カメラの権限を確かめてから撮影の選択肢を出す（#13）。
                val camera = handler.acceptsCapture(fileChooserParams) && canUseCamera()
                try {
                    val intent = handler.createIntent(activity, fileChooserParams, camera, getString(R.string.select_file))
                    controller.startActivity(intent, BrowserController.REQUEST_WEB_UPLOAD)
                } catch (e: ActivityNotFoundException) {
                    Toast.makeText(activity.applicationContext, R.string.app_notfound, Toast.LENGTH_SHORT).show()
                    // 結果を返さないと、そのページでは以後ファイル選択が出なくなる。
                    handler.cancel()
                }
            }
            return true
        }

        /**
         * カメラの権限があるか。無ければここで求める。
         * 拒否されたとき（「今後表示しない」を含む）は、設定画面へは誘導せずにカメラなしで進める。
         */
        private suspend fun canUseCamera(): Boolean {
            if (ContextCompat.checkSelfPermission(activity, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) return true
            var result = AsyncPermissions(activity).request(Manifest.permission.CAMERA)
            if (result is PermissionResult.ShouldShowRationale) result = result.proceed()
            return result is PermissionResult.Granted
        }

        override fun onJsAlert(view: CustomWebView, url: String, message: String, result: JsResult): Boolean {
            val tab = controller.getTabOrNull(view) ?: return true
            if (tab.isAlertAllowed && !activity.isFinishing) {
                JsAlertDialog(activity)
                    .setAlertMode(url, message, tab.alertMode == MainTabData.ALERT_MULTIPULE) { dialogResult, blockAlert ->
                        if (dialogResult) result.confirm() else result.cancel()
                        if (blockAlert) tab.alertMode = MainTabData.ALERT_BLOCKED
                    }
                    .show()
                tab.alertMode = MainTabData.ALERT_MULTIPULE
            } else {
                result.cancel()
            }
            return true
        }

        override fun onJsConfirm(view: CustomWebView, url: String, message: String, result: JsResult): Boolean {
            val tab = controller.getTabOrNull(view) ?: return true
            if (tab.isAlertAllowed && !activity.isFinishing) {
                JsAlertDialog(activity)
                    .setConfirmMode(url, message, tab.alertMode == MainTabData.ALERT_MULTIPULE) { dialogResult, blockAlert ->
                        if (dialogResult) result.confirm() else result.cancel()
                        if (blockAlert) tab.alertMode = MainTabData.ALERT_BLOCKED
                    }
                    .show()
                tab.alertMode = MainTabData.ALERT_MULTIPULE
            } else {
                result.cancel()
            }
            return true
        }

        override fun onJsPrompt(view: CustomWebView, url: String, message: String, defaultValue: String, result: JsPromptResult): Boolean {
            val tab = controller.getTabOrNull(view) ?: return true
            if (tab.isAlertAllowed && !activity.isFinishing) {
                JsAlertDialog(activity)
                    .setPromptMode(url, message, defaultValue, tab.alertMode == MainTabData.ALERT_MULTIPULE) { dialogResult, blockAlert ->
                        if (dialogResult != null) result.confirm(dialogResult) else result.cancel()
                        if (blockAlert) tab.alertMode = MainTabData.ALERT_BLOCKED
                    }
                    .show()
                tab.alertMode = MainTabData.ALERT_MULTIPULE
            } else {
                result.cancel()
            }
            return true
        }


        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            controller.showCustomView(view, callback)
        }

        override fun onHideCustomView() {
            controller.hideCustomView()
        }

        override fun getVideoLoadingProgressView(): View? = controller.getVideoLoadingProgressView()

        override fun onGeolocationPermissionsHidePrompt() {
            geoView?.let {
                controller.toolbarManager.hideGeolocationPermissionPrompt(it)
                geoView = null
            }
        }

        override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) {
            if (geoView == null) {
                geoView = object : GeolocationPermissionToolbar(activity, controller) {
                    override fun onHideToolbar() {
                        controller.toolbarManager.hideGeolocationPermissionPrompt(geoView!!)
                        geoView = null
                    }
                }
                controller.toolbarManager.showGeolocationPermissionPrompt(geoView!!)
            }
            geoView!!.onGeolocationPermissionsShowPrompt(origin, callback)
        }

        override fun getVisitedHistory(callback: ValueCallback<Array<String>>) {
            browserHistoryManager?.run {
                thread {
                    callback.onReceiveValue(getHistoryArray(3000))
                }
            }
        }

        override fun onPermissionRequest(web: CustomWebView, request: PermissionRequest) {
            if (AppPrefs.webRtc.get()) {
                WebRtcPermission.getInstance(webPermissionsDao).requestPermission(request, controller.webRtcRequest, isPrivate = controller.isPrivate(web))
            } else {
                ui { request.deny() }
            }
        }

        override fun getDefaultVideoPoster(): Bitmap? {
            return BitmapFactory.decodeResource(controller.resourcesByInfo, R.drawable.ic_movie_play_white)
        }
    }

    /**
     * @param fromWebContent ページ（アプリの内部のページ以外）の中から始まった移動なら true。
     * 利用者が URL 欄・ブックマーク・操作から開いた URL は false（今までどおり、すべての内部の URL を開ける）。
     */
    private fun checkUrl(data: MainTabData, url: String, uri: Uri, fromWebContent: Boolean = false): Boolean {
        val scheme = BrowserSchemeCompat.normalizeScheme(uri.scheme) ?: return false

        when (scheme.lowercase(Locale.ENGLISH)) {
            "intent" -> {
                try {
                    val intent = Intent.parseUri(migrateLegacyBrowserIntentUri(url), Intent.URI_INTENT_SCHEME)

                    if (intent != null) {
                        // ページからの intent: は、ほかのアプリのリンクとして開ける範囲に限る（このアプリの画面を直接指定させない）。
                        if (fromWebContent) intent.restrictToBrowsableLink()
                        if (!fromWebContent && BookmarkActivity::class.java.name == intent.component?.className) {
                            controller.startActivity(intent, BrowserController.REQUEST_BOOKMARK)
                        } else {
                            val canOpen = PageNavigationPolicy.allowsExternalIntent(fromWebContent, intent.data != null, intent.`package` != null)
                            if (canOpen) {
                                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                try {
                                    activity.startActivity(intent)
                                    return true
                                } catch (e: ActivityNotFoundException) {
                    } catch (e: SecurityException) {
                                    e.printStackTrace()
                                }

                            }
                            // 開けなかったときの代わりの URL は、ページ（http・https）だけを開く。
                            val fallbackUrl = intent.getStringExtra("browser_fallback_url")
                            if (fallbackUrl != null && PageNavigationPolicy.isAllowedFallbackUrl(fallbackUrl)) {
                                controller.loadUrl(data, fallbackUrl)
                            }
                        }
                        return true
                    }
                } catch (e: URISyntaxException) {
                    Logger.e(TAG, "Can't resolve intent://", e)
                }
            }
            "citrus" -> {
                var action = uri.schemeSpecificPart

                val intent: Intent
                if (action.isNullOrEmpty()) {
                    return false
                } else
                    if (action.indexOf('/') > -1) {
                        action = action.substring(0, action.indexOf('/'))
                    }
                // ページの中からは、アプリの画面（設定・履歴・デバッグなど）を開かせない。移動もさせずに受け止める。
                if (!PageNavigationPolicy.allowsInternalAction(action, fromWebContent)) return true
                when (action.lowercase(Locale.ENGLISH)) {
                    "settings", "setting" -> {
                        // ホームの設定リンクから戻った場合も、保存値をブラウザ内へ再読込する。
                        controller.openSettings(Intent(activity, MainSettingsActivity::class.java))
                        return true
                    }
                    "histories", "history" -> {
                        intent = Intent(activity, BrowserHistoryActivity::class.java)
                        intent.putExtra(Constants.intent.EXTRA_MODE_FULLSCREEN, controller.isFullscreenMode && DisplayUtils.isNeedFullScreenFlag())
                        intent.putExtra(Constants.intent.EXTRA_MODE_ORIENTATION, controller.requestedOrientationByCtrl)
                        controller.startActivity(intent, BrowserController.REQUEST_HISTORY)
                        return true
                    }
                    "downloads", "download" -> {
                        intent = Intent(activity, DownloadListActivity::class.java).apply {
                            putExtra(Constants.intent.EXTRA_MODE_FULLSCREEN, controller.isFullscreenMode && DisplayUtils.isNeedFullScreenFlag())
                            putExtra(Constants.intent.EXTRA_MODE_ORIENTATION, controller.requestedOrientationByCtrl)
                        }
                    }
                    "debug" -> intent = Intent(activity, DebugActivity::class.java)
                    "bookmarks", "bookmark" -> {
                        intent = Intent(activity, BookmarkActivity::class.java).apply {
                            putExtra(Constants.intent.EXTRA_MODE_FULLSCREEN, controller.isFullscreenMode && DisplayUtils.isNeedFullScreenFlag())
                            putExtra(Constants.intent.EXTRA_MODE_ORIENTATION, controller.requestedOrientationByCtrl)
                        }
                        controller.startActivity(intent, BrowserController.REQUEST_BOOKMARK)
                        return true
                    }
                    "search" -> {
                        controller.showSearchBox("", controller.indexOf(data.id), 0, "reverse".equals(uri.fragment, ignoreCase = true))
                        return true
                    }
                    "speeddial" -> return false
                    "home" -> {
                        val homePage = BrowserSchemeCompat.normalizeUrl(AppPrefs.home_page.get())
                        if ("citrus:home".equals(homePage, ignoreCase = true) || "citrus://home".equals(homePage, ignoreCase = true)) {
                            AppPrefs.home_page.set("about:blank")
                            AppPrefs.commit(activity, AppPrefs.home_page)
                        }
                        controller.loadUrl(data, AppPrefs.home_page.get())
                        return true
                    }
                    "resblock" -> {
                        controller.openSettings(Intent(activity, ResourceBlockListActivity::class.java))
                        return true
                    }
                    "adblock" -> {
                        controller.openSettings(Intent(activity, AdBlockActivity::class.java))
                        return true
                    }
                    "readitlater" -> intent = Intent(activity, ReadItLaterActivity::class.java)
                    "download-file" -> {
                        val keyData = uri.schemeSpecificPart.substring(action.length + 1)

                        val items = keyData.split('&', limit = 3)
                        if (items.size == 3 && items[0] == controller.secretKey) {
                            when (items[1]) {
                                "0" -> onDownloadStart(data.mWebView, items[2], "", "", "", -1)
                                "1" -> DownloadDialog(items[2], data.mWebView.webSettings.userAgentString)//TODO referer
                                    .show(controller.activity.supportFragmentManager, "download")
                                "2" -> {
                                    val file = DownloadFile(items[2], null, DownloadRequest(null, data.mWebView.webSettings.userAgentString, null))
                                    controller.activity.download(getDownloadFolderUri(controller.applicationContextInfo), file, null)
                                }
                                "3" -> ImageClipboard.share(controller.activity, controller.okHttpClient, items[2], null, null)
                                "4" -> ImageClipboard.copy(controller.activity, controller.okHttpClient, items[2], null, null)
                            }
                        }
                        return true
                    }
                    else -> return false
                }
                activity.startActivity(intent)
                return true
            }
            "mailto" -> {
                try {
                    activity.startActivity(Intent(Intent.ACTION_SENDTO, uri))
                } catch (e: ActivityNotFoundException) {
                    controller.activity.longToast(R.string.app_notfound)
                }
                return true
            }
            "tel" -> {
                try {
                    activity.startActivity(Intent(Intent.ACTION_DIAL, uri))
                } catch (e: ActivityNotFoundException) {
                    controller.activity.longToast(R.string.app_notfound)
                }
                return true
            }
            "abp" -> {
                if (uri.host == "subscribe") {
                    if (subscribeAdBlockFilter(uri)) {
                        return true
                    }
                }
            }
            "http", "https" -> {
                if (uri.host == "subscribe.adblockplus.org" && uri.path == "/") {
                    if (subscribeAdBlockFilter(uri)) {
                        return true
                    }
                }
            }
        }

        if (AppPrefs.share_unknown_scheme.get()) {
            if (WebUtils.isOverrideScheme(uri)) {
                val intent = Intent(Intent.ACTION_VIEW, uri)
                val info = true
                if (info) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    try {
                        activity.startActivity(intent)
                        return true
                    } catch (e: ActivityNotFoundException) {
                    } catch (e: SecurityException) {
                        e.printStackTrace()
                    }

                }
                val fallbackUrl = intent.getStringExtra("browser_fallback_url")
                if (fallbackUrl != null && PageNavigationPolicy.isAllowedFallbackUrl(fallbackUrl)) {
                    controller.loadUrl(data, fallbackUrl)
                }
                return true
            }
        }
        data.url = url

        return false
    }

    private fun resetUserScript(enable: Boolean) {
        if (enable) {
            userScriptList = UserScriptDatabase(activity.applicationContext).enableJsDataList
        } else {
            if (userScriptList != null)
                userScriptList = null
        }
    }

    /**
     * 始まりのユーザースクリプトを実行する。戻る・進むで保持していたページを表示したときは、前に実行したものが
     * 残っているので、重ねて実行しない。[RestoredPage] の判定は推測で、復元したタブや Service Worker が扱うページも
     * 含むので（#180）、そのときはページに付けた印を見て決める。
     */
    private fun applyStartUserScript(web: CustomWebView, url: String, mayBeKept: Boolean) {
        scriptSteps.put(web.webView, PageSteps())?.close()
        if (userScriptList.isNullOrEmpty()) return
        if (!mayBeKept) {
            applyUserScript(web, url, UserScript.RunAt.START)
            web.markStartScriptsRun(url)
            return
        }
        applyUserScript(web, url, UserScript.RunAt.START) { web.decideStartScripts(url) }
    }

    /** 終わりのユーザースクリプトを、1つのページで1回だけ実行する。DOMContentLoaded と読み込みの終わりの、先に届いたほうで動く。 */
    private fun applyEndUserScript(web: CustomWebView, url: String, finishedUrl: String? = null) =
        applyUserScript(web, url, UserScript.RunAt.END) { web.decideEndScripts(finishedUrl) }

    private fun applyIdleUserScript(web: CustomWebView, url: String) = applyUserScript(web, url, UserScript.RunAt.IDLE)

    /** ページごとの、ユーザースクリプトの実行の順番。 */
    private val scriptSteps = WeakHashMap<WebView, PageSteps>()

    /**
     * [runAt] のスクリプトを、前の時点のスクリプトが済んでから実行する。
     * [decide] は、実行するかをページの中で決めさせ、その結果を表す JavaScript の式を返す。null なら必ず実行する。
     */
    private fun applyUserScript(web: CustomWebView, url: String, runAt: UserScript.RunAt, decide: (() -> String)? = null) {
        if (userScriptList.isNullOrEmpty()) return
        val page = web.webView
        val steps = scriptSteps.getOrPut(page) { PageSteps() }
        steps.add { done ->
            var remaining = 1
            fun finish() { if (--remaining == 0) done() }
            // 待つ間に、ファストバックで別のページの表示へ替わっていれば、実行しない。
            val isShown = web.webView === page
            val condition = if (isShown) decide?.invoke() else null
            for (script in userScriptList.orEmpty()) when {
                !isShown || script.runAt != runAt || !script.matches(url) -> {}
                condition == null -> web.evaluateJavascript(script.runnable, null)
                !script.isUnwrap -> web.evaluateJavascript("if ($condition) ${script.runnable}", null)
                // 囲まないスクリプトは、前に実行した let などが残っていると、条件を見る前に重ねた宣言のエラーになり、
                // ページにも通知される。そのため、条件を先に聞き、成り立つときだけ実行する。
                else -> {
                    remaining++
                    page.evaluateJavascript("!!($condition)") {
                        if (it == "true" && steps.isOpen) page.evaluateJavascript(script.runnable, null)
                        finish()
                    }
                }
            }
            finish()
            // ページが替わる最中に聞くと、返事が来ないことがある。続く時点のスクリプトまで止めないよう、待つのを打ち切る。
            if (remaining > 0) page.postDelayed({ done() }, SCRIPT_REPLY_LIMIT_MS)
        }
    }

    private fun UserScript.matches(url: String) =
        exclude.none { it.matcher(url).find() } && include.any { it.matcher(url).find() }

    private fun subscribeAdBlockFilter(uri: Uri): Boolean {
        val url = uri.getQueryParameter("location") ?: return false
        val title = uri.getQueryParameter("title") ?: url

        AbpFilterSubscribeDialog.create(title, url)
            .show(controller.activity.supportFragmentManager, "subscribe")

        return true
    }

    private fun checkNewTabLinkAuto(perform: Int, tab: MainTabData, url: String): Boolean {
        // 画面を開くだけの内部の URL は、新しいタブを作ると空のタブが残るので、今のタブのまま画面を開く（#76）。
        if (url.opensScreenOnly()) return false

        if (tab.isNavLock && !url.shouldLoadSameTabAuto()) {
            controller.performNewTabLink(BrowserManager.LOAD_URL_TAB_NEW_RIGHT, tab, url, TabType.WINDOW)
            return true
        }

        if (perform == BrowserManager.LOAD_URL_TAB_CURRENT)
            return false

        if (url.shouldLoadSameTabAuto())
            return false

        return if (url.shouldLoadSameTabScheme()) false else !((url == tab.url) || tab.mWebView.isBackForwardListEmpty) && controller.performNewTabLink(perform, tab, url, TabType.WINDOW)
    }

    /**
     * 履歴・ブックマーク・設定など、画面を開くだけで、タブにページを読み込まない内部の URL か。
     * 項目は [checkUrl] の citrus: の処理のうち、ページを読み込まないもの（home・speeddial は含めない）。
     */
    private fun String.opensScreenOnly(): Boolean {
        val uri = Uri.parse(BrowserSchemeCompat.normalizeUrl(this))
        if (!"citrus".equals(uri.scheme, ignoreCase = true)) return false
        val action = uri.schemeSpecificPart?.substringBefore('/')?.lowercase(Locale.ENGLISH) ?: return false
        return action in SCREEN_ONLY_ACTIONS
    }

    private fun getNewTabPerformType(tab: MainTabData): Int {
        return if ((tab.originalUrl ?: tab.url ?: "").isSpeedDial()) {
            AppPrefs.newtab_speeddial.get()
        } else {
            AppPrefs.newtab_link.get()
        }
    }

    fun pauseWebViewTimers(tab: MainTabData?): Boolean {
        Logger.d(TAG, "pauseWebViewTimers")
        if (tab == null) return true
        if (!tab.isInPageLoad) {
            Logger.d(TAG, "pauseTimers")
            tab.mWebView.pauseTimers()
            return true
        }
        return false
    }

    fun resumeWebViewTimers(tab: MainTabData?): Boolean {
        Logger.d(TAG, "resumeWebViewTimers")
        if (tab == null) return true
        val inLoad = tab.isInPageLoad
        val paused = controller.isActivityPaused
        if (!paused && !inLoad || paused && inLoad) {
            Logger.d(TAG, "resumeTimers")
            tab.mWebView.resumeTimers()
            return true
        }
        return false
    }

    var defaultRenderingMode: Int
        get() = webViewRenderingManager.defaultMode
        set(value) {
            webViewRenderingManager.defaultMode = value
        }

    fun applyRenderingMode(webView: CustomWebView, mode: Int) {
        if (webView.renderingMode == mode) return

        val oldIsInvert = webView.isInvertMode
        webViewRenderingManager.setWebViewRendering(webView, mode)
        if (oldIsInvert != webView.isInvertMode) {
            webView.evaluateJavascript(if (webView.isInvertMode) invertEnableJs else invertDisableJs, null)
        }
    }

    private fun getString(id: Int): String = activity.getString(id)

    /**
     * 証明書エラーの1段目（#12）。決定ボタンは「戻る」にし、進む操作は「詳細」の先にだけ置く。
     * 「戻る」は読み込みを止めるだけで、前のページへは移らない（画像などページの一部のエラーでも呼ばれるため）。
     */
    private fun showSslErrorWarning(handler: SslErrorHandler, error: SslError) {
        val host = Uri.parse(error.url).host ?: error.url
        AlertDialog.Builder(activity)
            .setTitle(R.string.ssl_error_title)
            .setMessage(activity.getString(R.string.ssl_error_summary, host))
            .setPositiveButton(R.string.ssl_error_back) { _, _ -> handler.cancel() }
            .setNeutralButton(R.string.ssl_error_details) { _, _ ->
                if (activity.isFinishing) handler.cancel() else showSslErrorDetails(handler, error)
            }
            .setOnCancelListener { handler.cancel() }
            .show()
    }

    /** 証明書エラーの2段目。URL と原因の一覧を示し、ここでだけ「それでも進む」を選べる。 */
    private fun showSslErrorDetails(handler: SslErrorHandler, error: SslError) {
        val view = View.inflate(activity, R.layout.dialog_ssl_error, null)
        view.findViewById<TextView>(R.id.urlTextView).apply {
            text = error.url
            setOnLongClickListener {
                activity.setClipboardWithToast(text.toString())
                true
            }
        }
        view.findViewById<TextView>(R.id.messageTextView).text =
            activity.getString(R.string.ssl_error_details_mes, error.getErrorMessages(activity).trimEnd())

        AlertDialog.Builder(activity)
            .setTitle(R.string.ssl_error_title)
            .setView(view)
            .setPositiveButton(R.string.ssl_error_back) { _, _ -> handler.cancel() }
            .setNegativeButton(R.string.ssl_error_proceed_unsafe) { _, _ ->
                // ページ情報で「暗号化されています」と表示しないよう、警告を無視して進んだことを記録する。
                SiteData.markCertificateError(error.url)
                handler.proceed()
            }
            .setOnCancelListener { handler.cancel() }
            .show()
    }

    private fun SslError.getErrorMessages(context: Context): String {
        val builder = StringBuilder()
        if (hasError(SslError.SSL_DATE_INVALID)) {
            builder.appendError(context.getText(R.string.ssl_error_certificate_date_invalid))
        }
        if (hasError(SslError.SSL_EXPIRED)) {
            builder.appendError(context.getText(R.string.ssl_error_certificate_expired))
                .appendErrorInfo(context.getText(R.string.ssl_error_certificate_expired_info), DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.DEFAULT).format(certificate.validNotAfterDate))
        }
        if (hasError(SslError.SSL_IDMISMATCH)) {
            builder.appendError(context.getText(R.string.ssl_error_certificate_domain_mismatch))
                .appendErrorInfo(context.getText(R.string.ssl_error_certificate_domain_mismatch_info), certificate.issuedTo.cName)
        }
        if (hasError(SslError.SSL_NOTYETVALID)) {
            builder.appendError(context.getText(R.string.ssl_error_certificate_not_yet_valid))
                .appendErrorInfo(context.getText(R.string.ssl_error_certificate_not_yet_valid_info), DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.DEFAULT).format(certificate.validNotBeforeDate))
        }
        if (hasError(SslError.SSL_UNTRUSTED)) {
            builder.appendError(context.getText(R.string.ssl_error_certificate_untrusted))
                .appendErrorInfo(context.getText(R.string.ssl_error_certificate_untrusted_info), certificate.issuedBy.dName)
        }
        if (hasError(SslError.SSL_INVALID)) {
            builder.appendError(context.getText(R.string.ssl_error_certificate_invalid))
        }
        return builder.toString()
    }

    private fun StringBuilder.appendError(sequence: CharSequence): StringBuilder {
        append(" - ").append(sequence).append("\n")
        return this
    }

    private fun StringBuilder.appendErrorInfo(sequence: CharSequence, info: CharSequence): StringBuilder {
        append("   ").append(sequence).append(info).append('\n')
        return this
    }

    fun String.isSpeedDialUrl(): Boolean {
        return "citrus:speeddial".equals(this, ignoreCase = true)
    }

    companion object {
        private const val TAG = "WebClient"
    }
}

/** 同じタブで同じ書き換えを繰り返さない時間。 */
private const val REWRITE_REPEAT_WINDOW_MS = 5_000L
private const val GESTURE_REDIRECT_WINDOW_MS = 10_000L

/** 囲まないユーザースクリプトの条件の返事を待つ上限。 */
private const val SCRIPT_REPLY_LIMIT_MS = 1_000L

/** 画面を開くだけで、タブにページを読み込まない citrus: の項目（#76）。 */
private val SCREEN_ONLY_ACTIONS = setOf(
    "settings", "setting", "histories", "history", "downloads", "download", "debug", "bookmarks", "bookmark",
    "search", "resblock", "adblock", "readitlater", "download-file",
)

/**
 * ページから渡された intent: を、ほかのアプリのリンクとして開ける形に限る。
 * 開く画面の直接の指定（component・selector）と、ファイルの読み書きの許可の受け渡しを外し、
 * リンクから開いてよいと宣言した画面（BROWSABLE）だけが受け取れるようにする。
 */
private fun Intent.restrictToBrowsableLink() {
    addCategory(Intent.CATEGORY_BROWSABLE)
    component = null
    selector = null
    clipData = null
    flags = flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION).inv()
}
