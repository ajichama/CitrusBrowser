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

package io.github.ajichama.citrusbrowser

import android.app.Activity
import android.app.AlertDialog
import android.content.DialogInterface
import android.content.Intent
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SwitchPreferenceCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.work.WorkInfo
import io.github.ajichama.citrusbrowser.adblock.repository.original.AdBlock
import io.github.ajichama.citrusbrowser.adblock.repository.original.AdBlockManager
import io.github.ajichama.citrusbrowser.adblock.ui.abp.AbpActivity
import io.github.ajichama.citrusbrowser.adblock.ui.abp.AbpEntityAdapter
import io.github.ajichama.citrusbrowser.adblock.ui.original.AdBlockActivity
import io.github.ajichama.citrusbrowser.adblock.ui.original.AdBlockFragment
import io.github.ajichama.citrusbrowser.adblock.ui.original.AdBlockMainFragment
import io.github.ajichama.citrusbrowser.legacy.action.SingleAction
import io.github.ajichama.citrusbrowser.legacy.browser.BrowserController
import io.github.ajichama.citrusbrowser.legacy.settings.activity.MainSettingsActivity
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import io.github.ajichama.citrusbrowser.adblock.R as AdBlockR

/**
 * 広告ブロックの設定の画面で変えたことが、ブラウザへ戻った後のページに効くことを確かめる（#23）。
 * 端末の中のサーバーの購読に、ページの画像（id="ad"）に当たる規則を入れ、その画像への要求がサーバーに届くかで、
 * 遮断されたかを見る。画面は利用者と同じく、設定の画面から開いて操作し、閉じてブラウザへ戻る。
 * - 除外ページの一覧: 足すと遮断されなくなり、項目を押して無効にすると、また遮断される。消すと一覧から消え、遮断されたまま。
 * - 広告ブロックの入切: 切ると遮断されなくなり、入れると、また遮断される。
 * - 購読の一覧: 購読を押して止めると遮断されなくなり、戻すと、また遮断される。
 * 広告ブロックの入切の保存の値と、除外ページの一覧は、最後に元へ戻す。
 */
