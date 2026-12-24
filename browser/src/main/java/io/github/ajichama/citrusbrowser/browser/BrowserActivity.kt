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

import androidx.core.content.IntentCompat

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.AlertDialog
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.Intent
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.gesture.GestureOverlayView
import android.graphics.Color
import android.media.AudioManager
import android.os.*
import android.print.PrintManager
import android.text.TextUtils
import android.view.*
import android.webkit.*
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.app.ActivityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.documentfile.provider.DocumentFile
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.google.android.material.appbar.AppBarLayout
import com.squareup.moshi.Moshi
import dagger.hilt.android.AndroidEntryPoint
import jp.hazuki.asyncpermissions.AsyncPermissions
import jp.hazuki.asyncpermissions.PermissionResult
import io.github.ajichama.citrusbrowser.adblock.BROADCAST_ACTION_UPDATE_AD_BLOCK_DATA
import io.github.ajichama.citrusbrowser.adblock.repository.abp.AbpDatabase
import io.github.ajichama.citrusbrowser.adblock.service.AbpUpdateService
import io.github.ajichama.citrusbrowser.adblock.ui.original.AddAdBlockDialog
import io.github.ajichama.citrusbrowser.bookmark.view.showAddBookmarkDialog
import io.github.ajichama.citrusbrowser.browser.behavior.BottomBarBehavior
import io.github.ajichama.citrusbrowser.browser.behavior.WebViewBehavior
import io.github.ajichama.citrusbrowser.browser.connecter.openable.BrowserOpenable
import io.github.ajichama.citrusbrowser.browser.connecter.openable.forEach
import io.github.ajichama.citrusbrowser.browser.databinding.BrowserActivityBinding
import io.github.ajichama.citrusbrowser.browser.speeddial.SpeedDialPageHandler
import io.github.ajichama.citrusbrowser.browser.manager.UserActionManager
import io.github.ajichama.citrusbrowser.browser.tab.TabManagerFactory
import io.github.ajichama.citrusbrowser.browser.view.Toolbar
import io.github.ajichama.citrusbrowser.core.eventbus.LocalEventBus
import io.github.ajichama.citrusbrowser.core.utility.extensions.appCacheFilePath
import io.github.ajichama.citrusbrowser.core.utility.extensions.getRealUserAgent
import io.github.ajichama.citrusbrowser.core.utility.extensions.getResColor
import io.github.ajichama.citrusbrowser.core.utility.log.ErrorReport
import io.github.ajichama.citrusbrowser.core.utility.log.Logger
import io.github.ajichama.citrusbrowser.core.utility.utils.ui
import io.github.ajichama.citrusbrowser.download.core.data.DownloadFile
import io.github.ajichama.citrusbrowser.download.repository.DownloadsDao
import io.github.ajichama.citrusbrowser.download.ui.FastDownloadActivity
import io.github.ajichama.citrusbrowser.download.ui.fragment.SaveWebArchiveDialog
import io.github.ajichama.citrusbrowser.favicon.FaviconManager
import io.github.ajichama.citrusbrowser.history.repository.BrowserHistoryManager
import io.github.ajichama.citrusbrowser.legacy.settings.preference.ClearBrowserDataAlertDialog
import io.github.ajichama.citrusbrowser.legacy.Constants
import io.github.ajichama.citrusbrowser.legacy.action.Action
import io.github.ajichama.citrusbrowser.legacy.action.ActionNameMap
import io.github.ajichama.citrusbrowser.legacy.action.item.AutoPageScrollAction
import io.github.ajichama.citrusbrowser.legacy.action.item.OpenOptionsMenuAction
import io.github.ajichama.citrusbrowser.legacy.action.item.TabListSingleAction
import io.github.ajichama.citrusbrowser.legacy.action.manager.ActionIconManager
import io.github.ajichama.citrusbrowser.legacy.action.manager.MenuActionManager
import io.github.ajichama.citrusbrowser.legacy.action.view.ActionActivity
import io.github.ajichama.citrusbrowser.legacy.browser.*
import io.github.ajichama.citrusbrowser.legacy.gesture.GestureManager
import io.github.ajichama.citrusbrowser.legacy.menuwindow.MenuWindow
import io.github.ajichama.citrusbrowser.legacy.readitlater.readItLater
import io.github.ajichama.citrusbrowser.legacy.settings.data.AppData
import io.github.ajichama.citrusbrowser.legacy.tab.BrowserTabManager
import io.github.ajichama.citrusbrowser.legacy.tab.TabListLayout
import io.github.ajichama.citrusbrowser.legacy.tab.UiTabManager
import io.github.ajichama.citrusbrowser.legacy.tab.manager.MainTabData
import io.github.ajichama.citrusbrowser.legacy.tab.manager.TabManager
import io.github.ajichama.citrusbrowser.legacy.tab.manager.TabStorage
import io.github.ajichama.citrusbrowser.legacy.tab.manager.WebViewProvider
import io.github.ajichama.citrusbrowser.legacy.toolbar.ToolbarManager
import io.github.ajichama.citrusbrowser.legacy.toolbar.sub.WebViewFindDialog
import io.github.ajichama.citrusbrowser.legacy.toolbar.sub.WebViewFindDialogFactory
import io.github.ajichama.citrusbrowser.legacy.toolbar.sub.WebViewPageFastScroller
import io.github.ajichama.citrusbrowser.legacy.utils.DisplayUtils
import io.github.ajichama.citrusbrowser.legacy.utils.WebUtils
import io.github.ajichama.citrusbrowser.legacy.utils.extensions.saveArchive
import io.github.ajichama.citrusbrowser.legacy.utils.network.ConnectionStateMonitor
import io.github.ajichama.citrusbrowser.legacy.webkit.*
import io.github.ajichama.citrusbrowser.legacy.webrtc.WebPermissionsDao
import io.github.ajichama.citrusbrowser.legacy.webrtc.WebRtcPermissionHandler
import io.github.ajichama.citrusbrowser.legacy.webrtc.core.WebRtcRequest
import io.github.ajichama.citrusbrowser.search.presentation.search.SearchActivity
import io.github.ajichama.citrusbrowser.ui.*
import io.github.ajichama.citrusbrowser.ui.app.SystemUiController
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import io.github.ajichama.citrusbrowser.ui.theme.ThemeData
import io.github.ajichama.citrusbrowser.ui.utils.*
import io.github.ajichama.citrusbrowser.ui.widget.PointerView
import io.github.ajichama.citrusbrowser.webview.CustomWebHistoryItem
import io.github.ajichama.citrusbrowser.webview.CustomWebView
import io.github.ajichama.citrusbrowser.webview.PrivateBrowsing
import io.github.ajichama.citrusbrowser.webview.WebViewFactory
import io.github.ajichama.citrusbrowser.webview.WebViewType
import io.github.ajichama.citrusbrowser.webview.listener.OnScrollChangedListener
import io.github.ajichama.citrusbrowser.webview.listener.OnScrollableChangeListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.*
import javax.inject.Inject
import kotlin.random.Random