@RunWith(AndroidJUnit4::class)
class AdBlockScreenTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext
    private val lifecycle = ActivityLifecycleMonitorRegistry.getInstance()

    @Test(timeout = 300_000)
    fun denyListFromActionBlocksTheImageOnReturn() = withImagePage(blockedBySubscription = false) { fixture, server, id ->
        checkListAction(fixture, server, id, SingleAction.OPEN_BLACK_LIST, AdBlockManager.TYPE_DENY_TABLE,
            server.adImageName, requestedAfterAdd = false)
    }

    /**
     * 初めから許可リストに入っている項目（解析の通信・URL に .css を含む通信など）は無効にしてあり、
     * 購読の規則が止める通信を通さない（効くのは利用者が足した・有効にした項目だけ）。画像の URL に2つの項目の文字を含める。
     */
    @Test(timeout = 300_000)
    fun shippedAllowItemsDoNotUnblockSubscriptionRules() {
        val allows = AdBlockManager.getProvider(app, AdBlockManager.TYPE_ALLOW_TABLE).allItems.map { it.match }
        assertTrue("初めから入っている許可の項目が一覧にありません（テストの前提）: $allows",
            allows.containsAll(listOf(".css", "google-analytics.com")))
        withImagePage(adImageTag = "-google-analytics.com.css", checkBefore = false) { fixture, server, id ->
            assertTrue("初めから入っている許可の項目が、購読の規則が止める画像を通しています",
                awaitImage(fixture, server, id, requested = false))
        }
    }

    @Test(timeout = 300_000)
    fun allowListFromActionAllowsTheImageOnReturn() = withImagePage { fixture, server, id ->
        checkListAction(fixture, server, id, SingleAction.OPEN_WHITE_LIST, AdBlockManager.TYPE_ALLOW_TABLE,
            server.adImageName, requestedAfterAdd = true)
    }

    @Test(timeout = 300_000)
    fun allowPageFromActionAllowsTheImageOnReturn() = withImagePage { fixture, server, id ->
        checkListAction(fixture, server, id, SingleAction.OPEN_WHITE_PATE_LIST, AdBlockManager.TYPE_ALLOW_PAGE_TABLE,
            server.pageUrl, requestedAfterAdd = true)
    }

    /** 操作から一覧へ足した後と、同じ操作からその項目を消した後の画像の通信を確かめる。 */
    private fun checkListAction(fixture: WebViewEngineNavigationFixture, server: LoopbackFilterServer, id: Long,
                                action: Int, table: Int, match: String, requestedAfterAdd: Boolean) {
        val list = AdBlockManager.getProvider(app, table)
        assertFalse("テスト用の項目が既にあります", list.allItems.any { it.match == match })
        fun editList(edit: (FragmentActivity) -> Unit) {
            fixture.run(id, SingleAction.makeInstance(action))
            val screen = awaitResumed(fixture, AdBlockActivity::class.java)
            edit(screen)
            fixture.ui { screen.finish() }
            fixture.await("ブラウザへ戻る", timeout = BACK_TO_BROWSER_TIMEOUT) { fixture.onActivity { lifecycle.getLifecycleStageOf(it) == Stage.RESUMED } }
        }
        try {
            editList { addOnList(fixture, it, match) }
            assertTrue("一覧へ足した項目が画像の通信に反映されません", awaitImage(fixture, server, id, requestedAfterAdd))
            editList { deleteOnList(fixture, it, match) }
            assertTrue("一覧から消した項目が画像の通信に効いたままです", awaitImage(fixture, server, id, !requestedAfterAdd))
        } finally {
            list.allItems.filter { it.match == match }.forEach { list.delete(it.id) }
        }
    }

    @Test(timeout = 300_000)
    fun allowPageListChangedOnScreenAppliesToThePage() = withImagePage { fixture, server, id ->
        val allowPages = AdBlockManager.getProvider(app, AdBlockManager.TYPE_ALLOW_PAGE_TABLE)
        // 除外ページの一覧を控えて、最後に戻す。
        val saved = allowPages.allItems.map { AdBlock(it.match).apply { isEnable = it.isEnable } }
        val allowPageScreen = Intent(app, AdBlockActivity::class.java).setAction(AdBlockActivity.ACTION_OPEN_WHITE_PAGE)
        try {
            fromSettings(fixture, allowPageScreen) { screen -> addOnList(fixture, screen, server.pageUrl) }
            assertTrue("除外ページに足して戻っても、画像が遮断されたままです", awaitImage(fixture, server, id, requested = true))

            fromSettings(fixture, allowPageScreen) { screen -> clickOnList(fixture, screen, server.pageUrl) }
            assertTrue("除外ページの項目を無効にして戻っても、画像が遮断されません", awaitImage(fixture, server, id, requested = false))

            fromSettings(fixture, allowPageScreen) { screen -> clickOnList(fixture, screen, server.pageUrl) }
            assertTrue("除外ページの項目を有効に戻しても、画像が遮断されたままです", awaitImage(fixture, server, id, requested = true))

            fromSettings(fixture, allowPageScreen) { screen -> deleteOnList(fixture, screen, server.pageUrl) }
            assertFalse("消した項目が除外ページの一覧に残っています", allowPages.allItems.any { it.match == server.pageUrl })
            assertTrue("除外ページの項目を消して戻った後に、画像が遮断されません", awaitImage(fixture, server, id, requested = false))
        } finally {
            allowPages.deleteAll()
            if (saved.isNotEmpty()) allowPages.addAll(saved)
        }
    }

    @Test(timeout = 300_000)
    fun adBlockSwitchOnScreenAppliesToThePage() = withImagePage { fixture, server, id ->
        for (enabled in listOf(false, true)) {
            fromSettings(fixture, Intent(app, AdBlockActivity::class.java)) { screen ->
                val main = awaitFragment(fixture, screen, AdBlockMainFragment::class.java)
                fixture.ui {
                    val switch = (main as PreferenceFragmentCompat).findPreference<SwitchPreferenceCompat>("ad_block")!!
                    assertEquals("広告ブロックのスイッチの状態が違います（テストの前提）", !enabled, switch.isChecked)
                    // 利用者がスイッチの行を押したときと同じ処理。
                    switch.performClick()
                    assertEquals("広告ブロックのスイッチが切り替わりません", enabled, switch.isChecked)
                }
            }
            assertTrue(if (enabled) "広告ブロックを入れて戻っても、画像が遮断されません" else "広告ブロックを切って戻っても、画像が遮断されたままです",
                awaitImage(fixture, server, id, requested = !enabled))
        }
    }

    @Test(timeout = 300_000)
    fun subscriptionToggledOnScreenAppliesToThePage() = withImagePage { fixture, server, id ->
        for (enabled in listOf(false, true)) {
            fromSettings(fixture, Intent(app, AbpActivity::class.java)) { screen ->
                var list: RecyclerView? = null
                var position = -1
                fixture.await("購読の一覧") {
                    fixture.ui {
                        list = screen.findViewById(AdBlockR.id.recyclerView)
                        position = (list?.adapter as? AbpEntityAdapter)?.items?.indexOfFirst { it.url == server.url } ?: -1
                    }
                    position >= 0
                }
                fixture.ui { list!!.scrollToPosition(position) }
                fixture.await("購読の行の表示") { fixture.ui { list!!.findViewHolderForAdapterPosition(position) != null } }
                // 利用者が購読の行を押したときと同じく、有効・無効を切り替える。
                fixture.ui { list!!.findViewHolderForAdapterPosition(position)!!.itemView.performClick() }
                fixture.await("購読の有効の印が変わる") {
                    fixture.ui { (list!!.adapter as AbpEntityAdapter).items.first { it.url == server.url }.enabled == enabled }
                }
            }
            assertTrue(if (enabled) "購読を戻しても、画像が遮断されません" else "購読を止めて戻っても、画像が遮断されたままです",
                awaitImage(fixture, server, id, requested = !enabled))
        }
    }

    /**
     * 広告ブロックを入れ、購読の規則に応じた画像の通信を確かめてから [test] を動かす。
     * 設定の画面から戻ると保存の値を読み直すので、広告ブロックの入切は保存の値も「入」にし、最後に元へ戻す。
     */
    private fun withImagePage(blockedBySubscription: Boolean = true, adImageTag: String = "", checkBefore: Boolean = true,
                              test: (WebViewEngineNavigationFixture, LoopbackFilterServer, Long) -> Unit) = runBlocking {
        val preferences = AppPrefs.getPreference(app)
        val hadAdBlock = preferences.contains("ad_block")
        val savedAdBlock = preferences.getBoolean("ad_block", false)
        val savedLive = AppPrefs.ad_block.get()
        assertTrue(preferences.edit().putBoolean("ad_block", true).commit())
        AppPrefs.ad_block.set(true)
        try {
            withHttpSubscription(extraRules = if (blockedBySubscription) "-ad.png\n" else "", adImage = true, adImageTag = adImageTag) { subscription ->
                assertEquals(WorkInfo.State.SUCCEEDED, subscription.awaitFinished(subscription.enqueueManual()).state)
                val server = subscription.server
                withEngineNavigationFixture { fixture ->
                    try {
                        fixture.reapplyPreferences()
                        fixture.onActivity { it.onAdBlockListUpdate() }
                        val id = fixture.newTab()
                        if (checkBefore) {
                            assertTrue("編集前の画像の通信が期待と違います", awaitImage(fixture, server, id, requested = !blockedBySubscription))
                        }
                        test(fixture, server, id)
                    } finally {
                        // 補助の後始末で「保存の値を変えていない」ことを確かめる前に、画面で変えた値を戻す。
                        assertTrue(preferences.edit().putBoolean("ad_block", true).commit())
                    }
                }
            }
        } finally {
            val editor = preferences.edit()
            if (hadAdBlock) editor.putBoolean("ad_block", savedAdBlock) else editor.remove("ad_block")
            assertTrue("広告ブロックの保存の値を戻せません", editor.commit())
            AppPrefs.ad_block.set(savedLive)
        }
    }

    /**
     * 設定の画面を開き、そこから [screen] の画面を開いて [action] で操作し、閉じて設定の画面からも戻る。
     * ブラウザは設定の画面から戻ったときに設定を当て直す（利用者が設定の画面から操作したときと同じ）。
     */
    private fun fromSettings(fixture: WebViewEngineNavigationFixture, screen: Intent, action: (FragmentActivity) -> Unit) {
        fixture.onActivity { it.startActivity(Intent(it, MainSettingsActivity::class.java), BrowserController.REQUEST_SETTING) }
        val settings = awaitResumed(fixture, MainSettingsActivity::class.java)
        fixture.ui { settings.startActivity(Intent(screen)) }
        val opened = awaitResumed(fixture, Class.forName(screen.component!!.className).asSubclass(FragmentActivity::class.java))
        action(opened)
        fixture.ui { opened.finish() }
        fixture.await("設定の画面へ戻る") { fixture.ui { lifecycle.getLifecycleStageOf(settings) == Stage.RESUMED } }
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        fixture.await("ブラウザへ戻る", timeout = BACK_TO_BROWSER_TIMEOUT) { fixture.onActivity { lifecycle.getLifecycleStageOf(it) == Stage.RESUMED } }
    }

    /** 一覧の右下のボタン → 入力 → OK で項目を足す。 */
    private fun addOnList(fixture: WebViewEngineNavigationFixture, screen: FragmentActivity, text: String) {
        val list = awaitFragment(fixture, screen, AdBlockFragment::class.java)
        fixture.ui { screen.findViewById<View>(AdBlockR.id.addByEditFab).performClick() }
        val dialog = awaitDialog(fixture, list, "add")
        fixture.ui {
            dialog.findViewById<EditText>(android.R.id.edit).setText(text)
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        }
        fixture.await("一覧に足される") { fixture.ui { rowOf(screen, text) != null } }
    }

    /** 一覧の項目を押す（有効・無効が切り替わる）。 */
    private fun clickOnList(fixture: WebViewEngineNavigationFixture, screen: FragmentActivity, text: String) {
        awaitFragment(fixture, screen, AdBlockFragment::class.java)
        fixture.await("一覧の項目") { fixture.ui { rowOf(screen, text) != null } }
        val before = fixture.ui { rowOf(screen, text)!!.findViewById<android.widget.CheckBox>(AdBlockR.id.checkBox).isChecked }
        fixture.ui { rowOf(screen, text)!!.performClick() }
        fixture.await("有効の印が変わる") {
            fixture.ui { rowOf(screen, text)?.findViewById<android.widget.CheckBox>(AdBlockR.id.checkBox)?.isChecked == !before }
        }
    }

    /** 一覧の項目を長押し → 「削除」 → OK で消す。 */
    private fun deleteOnList(fixture: WebViewEngineNavigationFixture, screen: FragmentActivity, text: String) {
        val list = awaitFragment(fixture, screen, AdBlockFragment::class.java)
        fixture.await("一覧の項目") { fixture.ui { rowOf(screen, text) != null } }
        fixture.ui { rowOf(screen, text)!!.performLongClick() }
        val menu = awaitDialog(fixture, list, "menu")
        // メニューの2番目が「削除」（AdBlockMenuDialog）。
        fixture.ui { menu.listView.performItemClick(null, 1, 1) }
        val confirm = awaitDialog(fixture, list, "delete")
        fixture.ui { confirm.getButton(DialogInterface.BUTTON_POSITIVE).performClick() }
        fixture.await("一覧から消える") { fixture.ui { rowOf(screen, text) == null } }
    }

    private fun rowOf(screen: FragmentActivity, text: String): View? {
        val list = screen.findViewById<RecyclerView>(AdBlockR.id.recyclerView) ?: return null
        return (0 until list.childCount).map(list::getChildAt).firstOrNull {
            it.findViewById<TextView>(AdBlockR.id.matchTextView)?.text?.toString() == text
        }
    }

    private fun <T : Fragment> awaitFragment(fixture: WebViewEngineNavigationFixture, screen: FragmentActivity, type: Class<T>): T {
        var found: T? = null
        fixture.await("${type.simpleName} の表示") {
            found = fixture.ui { screen.supportFragmentManager.fragments.filterIsInstance(type).firstOrNull { it.isResumed } }
            found != null
        }
        return found!!
    }

    private fun awaitDialog(fixture: WebViewEngineNavigationFixture, parent: Fragment, tag: String): AlertDialog {
        var dialog: AlertDialog? = null
        fixture.await("$tag の画面") {
            dialog = fixture.ui {
                parent.childFragmentManager.executePendingTransactions()
                (parent.childFragmentManager.findFragmentByTag(tag) as? DialogFragment)?.dialog as? AlertDialog
            }
            dialog?.isShowing == true
        }
        return dialog!!
    }

    private fun <T : Activity> awaitResumed(fixture: WebViewEngineNavigationFixture, type: Class<T>): T {
        var found: T? = null
        fixture.await("${type.simpleName} が前面") {
            found = fixture.ui { lifecycle.getActivitiesInStage(Stage.RESUMED).filterIsInstance(type).firstOrNull() }
            found != null
        }
        return found!!
    }

    /**
     * ページを読み込み、画像への要求がサーバーに届いたか（[requested]）が期待どおりになるまで、3回まで読み込み直す。
     * フィルタの読み直しは裏で進むので、戻った直後の1回目は前の結果になることがある。
     */
    private fun awaitImage(fixture: WebViewEngineNavigationFixture, server: LoopbackFilterServer, id: Long, requested: Boolean): Boolean {
        repeat(3) { if (loadAndRequestsImage(fixture, server, id) == requested) return true }
        return false
    }

    /** ページを読み込み、読み込みが終わってから少し待って、画像への要求がサーバーに届いたかを返す。 */
    private fun loadAndRequestsImage(fixture: WebViewEngineNavigationFixture, server: LoopbackFilterServer, id: Long): Boolean {
        val pages = server.pageRequests()
        val images = server.adImageRequests()
        fixture.onActivity { it.loadUrl(fixture.tab(id), server.pageUrl, false) }
        fixture.await("ページの読み込み", timeout = 30_000) {
            server.pageRequests() > pages && fixture.ui { !fixture.tab(id).isInPageLoad }
        }
        val end = SystemClock.elapsedRealtime() + 1_500
        while (SystemClock.elapsedRealtime() < end) {
            if (server.adImageRequests() > images) return true
            Thread.sleep(100)
        }
        return false
    }

    private companion object {
        /** 設定の画面を閉じてブラウザが前面に戻るまでの待ち。CI のエミュレーターでは既定の10秒を超えることがあった（#150・#153）。 */
        const val BACK_TO_BROWSER_TIMEOUT = 30_000L
    }
}