@AndroidEntryPoint
class BrowserActivity : BrowserBaseActivity(), BrowserController, FinishAlertDialog.OnFinishDialogCallBack, AddAdBlockDialog.OnAdBlockListUpdateListener, WebRtcRequest, SaveWebArchiveDialog.OnSaveWebViewListener, WebViewProvider,
    ClearBrowserDataAlertDialog.OnBrowsingHistoryClearedListener {

    private lateinit var asyncPermissions: AsyncPermissions
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var actionController: ActionExecutor
    private val iconManager = ActionIconManager(this)
    private val selectionWebSearch = SelectionWebSearch(this) { query ->
        openInNewTab(WebUtils.makeSearchUrlFromQuery(query, AppPrefs.search_url.get(), "%s"), TabType.WINDOW)
    }
    private val connectionStateMonitor = ConnectionStateMonitor { isAvailable ->
        handler.post {
            for (tab in tabManager.loadedData) {
                tab.mWebView.setNetworkAvailable(isAvailable)
            }
        }
    }

    private val saveTabsRunnable = object : Runnable {
        override fun run() {
            tabManagerIn.saveData()

            val delay = AppPrefs.auto_tab_save_delay.get()
            if (delay > 0)
                handler.postDelayed(this, (delay * 1000).toLong())
        }
    }
    private val takeCurrentTabScreen = Runnable {
        tabManagerIn.currentTabData?.run {
            if (isShotThumbnail) {
                tabManagerIn.forceTakeThumbnail(this)
            }
        }
    }
    private val paddingReset = Runnable {
        tabManagerIn.currentTabData?.let {
            adjustBrowserPadding(it)
        }
    }
    private var scrollableChangeListener = object : OnScrollableChangeListener {
        override fun onScrollableChanged(scrollable: Boolean) {
            val tab = currentTabData ?: return
            adjustBrowserPadding(tab)
        }
    }

    private val scrollChangedListener: OnScrollChangedListener = { webView, _, t, _, _ ->
        binding.apply {
            webViewFastScroller.onPageScroll()
            webViewPageFastScroller?.onScrollWebView(webView)
            if (!bottomAlwaysOverlayToolbarPadding.forceHide) {
                val padding = if (bottomAlwaysOverlayToolbarPadding.visible) bottomAlwaysOverlayToolbar.height else 0
                if (t + webView.computeVerticalScrollExtentMethod() + padding > webView.verticalScrollRange - bottomAlwaysOverlayToolbar.height - scrollSlop) {
                    if (!bottomAlwaysOverlayToolbarPadding.visible) {
                        bottomAlwaysOverlayToolbarPadding.visible = true
                        bottomAlwaysOverlayToolbarPadding.height = bottomAlwaysOverlayToolbar.height
                    }
                } else {
                    bottomAlwaysOverlayToolbarPadding.visible = false
                }
            }
        }
    }

    private lateinit var browserState: BrowserState
    private lateinit var toolbar: Toolbar
    private lateinit var tabManagerIn: UiTabManager
    private lateinit var userActionManager: UserActionManager
    private lateinit var webViewBehavior: WebViewBehavior
    private lateinit var bottomBarBehavior: BottomBarBehavior
    private lateinit var webClient: WebClient
    private lateinit var menuWindow: MenuWindow
    private lateinit var uiController: SystemUiController
    private var scrollSlop: Int = 0

    private var isActivityDestroyed = false
    private var isResumed = false
    override var isActivityPaused: Boolean = true
        private set

    private val closedTabs by lazy { ClosedTabs(java.io.File(filesDir, ClosedTabs.FILE_NAME)) }
    private var webViewFindDialog: WebViewFindDialog? = null
    private var webViewPageFastScroller: WebViewPageFastScroller? = null
    private var webViewAutoScrollManager: WebViewAutoScrollManager? = null
    private var subGestureView: GestureOverlayView? = null
    private var tabListView: TabListLayout? = null
    private var webCustomViewHandler: WebCustomViewHandler? = null
    /** 最後に当てた「フルスクリーン」の設定の値。起動した直後は null。 */
    private val switchableSettings by lazy { SwitchableSettings(AppPrefs.getPreference(applicationContext)) }
    private val fullscreenSetting by lazy { switchableSettings.add(AppPrefs.fullscreen) }
    private val quickControlSetting by lazy { switchableSettings.add(AppPrefs.qc_enable) }
    private val orientationSetting by lazy { switchableSettings.add(AppPrefs.oritentation) }
    private val multiFingerSetting by lazy { switchableSettings.add(AppPrefs.multi_finger_gesture) }
    private val webGestureSetting by lazy { switchableSettings.add(AppPrefs.gesture_enable_web) }
    private var videoLoadingProgressView: View? = null
    private var mouseCursorView: PointerView? = null
    private var findOnPage: WebViewFindDialog? = null
    private var delayAction: Action? = null
    override val secretKey = Random.nextInt().toString(36)

    @Inject
    internal lateinit var webViewFactory: WebViewFactory

    @Inject
    internal lateinit var moshi: Moshi

    @Inject
    internal lateinit var abpDatabase: AbpDatabase

    @Inject
    internal lateinit var faviconManager: FaviconManager

    @Inject
    internal lateinit var okHttp: OkHttpClient

    @Inject
    internal lateinit var downloadsDao: DownloadsDao

    @Inject
    internal lateinit var webPermissionsDao: WebPermissionsDao

    private lateinit var binding: BrowserActivityBinding

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 画面を組み立てる間に、広告ブロックのフィルタを読み始める（#55）。
        if (!(applicationContext as BrowserApplication).browserState.isNeedLoad && AppPrefs.ad_block.get()) {
            io.github.ajichama.citrusbrowser.adblock.AdBlockController.preload(this, abpDatabase.abpDao())
        }

        binding = BrowserActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
        uiController = SystemUiController.create(window)
        //Crash workaround for pagePaddingHeight...
        binding.toolbarPadding.visibility = View.GONE

        actionController = ActionExecutor(this, faviconManager)
        browserState = (applicationContext as BrowserApplication).browserState

        if (browserState.isNeedLoad) {
            AppData.init(this, moshi, abpDatabase)
            browserState.isNeedLoad = false
        }

        if (AppPrefs.safe_browsing.get() &&
            WebViewFeature.isFeatureSupported(WebViewFeature.START_SAFE_BROWSING)) {
            WebViewCompat.startSafeBrowsing(applicationContext, null)
        }

        userActionManager = UserActionManager(this, this, actionController, iconManager)
        // 前回の終了時に残ったプライベートタブのデータを消す（プライベートタブは次の起動へ持ち越さない）。
        if (PrivateBrowsing.isSupported()) PrivateBrowsing.deleteData()
        // 判定は状態の引き継ぎの有無によらず先に行い、このプロセスで確かめ済みにする。
        // 裏で止められた後の起動は状態を引き継いで作り直すので、前回のタブをそのまま戻す。
        val discardLastTabs = shouldDiscardLastTabs() && savedInstanceState == null
        if (discardLastTabs && !AppPrefs.save_pinned_tabs.get()) TabStorage.deleteSaved(this)
        tabManagerIn = BrowserTabManager(TabManagerFactory.newInstance(this, webViewFactory, faviconManager), this)
        webClient = WebClient(this, this, abpDatabase, webPermissionsDao, faviconManager)

        toolbar = Toolbar(this, binding, this, actionController, iconManager)
        toolbar.addToolbarView(resources)

        webViewBehavior = (binding.webGestureOverlayView.layoutParams as CoordinatorLayout.LayoutParams).behavior as WebViewBehavior
        bottomBarBehavior = (binding.bottomOverlayLayout.layoutParams as CoordinatorLayout.LayoutParams).behavior as BottomBarBehavior
        binding.superFrameLayout.setOnImeShownListener { visible ->
            if (isImeShown != visible) {
                isImeShown = visible
                webViewBehavior.isImeShown = visible
                val tab = tabManagerIn.currentTabData
                if (tab != null) {
                    toolbar.notifyChangeWebState(tab)
                    adjustBrowserPadding(tab)
                }
                toolbar.onImeChanged(visible)

                if (!visible) {
                    uiController.apply {
                        barState = getScreenState()
                        updateConfigure()
                    }
                }
            }
        }
        binding.topToolbar.viewTreeObserver.addOnGlobalLayoutListener(object : ViewTreeObserver.OnGlobalLayoutListener {
            override fun onGlobalLayout() {
                binding.topToolbar.viewTreeObserver.removeOnGlobalLayoutListener(this)
                binding.coordinator.setToolbarHeight(binding.topToolbar.height)
                tabManager.onLayoutCreated()
                binding.bottomAlwaysOverlayToolbarPadding.height = binding.bottomAlwaysOverlayToolbar.height
            }
        })

        binding.pullToRefresh.apply {
            setOnChildScrollUpCallback { _, _ ->
                // クイックコントロールを開いている間は、下へ動かす指を「引っ張って更新」に取らせない。
                // SwipeRefreshLayout は指が動くたびにここを確かめるので、開いた後の動きから効く。
                if (userActionManager.isPieOpen) return@setOnChildScrollUpCallback true
                val tab = tabManagerIn.currentTabData ?: return@setOnChildScrollUpCallback true
                !(tab.mWebView?.canPullToRefresh ?: false) || !tab.isFinished
            }
            setOnRefreshListener {
                ui {
                    tabManagerIn.currentTabData?.apply {
                        mWebView.reload()
                        delay(RELOAD_ICON_TIME_LIMIT)
                    }
                    binding.pullToRefresh.isRefreshing = false
                }
            }
        }

        binding.webViewFastScroller.attachAppBarLayout(binding.coordinator, binding.appbar)
        binding.webGestureOverlayView.setWebFrame(binding.appbar)
        keepTopToolbarsBelowCutout()

        onPreferenceReset()

        if (savedInstanceState != null) {
            restoreWebState()
        } else {
            val cookie = CookieManager.getInstance()
            cookie.removeSessionCookies(null)

            // メニューの「終了」と同じく、固定したタブだけは残す設定に従う（#58）。
            if (discardLastTabs && AppPrefs.save_pinned_tabs.get()) tabManagerIn.clearExceptPinnedTab()
            tabManagerIn.loadData()
            if (tabManagerIn.size() > 0 && tabManagerIn.currentTabNo >= 0 && tabManagerIn.currentTabNo < tabManagerIn.size()) {
                setCurrentTab(tabManagerIn.currentTabNo)
                toolbar.scrollTabTo(tabManagerIn.currentTabNo)
            }

            handleIntent(intent)
        }

        if (tabManagerIn.isEmpty) {
            val tab = addNewTab(TabType.DEFAULT)
            setCurrentTab(0)
            loadUrl(tab, AppPrefs.home_page.get())
        }
        toolbar.notifyChangeWebState()

        webViewBehavior.setController(this)

        binding.webGestureOverlayView.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_UP) {
                requestAdjustWebView()
            }
            userActionManager.onTouchEvent(event)
        }
        scrollSlop = ViewConfiguration.get(this).scaledPagingTouchSlop
    }

    override fun onStart() {
        super.onStart()

        if (AppPrefs.auto_tab_save_delay.get() > 0)
            handler.post(saveTabsRunnable)

        if (isActivityPaused) {
            isActivityPaused = false
            tabManagerIn.currentTabData?.let {
                it.mWebView.onResume()
                webClient.resumeWebViewTimers(it)
            }
        } else {
            Logger.w(TAG, "Activity is already started")
        }


        if (AppPrefs.proxy_set.get()) {
            val http = AppPrefs.proxy_address.get()
            val https = if (AppPrefs.proxy_https_set.get()) AppPrefs.proxy_https_address.get() else null
            WebViewProxy.setProxy(http, https)
        } else {
            WebViewProxy.clearProxy()
        }

        connectionStateMonitor.enable(this)

        val tab = tabManagerIn.currentTabData
        if (tab != null && tab.mWebView.view.parent == null) {
            setCurrentTab(tabManagerIn.currentTabNo)
        }

        LocalEventBus.getDefault().observe(this, this::onNotifyEvent)

        delayAction?.let {
            actionController.run(it)
            delayAction = null
        }
    }

    /** 前面に戻ったときに、ほかの画面で履歴が消されたかを見るための回数（#98）。 */
    private var seenHistoryClears = ClearBrowserDataAlertDialog.historyClears.get()

    /** この画面から出した「データの消去」で履歴を消したときに、閉じたタブの一覧も消す（#98）。 */
    override fun onBrowsingHistoryCleared() {
        seenHistoryClears = ClearBrowserDataAlertDialog.historyClears.get()
        closedTabs.clear()
    }

    override fun onResume() {
        super.onResume()
        isResumed = true
        // 設定画面で履歴を消したときは、閉じたタブの記録も消す（ファイルに残さないプライベートタブの分も。#98）。
        val historyClears = ClearBrowserDataAlertDialog.historyClears.get()
        if (historyClears != seenHistoryClears) {
            seenHistoryClears = historyClears
            closedTabs.clear()
        }
        closedTabs.dropIfFileDeleted()
    }

    override fun onPostResume() {
        super.onPostResume()
        setFullscreenIfEnable()
        toolbar.resetToolBar()
        asyncPermissions = AsyncPermissions(this)
        if (!checkBrowserPermission()) {
            ui { requestBrowserPermissions(asyncPermissions) }
        }
        if (AppPrefs.ad_block.get()) {
            // 更新期限だけでなく、保存済みパーサー版の再生成要否も更新側で判定する。
            AbpUpdateService.updateAll(this)
        }
    }

    override fun onPause() {
        super.onPause()
        isResumed = false
    }

    override fun onStop() {
        super.onStop()
        tabListView?.closeSnackBar()

        tabManagerIn.saveData()
        handler.removeCallbacks(saveTabsRunnable)
        faviconManager.save()

        GlobalScope.launch(Dispatchers.IO) {
            CookieManager.getInstance().flush()
        }

        if (isActivityPaused) {
            Logger.w(TAG, "Activity is already stopped")
            return
        }

        if (AppPrefs.pause_web_background.get()) {
            isActivityPaused = true

            val tab = tabManagerIn.currentTabData
            if (tab != null) {
                tab.mWebView.onPause()
                webClient.pauseWebViewTimers(tab)
            }
        }

        WebViewProxy.clearProxy()

        connectionStateMonitor.disable(this)
    }

    override fun onDestroy() {
        Logger.d(TAG, "onDestroy()")
        super.onDestroy()
        destroy()
    }

    private fun destroy() {
        if (isActivityDestroyed)
            return

        webCustomViewHandler?.run {
            hideCustomView(this@BrowserActivity)
            webCustomViewHandler = null
        }
        binding.webFrameLayout.removeAllViews()
        binding.webGestureOverlayView.removeAllViews()
        tabManagerIn.destroy()
        switchableSettings.close()
        webClient.destroy()
        isActivityDestroyed = true
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus)
            setFullscreenIfEnable()
    }

    /**
     * 全画面でステータスバーを隠しているとき、上に表示したままのツールバーは、画面の切り欠きの下に置く（#90）。
     * 上のツールバーが隠れていてページだけのときは、今までどおり切り欠きの横まで使う（#75。帯を残さない）。
     */
    private fun keepTopToolbarsBelowCutout() {
        val appbar = binding.appbar
        ViewCompat.setOnApplyWindowInsetsListener(appbar) { view, insets ->
            val statusBarShown = insets.isVisible(WindowInsetsCompat.Type.statusBars())
            val cutoutTop = insets.getInsets(WindowInsetsCompat.Type.displayCutout()).top
            val hasTopToolbar = binding.topToolbar.height > 0 || binding.topAlwaysToolbar.height > 0
            view.updatePadding(top = if (!statusBarShown && hasTopToolbar) cutoutTop else 0)
            insets
        }
        // ツールバーの表示が切り替わって、上のツールバーの有無が変わったら当て直す。
        val reapply = View.OnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if ((bottom > top) != (oldBottom > oldTop)) ViewCompat.requestApplyInsets(appbar)
        }
        binding.topToolbar.addOnLayoutChangeListener(reapply)
        binding.topAlwaysToolbar.addOnLayoutChangeListener(reapply)
    }

    private fun setFullscreenIfEnable() {
        uiController.barState = getScreenState()
        uiController.updateConfigure()
    }

    private fun getScreenState(): SystemUiController.State = SystemBarPolicy.state(
        pageFullscreen = webCustomViewHandler?.isCustomViewShowing == true,
        browserFullscreen = isFullscreenMode,
        hideMode = AppPrefs.fullscreen_hide_mode.get(),
    )

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onSaveInstanceState(bundle: Bundle) {
        super.onSaveInstanceState(bundle)
        saveWebState()
    }

    private fun saveWebState(): Boolean {
        if (isActivityDestroyed)
            return false
        tabListView?.run {
            closeSnackBar()
        }
        tabManagerIn.saveData()
        return true
    }

    private fun restoreWebState() {
        tabManagerIn.loadData()
        if (!tabManagerIn.isEmpty) {
            toolbar.scrollTabTo(tabManagerIn.currentTabNo)
            toolbar.notifyChangeWebState()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        toolbar.onActivityConfigurationChanged(newConfig)
    }

    override fun onLowMemory() {
        super.onLowMemory()
        videoLoadingProgressView = null
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        when (requestCode) {
            BrowserController.REQUEST_WEB_UPLOAD -> webClient.webUploadResult(resultCode, data)
            BrowserController.REQUEST_SEARCHBOX -> {
                if (resultCode != RESULT_OK || data == null) return
                val query = data.getStringExtra(SearchActivity.EXTRA_QUERY)!!
                val searchUrl = data.getStringExtra(SearchActivity.EXTRA_SEARCH_URL)!!

                if (TextUtils.isEmpty(query)) return

                val url = when (data.getIntExtra(SearchActivity.EXTRA_SEARCH_MODE, SearchActivity.SEARCH_MODE_AUTO)) {
                    SearchActivity.SEARCH_MODE_URL -> query.makeUrl()
                    SearchActivity.SEARCH_MODE_WORD -> WebUtils.makeSearchUrlFromQuery(query, searchUrl, "%s")
                    else -> query.makeUrlFromQuery(searchUrl, "%s")
                }
                val appdata = data.getBundleExtra(SearchActivity.EXTRA_APP_DATA)!!
                val target = appdata.getInt(EXTRA_DATA_TARGET, -1)
                val tab = tabManagerIn.get(target)
                if (tab == null) {
                    openInNewTab(url, TabType.DEFAULT)
                } else {
                    when (data.getIntExtra(SearchActivity.EXTRA_OPEN_NEW_TAB, 0)) {
                        SearchActivity.TAB_TYPE_CURRENT -> loadUrl(tab, url)
                        SearchActivity.TAB_TYPE_NEW_TAB -> openInNewTab(url, TabType.DEFAULT)
                        SearchActivity.TAB_TYPE_NEW_RIGHT_TAB -> openInRightNewTab(url, TabType.WINDOW)
                    }
                }
            }
            BrowserController.REQUEST_BOOKMARK, BrowserController.REQUEST_HISTORY -> {
                if (resultCode != RESULT_OK || data == null) return
                val openable = IntentCompat.getParcelableExtra(data, INTENT_EXTRA_OPENABLE, BrowserOpenable::class.java)
                    ?: return
                openable.forEach { loadUrl(it, openable.target) }
            }
            BrowserController.REQUEST_SETTING -> {
                AppData.init(applicationContext, moshi, abpDatabase)
                onPreferenceReset()
            }
            BrowserController.REQUEST_SPEED_DIAL -> SpeedDialPageHandler.reloadPages(this)
            BrowserController.REQUEST_USERAGENT -> {
                if (resultCode != RESULT_OK || data == null) return
                val ua = data.getStringExtra(Intent.EXTRA_TEXT)
                val tab = tabManagerIn.currentTabData
                tab.mWebView.webSettings.userAgentString = getRealUserAgent(ua, AppPrefs.fake_chrome.get())
                tab.mWebView.reload()
            }
            BrowserController.REQUEST_DEFAULT_USERAGENT -> {
                if (resultCode != RESULT_OK || data == null) return
                val ua = data.getStringExtra(Intent.EXTRA_TEXT)
                AppPrefs.user_agent.set(ua)
                val browserUA = getRealUserAgent(ua, AppPrefs.fake_chrome.get())
                AppPrefs.commit(this, AppPrefs.user_agent)
                for (tabData in tabManagerIn.loadedData) {
                    tabData.mWebView.webSettings.userAgentString = browserUA
                    tabData.mWebView.reload()
                }
            }
            BrowserController.REQUEST_USERJS_SETTING -> webClient.reloadUserScript()
            BrowserController.REQUEST_WEB_ENCODE_SETTING -> {
                if (resultCode != RESULT_OK || data == null) return
                val encoding = data.getStringExtra(Intent.EXTRA_TEXT) ?: return
                val tab = tabManagerIn.currentTabData
                tab.mWebView.webSettings.defaultTextEncodingName = encoding
                tab.mWebView.reload()
            }
            BrowserController.REQUEST_SHARE_IMAGE -> {
                if (resultCode != RESULT_OK || data == null) return
                var uri = data.data ?: return
                val mineType = data.getStringExtra(FastDownloadActivity.EXTRA_MINE_TYPE)

                if (uri.scheme == "file") {
                    val provider = (applicationContext as BrowserApplication).providerManager.downloadFileProvider
                    uri = provider.getUriFromPath(uri.path ?: "")
                }

                val open = Intent(Intent.ACTION_SEND)
                if (mineType != null)
                    open.type = mineType
                else
                    open.type = "image/*"

                open.addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT)
                open.putExtra(Intent.EXTRA_STREAM, uri)
                open.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                startActivity(Intent.createChooser(open, getText(R.string.share)))
            }
            BrowserController.REQUEST_ACTION_LIST -> {
                if (resultCode != RESULT_OK || data == null) return
                val action = IntentCompat.getParcelableExtra(data, ActionActivity.EXTRA_ACTION, Action::class.java)
                if (action == null) {
                    Logger.w(TAG, "Action is null")
                    return
                }
                if (isResumed)
                    actionController.run(action)
                else
                    delayAction = action
            }
            else -> super.onActivityResult(requestCode, resultCode, data)
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> if (AppPrefs.volume_default_playing.get() && (getSystemService(Context.AUDIO_SERVICE) as AudioManager).isMusicActive) {
                return super.onKeyDown(keyCode, event)

            } else if (webCustomViewHandler?.isCustomViewShowing != true) {
                if (userActionManager.onVolumeKey(true))
                    return true
            }
            KeyEvent.KEYCODE_VOLUME_DOWN -> if (AppPrefs.volume_default_playing.get() && (getSystemService(Context.AUDIO_SERVICE) as AudioManager).isMusicActive) {
                return super.onKeyDown(keyCode, event)

            } else if (webCustomViewHandler?.isCustomViewShowing != true) {
                if (userActionManager.onVolumeKey(false))
                    return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> if (webCustomViewHandler?.isCustomViewShowing != true) {
                if (userActionManager.isVolumeActionNotEmpty(true))
                    return true
            }
            KeyEvent.KEYCODE_VOLUME_DOWN -> if (webCustomViewHandler?.isCustomViewShowing != true) {
                if (userActionManager.isVolumeActionNotEmpty(false))
                    return true
            }
            KeyEvent.KEYCODE_CAMERA ->
                if (!event.isCanceled && userActionManager.onCameraKey()) {
                    return true
                }
            KeyEvent.KEYCODE_MENU -> if (!event.isCanceled) {
                if (menuWindow.isShowing) {
                    menuWindow.dismiss()
                } else {
                    menuWindow.show(findViewById(R.id.superFrameLayout), OpenOptionsMenuAction.getGravity(AppPrefs.menu_btn_list_mode.get()))
                }
                return true
            }
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onBackKeyPressed() {
        if (menuWindow.isShowing) {
            menuWindow.dismiss()
        } else if (webCustomViewHandler?.isCustomViewShowing == true) {
            hideCustomView()
        } else if (subGestureView != null) {
            binding.superFrameLayout.removeView(subGestureView)
            subGestureView = null
        } else if (mouseCursorView?.backFinish == true) {
            mouseCursorView!!.setView(null)
            binding.webFrameLayout.removeView(mouseCursorView)
            mouseCursorView = null
        } else if (tabListView != null) {
            tabListView!!.close()
        } else if (findOnPage != null && findOnPage!!.isVisible) {
            findOnPage!!.hide()
        } else if (webViewPageFastScroller != null) {
            webViewPageFastScroller!!.close()
        } else if (webViewAutoScrollManager != null) {
            webViewAutoScrollManager!!.stop()
        } else if (tabManagerIn.currentTabData?.mWebView?.canGoBack() == true) {
            tabManagerIn.currentTabData.mWebView.goBack()
            handler.postDelayed(takeCurrentTabScreen, 500)
            handler.postDelayed(paddingReset, 50)
        } else {
            userActionManager.onBackKey()
        }
    }

    override fun onBackKeyLongPressed() {
        userActionManager.onBackKeyLong()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_UP && event.keyCode == KeyEvent.KEYCODE_SEARCH && !event.isCanceled) {
            userActionManager.onSearchKey()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun adjustBrowserPadding(tab: MainTabData) {
        val mode = tab.mWebView.isInvertMode
        binding.toolbarPadding.setBlackColorMode(mode)
        binding.bottomAlwaysOverlayToolbarPadding.setBlackColorMode(mode)

        webViewBehavior.adjustWebView(tab, binding.topToolbar.height + binding.bottomOverlayLayout.height)
    }

    override fun onPageFinished() {
        binding.pullToRefresh.isRefreshing = false
    }

    private fun handleIntent(intent: Intent?): Boolean {
        if (intent == null) return false

        val action = intent.action
        setIntent(Intent())
        if (action == null) return false
        if (Constants.intent.ACTION_FINISH == action) {
            restartBrowser()
            return false
        }
        if (Constants.intent.ACTION_NEW_TAB == action) {
            tabListView?.close()
            openInNewTab(AppPrefs.home_page.get(), TabType.DEFAULT)
            return false
        }
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) {
            return false
        }
        if (Intent.ACTION_VIEW == action) {
            var url = intent.dataString
            val window = intent.getBooleanExtra(EXTRA_WINDOW_MODE, false)
            if (url.isNullOrEmpty())
                url = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!url.isNullOrEmpty())
                openInNewTab(url, if (window) TabType.WINDOW else TabType.INTENT, intent.getBooleanExtra(EXTRA_SHOULD_OPEN_IN_NEW_TAB, false))
            else {
                Logger.w(TAG, "ACTION_VIEW : url is null or empty.")
                return false
            }
        } else if (Constants.intent.ACTION_OPEN_DEFAULT == action) {
            val url = intent.dataString ?: return false
            openInNewTab(url, TabType.DEFAULT)
        } else {
            return false
        }
        tabListView?.close()
        return true
    }

    private fun restartBrowser() {
        browserState.isNeedLoad = true
        if (parent == null) {
            ActivityCompat.recreate(this)
        } else {
            val restart = Intent(this, BrowserActivity::class.java)
            finish()
            startActivity(restart)
        }
    }

    private fun initTheme() {
        ThemeData.createInstanceIfNeed(applicationContext, AppPrefs.theme_setting.get())?.let { themeData ->
            toolbar.onThemeChanged(themeData)
            userActionManager.onThemeChanged(themeData)
            toolbar.notifyChangeWebState()

            if (themeData.statusBarColor != 0) {
                window.run {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                        @Suppress("DEPRECATION")
                        clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS)
                    }
                    addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
                    uiController.statusBarColor = themeData.statusBarColor
                    uiController.isLightStatusBar = themeData.isLightStatusBar
                }
            }

            val navigationColorType = AppPrefs.navigationBarColorType.get()

            val navigationBarColor = when (navigationColorType) {
                0 -> {
                    if (themeData.toolbarBackgroundColor != 0) {
                        themeData.toolbarBackgroundColor
                    } else {
                        getResColor(R.color.deep_gray)
                    }
                }
                1 -> if (themeData.statusBarColor != 0) themeData.statusBarColor else Color.BLACK
                2 -> Color.BLACK
                else -> throw IllegalStateException("navigation color type is invalid")
            }

            uiController.navigationBarColor = navigationBarColor
            uiController.isLightNavigationBar = when (navigationColorType) {
                0 -> ThemeData.isColorLight(navigationBarColor)
                1 -> themeData.isLightStatusBar
                2 -> false
                else -> throw IllegalStateException("navigation color type is invalid")
            }

            if (themeData.scrollbarAccentColor != 0) {
                binding.webViewFastScroller.handlePressedColor = themeData.scrollbarAccentColor
            } else if (themeData.tabAccentColor != 0) {
                binding.webViewFastScroller.handlePressedColor = themeData.tabAccentColor
            }
        }

        uiController.updateConfigure()
    }

    private fun onPreferenceReset() {
        toolbar.onPreferenceReset()
        tabManagerIn.onPreferenceReset()
        userActionManager.onPreferenceReset()

        initTheme()

        binding.superFrameLayout.setWhiteBackgroundMode(AppPrefs.whiteBackground.get())

        menuWindow = MenuWindow(this, MenuActionManager.getInstance(applicationContext).browser_activity.list, actionController, iconManager)

        webClient.onPreferenceReset()
        // 操作で切り替えた項目は、設定の画面から戻っても続ける（#107・#164）。設定の値を変えたときだけ、それを当てる。
        isEnableQuickControl = quickControlSetting.resolve(AppPrefs.qc_enable.get(), isEnableQuickControl)
        requestedOrientation = orientationSetting.resolve(AppPrefs.oritentation.get(), requestedOrientation)
        isFullscreenMode = fullscreenSetting.resolve(AppPrefs.fullscreen.get(), isFullscreenMode)
        // 有効のままのときも、割り当てた操作や感度などの設定を読み直すために当てる。
        isEnableMultiFingerGesture = multiFingerSetting.resolve(AppPrefs.multi_finger_gesture.get(), isEnableMultiFingerGesture)
        isEnableGesture = webGestureSetting.resolve(AppPrefs.gesture_enable_web.get(), isEnableGesture)

        if (AppPrefs.keep_screen_on.get())
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val touchScrollbar = AppPrefs.touch_scrollbar.get()
        if (touchScrollbar >= 0) {
            binding.webViewFastScroller.setScrollEnabled(true)
            binding.webViewFastScroller.isShowLeft = touchScrollbar == 1
        } else {
            binding.webViewFastScroller.setScrollEnabled(false)
        }

        ErrorReport.setDetailedLog(AppPrefs.detailed_log.get())
    }

    override fun getTabOrNull(target: Int): MainTabData? = tabManagerIn[target]

    override fun getTabOrNull(target: CustomWebView): MainTabData? = tabManagerIn[target]

    override fun indexOf(id: Long): Int = tabManagerIn.indexOf(id)

    override fun setCurrentTab(target: Int) {
        val oldTab = tabManagerIn.currentTabData
        val newTab = tabManagerIn[target]

        tabManagerIn.setCurrentTab(target, oldTab, newTab)
        tabManagerIn.saveData()

        webViewFindDialog?.run {
            if (isVisible)
                hide()
        }

        webViewPageFastScroller?.close()
        webViewAutoScrollManager?.stop()

        oldTab?.run {
            mWebView.setOnMyCreateContextMenuListener(null)
            mWebView.setWebViewTouchDetector(null)
            mWebView.scrollableChangeListener = null
            binding.webFrameLayout.removeView(mWebView.view)
            webViewBehavior.setWebView(null)
            binding.webViewFastScroller.detachWebView()
        }

        newTab.mWebView.let {
            it.resumeTimers()
            it.onResume()
            (it.view.parent as? ViewGroup)?.removeView(it.view)
            binding.webFrameLayout.addView(it.view, 0)
            webViewBehavior.setWebView(it)
            binding.webViewFastScroller.attachWebView(it)

            it.setOnMyCreateContextMenuListener(userActionManager.onCreateContextMenuListener)
            //TODO Rewrite
            it.setMyOnScrollChangedListener(scrollChangedListener)
            it.scrollableChangeListener = scrollableChangeListener
            userActionManager.setGestureDetector(it)
        }
        CookieManager.getInstance().setAcceptCookie(newTab.isEnableCookie)

        if (oldTab == null || oldTab.mWebView.isScrollable != newTab.mWebView.isScrollable) {
            adjustBrowserPadding(newTab)
        }
    }

    private fun addTab(index: Int, tab: MainTabData) {
        tabManager.addTab(index, tab)
    }

    override fun removeTab(target: Int, error: Boolean, destroy: Boolean): Boolean {
        if (tabManagerIn.size() <= 1) { // Last tab
            return false
        }

        val oldData = tabManagerIn[target]

        if (oldData.isPinning) {
            if (error) Toast.makeText(applicationContext, R.string.pinned_tab_warning, Toast.LENGTH_SHORT).show()
            return true
        }

        if (tabManagerIn.currentTabData == oldData) {
            setCurrentTab(getNewTabNo(target, oldData))
        }

        val oldWeb = oldData.mWebView
        oldWeb.onPause()

        if (AppPrefs.save_closed_tab.get()) {
            val outState = Bundle()
            oldWeb.saveState(outState)
            outState.putInt(TAB_TYPE, oldData.tabType)
            // プライベートモードで閉じたタブは、ファイルに残さない。
            val stateUrl = oldData.url.orEmpty()
            // プライベートモード・プライベートタブで閉じたタブは、ファイルに残さない。
            val persist = !isPrivateMode && !oldWeb.isPrivate && stateUrl.isNotEmpty()
            closedTabs.push(ClosedTabs.Entry(outState, stateUrl, oldData.title.orEmpty(), oldData.tabType, persist))
        }

        oldWeb.setEmbeddedTitleBarMethod(null)

        val closedUrl = oldData.url
        tabManagerIn.remove(target)
        toolbar.notifyChangeWebState()
        // 自動消去を選んだサイトで、同じサイトの通常のタブがほかになければデータを消す。
        // URL は保存済みのタブの情報から読む。tabManagerIn[it] は読み込んでいないタブの WebView を作り直し、
        // キャッシュの上限を超えると表示中のタブの WebView まで破棄して、画面が固まる（#31）。
        // プライベートタブは Cookie・データが別なので、同じサイトがあっても判定に含めない。
        if (!oldWeb.isPrivate) {
            val remainingUrls = (0 until tabManagerIn.size())
                .map { tabManagerIn.getIndexData(it) }
                .filterNot { it.isPrivateTab }
                .map { it.url }
            SiteData.onTabClosed(applicationContext, closedUrl, remainingUrls)
        }

        if (destroy)
            oldWeb.destroy()
        // 最後のプライベートタブを閉じたら、プライベートタブの Cookie・サイトのデータを消す。
        if (oldWeb.isPrivate && (0 until tabManagerIn.size()).none { tabManagerIn.getIndexData(it).isPrivateTab }) {
            deletePrivateDataWhenReleased(0)
        }
        return true
    }

    /**
     * WebView の破棄は少し遅れて終わるため、プロファイルが使用中のうちは時間をおいてやり直す。
     * 途中でプライベートタブを開き直したらやめる。消せなかった分は、次の起動時に消える。
     */
    private fun deletePrivateDataWhenReleased(attempt: Int) {
        val delays = longArrayOf(500, 2000, 5000, 15000)
        if (attempt >= delays.size) return
        binding.root.postDelayed({
            if (isActivityDestroyed) return@postDelayed
            if ((0 until tabManagerIn.size()).any { tabManagerIn.getIndexData(it).isPrivateTab }) return@postDelayed
            if (!PrivateBrowsing.deleteData()) deletePrivateDataWhenReleased(attempt + 1)
        }, delays[attempt])
    }

    private fun getNewTabNo(no: Int, oldData: MainTabData): Int {
        if (AppPrefs.move_to_parent.get() && oldData.tabType == TabType.WINDOW && oldData.parent != 0L) {
            val newNo = tabManagerIn.searchParentTabNo(oldData.parent)
            if (newNo >= 0) {
                return newNo
            }
        }
        return if (AppPrefs.move_to_left_tab.get()) {
            if (no == 0) 1 else no - 1
        } else {
            if (no == tabManagerIn.lastTabNo) no - 1 else no + 1
        }
    }

    override fun swapTab(i: Int, j: Int) {
        tabManagerIn.swap(i, j)
    }

    override fun loadUrl(url: String, target: Int) {
        loadUrl(tabManagerIn.currentTabData, url, target, TabType.WINDOW)
    }

    override fun loadUrl(tab: MainTabData, url: String, shouldOpenInNewTab: Boolean) {
        webClient.loadUrl(tab, url, shouldOpenInNewTab)
    }

    override fun loadUrl(tab: MainTabData, url: String, target: Int, type: Int) {
        webClient.loadUrl(tab, url, target, type)
    }

    override fun onAdBlockListUpdate() {
        webClient.updateAdBlockList()
    }

    override fun showTabList(action: TabListSingleAction) {
        if (tabListView != null) return

        tabListView = TabListLayout(this, action.mode, action.isLeftButton, action.lastTabMode).apply {
            setTabManager(tabManagerIn)
            setCallback(object : TabListLayout.Callback {
                override fun requestTabListClose() {
                    binding.superFrameLayout.removeView(tabListView)
                    tabListView = null
                }

                override fun requestShowTabHistory(no: Int) {
                    showTabHistory(no)
                }

                override fun requestAddTab(index: Int, data: MainTabData) {
                    addTab(index, data)
                }

                override fun requestSelectTab(no: Int) {
                    setCurrentTab(no)
                    toolbar.scrollTabTo(no)
                }

                override fun requestAddTab() {
                    openInNewTab(AppPrefs.home_page.get(), TabType.DEFAULT)
                }

                override fun requestMoveTab(positionFrom: Int, positionTo: Int) {
                    moveTab(positionFrom, positionTo)
                }

                override fun requestRemoveTab(no: Int, destroy: Boolean) {
                    removeTab(no, false, destroy)
                }

                override fun requestCloseAllTab() {
                    openInNewTab(AppPrefs.home_page.get(), TabType.DEFAULT)
                    for (i in tabManagerIn.lastTabNo - 1 downTo 0) {
                        removeTab(i, false)
                    }
                }

                override fun requestFinish(alert: Boolean) {
                    if (alert) {
                        finishAlert(-1)
                    } else {
                        finishQuick(-1)
                    }
                }
            })
        }
        binding.superFrameLayout.addView(tabListView, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    override fun showTabHistory(target: Int) {
        val tab = tabManagerIn[target]
        val historyList = tab.mWebView.copyMyBackForwardList()

        val adapter = object : ArrayAdapter<CustomWebHistoryItem>(applicationContext, 0, historyList) {
            override fun getView(position: Int, view: View?, parent: ViewGroup): View {
                val v = view ?: layoutInflater.inflate(R.layout.tab_history_list_item, parent, false)

                val item = getItem(position)
                if (item != null) {
                    (v.findViewById<View>(R.id.siteTitleText) as TextView).text = item.title
                    (v.findViewById<View>(R.id.siteUrlText) as TextView).text = item.url
                    (v.findViewById<View>(R.id.siteIconImageView) as ImageView).setImageBitmap(item.favicon)
                }
                return v
            }
        }

        val listView = ListView(this).also { it.adapter = adapter }

        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.tab_history)
            .setView(listView)
            .create()

        listView.setOnItemClickListener { _, _, position, _ ->
            val next = position - historyList.current
            if (tab.mWebView.canGoBackOrForward(next)) {
                if (tab.isNavLock) {
                    val item = historyList.getBackOrForward(next)
                    if (item != null)
                        performNewTabLink(BrowserManager.LOAD_URL_TAB_NEW_RIGHT, tab, item.url, TabType.DEFAULT)
                    else
                        tab.mWebView.goBackOrForward(next)
                } else {
                    tab.mWebView.goBackOrForward(next)
                }
                handler.postDelayed(paddingReset, 50)
            }
            dialog.dismiss()
        }

        dialog.show()
    }

    override fun restoreTab() {
        val closed = closedTabs.poll()
        if (closed == null) {
            if (AppPrefs.save_closed_tab.get())
                Toast.makeText(applicationContext, R.string.tab_restored_failed, Toast.LENGTH_SHORT).show()
            else
                Toast.makeText(applicationContext, R.string.tab_restored_setting_error, Toast.LENGTH_LONG).show()
        } else {
            // 同じ起動中に閉じたタブは戻る・進むの履歴ごと、アプリの終了をまたいだタブは URL から開き直す。
            val state = closed.state
            if (state != null) openInNewTab(state) else openInNewTab(closed.url, closed.tabType, false)
            Toast.makeText(applicationContext, R.string.tab_restored_succeed, Toast.LENGTH_SHORT).show()
        }
    }

    override fun showSearchBox(query: String, target: Int, openTabType: Int, reverse: Boolean) {
        showSearchBox(query, target, openTabType, reverse, startQrScan = false)
    }

    override fun showQrScanner(target: Int) {
        showSearchBox("", target, SearchActivity.TAB_TYPE_CURRENT, reverse = false, startQrScan = true)
    }

    private fun showSearchBox(query: String, target: Int, openTabType: Int, reverse: Boolean, startQrScan: Boolean) {
        val data = Bundle().apply {
            putInt(EXTRA_DATA_TARGET, target)
        }

        val intent = Intent(applicationContext, SearchActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(SearchActivity.EXTRA_QUERY, query)
            putExtra(Constants.intent.EXTRA_MODE_FULLSCREEN, isFullscreenMode && DisplayUtils.isNeedFullScreenFlag())
            putExtra(SearchActivity.EXTRA_REVERSE, reverse)
            putExtra(SearchActivity.EXTRA_APP_DATA, data)
            putExtra(SearchActivity.EXTRA_OPEN_NEW_TAB, openTabType)
            putExtra(SearchActivity.EXTRA_START_QR_SCAN, startQrScan)
        }

        startActivity(intent, BrowserController.REQUEST_SEARCHBOX)
    }

    override fun showSubGesture() {
        val manager = GestureManager.getInstance(applicationContext, GestureManager.GESTURE_TYPE_SUB)

        subGestureView = GestureOverlayView(this).apply {
            isEventsInterceptionEnabled = true
            gestureStrokeType = GestureOverlayView.GESTURE_STROKE_TYPE_MULTIPLE
            gestureStrokeWidth = 8.0f
            setBackgroundColor(0x70000000)
            addOnGesturePerformedListener { _, gesture ->
                manager.recognize(gesture)?.let {
                    actionController.run(it)
                    binding.superFrameLayout.removeView(subGestureView)
                    subGestureView = null
                }
            }
        }

        binding.superFrameLayout.addView(subGestureView, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    override fun showMenu(button: View?, action: OpenOptionsMenuAction) {
        if (button != null) {
            menuWindow.showAsDropDown(button)
        } else {
            menuWindow.show(binding.superFrameLayout, action.gravity)
        }
    }

    override fun showCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
        if (webCustomViewHandler == null) {
            webCustomViewHandler = WebCustomViewHandler(binding.fullscreenLayout)
        }
        webCustomViewHandler!!.showCustomView(this, view, AppPrefs.web_customview_oritentation.get(), callback)
        setFullscreenIfEnable()
    }

    override fun hideCustomView() {
        if (webCustomViewHandler?.isCustomViewShowing != true) return
        webCustomViewHandler?.hideCustomView(this)
        // ページの全画面の間に、ブラウザの全画面が切り替わっていることがあるので、今の状態を当て直す。
        setFullscreenIfEnable()
    }

    override fun requestAdjustWebView() {
        val data = tabManagerIn.currentTabData ?: return
        data.mWebView.computeVerticalScrollRangeMethod()
        adjustBrowserPadding(data)
    }

    override fun expandToolbar() {
        appBarLayout.setExpanded(true, false)
        bottomBarBehavior.setExpanded(true)
    }

    override fun getVideoLoadingProgressView(): View? {
        if (videoLoadingProgressView == null) {
            videoLoadingProgressView = View.inflate(this, R.layout.video_loading, null)
        }
        return videoLoadingProgressView
    }

    override fun finishAlert(clearTabNo: Int) {
        FinishAlertDialog(this)
            .setPositiveButton(android.R.string.ok)
            .setNegativeButton(android.R.string.cancel)
            .setNeutralButton(R.string.minimize)
            .setClearTabNo(clearTabNo)
            .show(supportFragmentManager)
    }

    override fun onFinishPositiveButtonClicked(clearTabNo: Int, newSetting: Int) {
        finishQuick(clearTabNo, newSetting)
    }

    override fun onFinishNeutralButtonClicked(clearTabNo: Int, newSetting: Int) {
        if (clearTabNo >= 0 && tabManagerIn.size() >= 2)
            removeTab(clearTabNo)
        moveTaskToBack(true)
    }

    override fun finishQuick(clearTabNo: Int, finish_clear: Int) {
        if (clearTabNo >= 0) {
            if (tabManagerIn.size() >= 2)
                removeTab(clearTabNo)
        }

        if (finish_clear and 0x01 != 0) {
            BrowserManager.clearCache(applicationContext)
        }
        if (finish_clear and 0x02 != 0) {
            CookieManager.getInstance().removeAllCookies(null)
        }
        if (finish_clear and 0x04 != 0) {
            BrowserManager.clearWebDatabase()
        }
        if (finish_clear and 0x08 != 0) {
            WebViewDatabase.getInstance(applicationContext).clearHttpAuthUsernamePassword()
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O && finish_clear and 0x10 != 0) {
            @Suppress("DEPRECATION")
            WebViewDatabase.getInstance(applicationContext).clearFormData()
        }
        if (finish_clear and 0x20 != 0) {
            val manager = BrowserHistoryManager.getInstance(this)
            manager.deleteAll()
            // 閉じたタブの記録も履歴として消す（#98）。
            closedTabs.clear()
        }
        if (finish_clear and 0x40 != 0) {
            contentResolver.delete((applicationContext as BrowserApplication).providerManager.suggestProvider.uriLocal, null, null)
        }
        if (finish_clear and 0x80 != 0) {
            BrowserManager.clearGeolocation()
        }
        if (finish_clear and 0x100 != 0) {
            faviconManager.clear()
        }

        handler.removeCallbacks(saveTabsRunnable)
        if (AppPrefs.save_last_tabs.get() && finish_clear and 0x1000 == 0) {
            tabManagerIn.saveData()
        } else if (AppPrefs.save_pinned_tabs.get()) {
            tabManagerIn.clearExceptPinnedTab()
            tabManagerIn.saveData()
        } else {
            tabManagerIn.clear()
        }

        browserState.isNeedLoad = true
        finish()
    }

    private fun addNewTab(@TabType type: Int): MainTabData {
        return addNewTab(webViewFactory.mode, type)
    }

    /**
     * [privateTab] が null なら、プライベートタブから開いたリンク・ポップアップ（TabType.WINDOW）をプライベートタブにする（#15）。
     */
    private fun addNewTab(@WebViewType cacheType: Int, @TabType type: Int, privateTab: Boolean? = null): MainTabData {
        val inherit = type == TabType.WINDOW && tabManagerIn.size() > 0 &&
            tabManagerIn.getIndexData(tabManagerIn.currentTabNo)?.isPrivateTab == true
        val web = makeWebView(cacheType, privateTab ?: inherit)
        // TODO: Restore this when Google fixes the bug where the WebView is blank after calling onPause followed by onResume.
        //        if (AppPrefs.pause_web_tab_change.get())
        //            web.onPause();
        val tab = tabManagerIn.add(web, type)
        if (ThemeData.isEnabled())
            tab.onMoveTabToBackground(resources, theme)

        toolbar.notifyChangeWebState()
        if (AppPrefs.toolbar_auto_open.get()) expandToolbar()
        return tab
    }

    private fun moveTab(a: Int, b: Int): Boolean {
        if (a == b) return false
        tabManagerIn.move(a, b)
        return true
    }

    override fun makeWebView(@WebViewType cacheType: Int, privateTab: Boolean): CustomWebView {
        val usePrivate = privateTab && PrivateBrowsing.isSupported()
        val web = webViewFactory.create(if (usePrivate) PrivateBrowsing.PrivateContext(this) else this, cacheType)
        web.view.id = View.generateViewId()
        web.webView.isFocusableInTouchMode = true
        web.webView.isFocusable = true
        web.webView.setBackgroundColor(0)
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            web.webView.isDrawingCacheEnabled = false
            web.webView.setWillNotCacheDrawing(true)
        }
        webClient.initWebSetting(web)
        val enableCookie = if (AppPrefs.private_mode.get())
            AppPrefs.accept_cookie.get() && AppPrefs.accept_cookie_private.get()
        else
            AppPrefs.accept_cookie.get()
        if (web.isPrivate) {
            // プライベートタブは、通常のタブと別の Cookie の保存先（プロファイル）を使う。
            val cookies = PrivateBrowsing.cookieManager() ?: CookieManager.getInstance()
            cookies.setAcceptCookie(AppPrefs.accept_cookie.get() && AppPrefs.accept_cookie_private.get())
            web.setAcceptThirdPartyCookies(cookies, AppPrefs.accept_cookie.get() && AppPrefs.accept_third_cookie.get())
        } else {
            web.setAcceptThirdPartyCookies(CookieManager.getInstance(), enableCookie && AppPrefs.accept_third_cookie.get())
        }
        return web
    }

    override fun openInCurrentTab(url: String) {
        loadUrl(tabManagerIn.currentTabData, url, BrowserManager.LOAD_URL_TAB_CURRENT_FORCE)
    }

    private fun openInNewTab(webTransport: WebView.WebViewTransport) {
        webTransport.webView = openNewTab(TabType.WINDOW).mWebView.webView
    }

    override fun openInNewTab(tab: MainTabData) {
        val bundle = Bundle()
        tab.mWebView.saveState(bundle)
        openNewTab(webViewFactory.getMode(bundle), bundle.getInt(TAB_TYPE, tab.tabType), tab.mWebView.isPrivate).run {
            mWebView.restoreState(bundle)
            mWebView.identityId = id
            url = tab.url
            title = tab.title
            parent = tab.parent
        }
    }

    override fun openInNewTab(url: String, type: Int, shouldOpenInNewTab: Boolean) {
        loadUrl(openNewTab(type), url, shouldOpenInNewTab)
    }

    override fun openInNewPrivateTab(url: String) {
        if (!PrivateBrowsing.isSupported()) {
            Toast.makeText(applicationContext, R.string.private_tab_unsupported, Toast.LENGTH_LONG).show()
            return
        }
        loadUrl(openNewTab(webViewFactory.mode, TabType.DEFAULT, true), url, false)
    }

    private fun openInNewTab(state: Bundle) {
        openNewTab(webViewFactory.getMode(state), state.getInt(TAB_TYPE, 0)).mWebView.restoreState(state)
    }

    private fun openNewTab(@TabType type: Int): MainTabData {
        return openNewTab(webViewFactory.mode, type)
    }

    private fun openNewTab(@WebViewType cacheType: Int, @TabType type: Int, privateTab: Boolean? = null): MainTabData {
        val tab = addNewTab(cacheType, type, privateTab)
        setCurrentTab(tabManagerIn.lastTabNo)
        toolbar.scrollTabRight()
        return tab
    }

    override fun openInBackground(url: String, type: Int) {
        val tab = addNewTab(type)
        tab.setUpBgTab()
        loadUrl(tab, url)
    }

    private fun openInBackground(webTransport: WebView.WebViewTransport) {
        val data = addNewTab(TabType.WINDOW)
        data.setUpBgTab()
        webTransport.webView = data.mWebView.webView
    }

    private fun openRightNewTab(@TabType type: Int): MainTabData {
        val tab = addNewTab(type)
        val from = tabManagerIn.lastTabNo
        val to = tabManagerIn.currentTabNo + 1
        setCurrentTab(from)
        if (!moveTab(from, to))
            toolbar.scrollTabRight()
        return tab
    }

    override fun openInRightNewTab(url: String, type: Int) {
        loadUrl(openRightNewTab(type), url)
    }

    private fun openInRightNewTab(webTransport: WebView.WebViewTransport) {
        val webView = openRightNewTab(TabType.WINDOW).mWebView.webView
        webTransport.webView = webView
    }

    private fun openRightBgTab(@TabType type: Int): MainTabData {
        val tab = addNewTab(type)
        val from = tabManagerIn.lastTabNo
        val to = tabManagerIn.currentTabNo + 1
        moveTab(from, to)
        tab.setUpBgTab()
        return tab
    }

    override fun openInRightBgTab(url: String, type: Int) {
        loadUrl(openRightBgTab(type), url)
    }

    private fun openInRightBgTab(webTransport: WebView.WebViewTransport) {
        webTransport.webView = openRightBgTab(TabType.WINDOW).mWebView.webView
    }

    override fun checkNewTabLink(perform: Int, transport: WebView.WebViewTransport): Boolean {
        when (perform) {
            BrowserManager.LOAD_URL_TAB_NEW -> {
                openInNewTab(transport)
                return true
            }
            BrowserManager.LOAD_URL_TAB_BG -> {
                openInBackground(transport)
                return true
            }
            BrowserManager.LOAD_URL_TAB_NEW_RIGHT -> {
                openInRightNewTab(transport)
                return true
            }
            BrowserManager.LOAD_URL_TAB_BG_RIGHT -> {
                openInRightBgTab(transport)
                return true
            }
            else -> throw IllegalArgumentException("Unknown perform:$perform")
        }
    }

    override fun performNewTabLink(perform: Int, tab: MainTabData, url: String, type: Int): Boolean {
        when (perform) {
            BrowserManager.LOAD_URL_TAB_CURRENT -> {
                loadUrl(tab, url)
                return true
            }
            BrowserManager.LOAD_URL_TAB_NEW -> {
                openInNewTab(url, type)
                return true
            }
            BrowserManager.LOAD_URL_TAB_BG -> {
                openInBackground(url, type)
                return true
            }
            BrowserManager.LOAD_URL_TAB_NEW_RIGHT -> {
                openInRightNewTab(url, type)
                return true
            }
            BrowserManager.LOAD_URL_TAB_BG_RIGHT -> {
                openInRightBgTab(url, type)
                return true
            }
            else -> throw IllegalArgumentException("Unknown perform:$perform")
        }
    }

    override fun addBookmark(tab: MainTabData) {
        showAddBookmarkDialog(this, supportFragmentManager, tab.title,
            tab.url ?: tab.mWebView.url ?: "")
    }

    override fun savePage(tab: MainTabData) {
        readItLater(this, contentResolver, tab.originalUrl, tab.mWebView)
    }

    override fun onSaveWebViewToFile(root: DocumentFile, file: DownloadFile, webViewNo: Int) {
        tabManagerIn[webViewNo].mWebView.saveArchive(downloadsDao, root, file)
    }

    override fun startActivity(intent: Intent, @RequestCause cause: Int) {
        startActivityForResult(intent, cause)
    }

    override fun startActivity(intent: Intent, options: Bundle?) {
        // 文字の選択メニューの「検索」「他のアプリで検索」（#54）
        if (selectionWebSearch.intercept(intent)) return
        super.startActivity(intent, options)
    }

    override fun onActionModeStarted(mode: android.view.ActionMode) {
        super.onActionModeStarted(mode)
        selectionWebSearch.onActionModeStarted(mode)
    }

    override fun showActionName(text: String?) {
        if (text != null) {
            binding.actionNameTextView.also {
                it.visibility = View.VISIBLE
                it.text = text
            }
        }
    }

    override fun hideActionName() {
        binding.actionNameTextView.visibility = View.GONE
    }

    override val resourcesByInfo: Resources
        get() = resources

    override val themeByInfo: Resources.Theme
        get() = theme

    override val applicationContextInfo: Context
        get() = applicationContext

    override var isImeShown: Boolean = false

    override val tabManager: TabManager
        get() = tabManagerIn

    override val appBarLayout: AppBarLayout
        get() = binding.appbar

    override val superFrameLayoutInfo: CoordinatorLayout
        get() = binding.superFrameLayout

    override val activity: AppCompatActivity
        get() = this

    override val toolbarManager: ToolbarManager
        get() = toolbar

    override val actionNameArray by lazy { ActionNameMap(resources) }

    override var requestedOrientationByCtrl: Int
        get() = requestedOrientation
        set(value) {
            requestedOrientation = value
        }

    override var defaultRenderingMode: Int
        get() = webClient.defaultRenderingMode
        set(value) {
            webClient.defaultRenderingMode = value
        }

    override fun applyRenderingMode(tab: MainTabData, mode: Int) {
        webClient.applyRenderingMode(tab.mWebView, mode)
    }

    override val pagePaddingHeight: Int
        get() = binding.run {
            topAlwaysToolbar.height + bottomAlwaysToolbar.height +
                (if (toolbarPadding.visibility == View.VISIBLE) toolbarPadding.height else 0)
        }

    override var isFullscreenMode: Boolean = false
        set(enable) {
            if (field == enable) return

            field = enable

            toolbar.onFullscreenChanged(enable)

            uiController.barState = getScreenState()
            uiController.updateConfigureIfNeed()
        }

    override var isPrivateMode: Boolean = false
        set(isPrivate) {
            if (isPrivate == field) return

            field = isPrivate
            val noPrivate = !isPrivate
            val enableCookie = if (isPrivate)
                AppPrefs.accept_cookie.get() && AppPrefs.accept_cookie_private.get()
            else
                AppPrefs.accept_cookie.get()

            webClient.isEnableHistory = noPrivate && AppPrefs.save_history.get()
            CookieManager.getInstance().setAcceptCookie(enableCookie)

            tabManagerIn.loadedData.forEach {
                val settings = it.mWebView.webSettings

                it.mWebView.setAcceptThirdPartyCookies(
                    CookieManager.getInstance(), enableCookie && AppPrefs.accept_third_cookie.get())

                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                    @Suppress("DEPRECATION")
                    settings.saveFormData = noPrivate && AppPrefs.save_formdata.get()
                }
                settings.databaseEnabled = noPrivate && AppPrefs.web_db.get()
                settings.domStorageEnabled = noPrivate && AppPrefs.web_dom_db.get()
                settings.geolocationEnabled = noPrivate && AppPrefs.web_geolocation.get()
                settings.appCacheEnabled = noPrivate && AppPrefs.web_app_cache.get()
                settings.setAppCachePath(appCacheFilePath)
            }

            toolbar.notifyChangeWebState()
        }

    override val isEnableFastPageScroller: Boolean
        get() = webViewPageFastScroller != null

    override fun showFastPageScroller(target: Int) {
        if (webViewPageFastScroller == null) {
            webViewPageFastScroller = WebViewPageFastScroller(this).apply {
                toolbar.bottomToolbarAlwaysLayout.addView(this)
                show(tabManagerIn.currentTabData.mWebView)
                setOnEndListener {
                    toolbar.bottomToolbarAlwaysLayout.removeView(webViewPageFastScroller)
                    webViewPageFastScroller = null
                    true
                }
            }
        }
    }

    override fun closeFastPageScroller() {
        webViewPageFastScroller?.close()
    }

    override val isEnableAutoScroll: Boolean
        get() = webViewAutoScrollManager != null

    override fun startAutoScroll(target: Int, action: AutoPageScrollAction) {
        if (webViewAutoScrollManager == null) {
            webViewAutoScrollManager = WebViewAutoScrollManager().apply {
                setOnStopListener { webViewAutoScrollManager = null }
                start(tabManagerIn.currentTabData.mWebView, action.scrollSpeed)
            }
        }
    }

    override fun stopAutoScroll() {
        webViewAutoScrollManager?.stop()
    }

    override val isEnableMousePointer: Boolean
        get() = mouseCursorView != null

    override fun showMousePointer(isBackFinish: Boolean) {
        if (mouseCursorView == null) {
            mouseCursorView = PointerView(this).apply {
                backFinish = isBackFinish
                setView(tabManagerIn.currentTabData.mWebView.view)
                binding.webFrameLayout.addView(this, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }
        }
    }

    override fun closeMousePointer() {
        mouseCursorView?.run {
            setView(null)
            binding.webFrameLayout.removeView(this)
            mouseCursorView = null
        }
    }

    private val webRtcHandler by lazy { WebRtcPermissionHandler(applicationContext, asyncPermissions) }

    override suspend fun requestPermissions(permissions: List<String>): Boolean {
        return webRtcHandler.requestPermissions(permissions)
    }

    override fun requestPagePermission(host: String, resources: Array<String>, onGrant: (Boolean) -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(R.string.permission_request)
            .setMessage(getRequestRtcList(host, resources))
            .setPositiveButton(R.string.allow) { _, _ -> onGrant(true) }
            .setNegativeButton(R.string.block) { _, _ -> onGrant(false) }
            .setOnCancelListener { onGrant(false) }
            .show()
    }

    private fun getRequestRtcList(host: String, resources: Array<String>): String {
        val builder = StringBuilder()
        resources.forEach {
            when (it) {
                PermissionRequest.RESOURCE_AUDIO_CAPTURE -> builder.append(getString(R.string.mic)).append('\n')
                PermissionRequest.RESOURCE_MIDI_SYSEX -> builder.append(getString(R.string.midi_device)).append('\n')
                PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID -> builder.append(getString(R.string.protected_media_id)).append('\n')
                PermissionRequest.RESOURCE_VIDEO_CAPTURE -> builder.append(getString(R.string.camera)).append('\n')
            }
        }
        return getString(R.string.permission_request_mes, host, builder.toString())
    }

    override val webRtcRequest: WebRtcRequest
        get() = this

    override var isEnableFindOnPage: Boolean
        get() = findOnPage?.isVisible == true
        set(enable) = setEnableFindOnPage(enable, true)

    override val isFindOnPageAutoClose: Boolean
        get() = findOnPage?.isAutoClose == true

    override fun setEnableFindOnPage(enable: Boolean, autoClose: Boolean) {
        if (enable == isEnableFindOnPage) return

        if (findOnPage == null) {
            findOnPage = WebViewFindDialogFactory.createInstance(this, toolbar.findOnPage)
        }

        if (enable) {
            findOnPage!!.show(tabManagerIn.currentTabData.mWebView, autoClose)
        } else {
            findOnPage!!.hide()
        }
    }

    override var isEnableFlick: Boolean
        get() = AppPrefs.flick_enable.get()
        set(value) {
            AppPrefs.flick_enable.set(value)
            AppPrefs.commit(applicationContext, AppPrefs.flick_enable)
        }

    override var isEnableUserScript: Boolean
        get() = webClient.isEnableUserScript
        set(value) {
            webClient.isEnableUserScript = value
        }

    override var isEnableQuickControl: Boolean
        get() = userActionManager.isPieEnabled
        set(value) {
            userActionManager.setPieEnable(value, binding.webFrameLayout)
        }

    override var isEnableMultiFingerGesture: Boolean
        get() = userActionManager.isEnableMultiFingerGesture
        set(value) {
            userActionManager.isEnableMultiFingerGesture = value
        }

    override var isEnableAdBlock: Boolean
        get() = webClient.isEnableAdBlock
        set(value) {
            webClient.isEnableAdBlock = value
        }

    override var isEnableGesture: Boolean
        get() = binding.webGestureOverlayView.isEnabled
        set(enable) {
            userActionManager.setEnableGesture(binding.webGestureOverlayView, enable)
        }

    override val printManager: PrintManager
        get() = getSystemService(Context.PRINT_SERVICE) as PrintManager

    override val okHttpClient: OkHttpClient
        get() = okHttp

    //** Workaround for M */
    override fun getAssets(): AssetManager {
        return resources.assets
    }

    private fun onNotifyEvent(id: String) {
        when (id) {
            BROADCAST_ACTION_UPDATE_AD_BLOCK_DATA -> webClient.updateAdBlockList()
            BROADCAST_ACTION_NOTIFY_CHANGE_WEB_STATE -> notifyChangeWebState()
        }
    }

    override suspend fun requestLocationPermission(): Boolean {
        // Android 12 以降の公式の求め方どおり、FINE と COARSE を一緒に求める（利用者が「正確」か「おおよそ」を選べる）。
        return handleLocationPermissionResult(
            asyncPermissions.request(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    private suspend fun handleLocationPermissionResult(result: PermissionResult): Boolean {
        // 利用者が「おおよその位置」を選んだ（COARSE だけ許可）場合も、許可として扱う。
        if (checkLocationPermission()) return true
        return when (result) {
            is PermissionResult.ShouldShowRationale -> {
                return handleLocationPermissionResult(result.proceed())
            }
            is PermissionResult.NeverAskAgain -> {
                openRequestPermissionSettings(getString(R.string.request_permission_location_setting))
                false
            }
            else -> false
        }
    }

    override suspend fun requestStoragePermission(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return true
        return handleStoragePermissionResult(
            asyncPermissions.request(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        )
    }

    private suspend fun handleStoragePermissionResult(result: PermissionResult): Boolean {
        return when (result) {
            is PermissionResult.Granted -> true
            is PermissionResult.ShouldShowRationale -> {
                return handleStoragePermissionResult(result.proceed())
            }
            is PermissionResult.NeverAskAgain -> {
                openRequestPermissionSettings(getString(R.string.request_permission_storage_setting))
                false
            }
            else -> false
        }
    }

    companion object {
        private const val TAG = "BrowserActivity"
        private const val TAB_TYPE = "tabType"
        private const val EXTRA_DATA_TARGET = "BrowserActivity.target"
        const val EXTRA_WINDOW_MODE = "window_mode"
        const val EXTRA_SHOULD_OPEN_IN_NEW_TAB = "shouldOpenInNewTab"

        private const val RELOAD_ICON_TIME_LIMIT = 2000L

        /** 前回の終わり方を、このプロセスで確かめ終えたか（#58）。 */
        private var lastExitChecked = false
    }

    /**
     * 「終了時にタブを保存」がオフで、前回は利用者が最近使ったアプリの画面からタスクを消して終えたなら、
     * メニューの「終了」と同じく、前回のタブを開かない（#58）。
     * メモリ不足などで OS に止められたときは、今までどおり開き直す。終わり方を区別できる Android 11 以上だけ。
     * プロセスの最初の起動でだけ確かめる（同じプロセスで画面を作り直したときに、古い記録で消さないため）。
     */
    private fun shouldDiscardLastTabs(): Boolean {
        if (lastExitChecked) return false
        lastExitChecked = true
        if (AppPrefs.save_last_tabs.get() || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val manager = getSystemService(ActivityManager::class.java) ?: return false
        val last = runCatching { manager.getHistoricalProcessExitReasons(packageName, 0, 10) }.getOrNull()
            ?.firstOrNull { it.processName == packageName } ?: return false
        return last.reason == ApplicationExitInfo.REASON_USER_REQUESTED
    }
}
