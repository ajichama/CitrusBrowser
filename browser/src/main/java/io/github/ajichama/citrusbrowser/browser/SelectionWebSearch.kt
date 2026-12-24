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

import android.app.Activity
import android.app.SearchManager
import android.content.ComponentName
import android.content.Intent
import android.provider.Browser
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.webkit.WebView

/**
 * ページの文字を選んだときのメニューの「ウェブ検索」を、2つに分ける（#54）。
 *
 * - 「検索」: このアプリの新しいタブで、設定した検索エンジンで検索する。
 * - 「他のアプリで検索」: WebView のもとの項目。アプリの選択の画面から、このアプリ自身を除く。
 *
 * どちらも、WebView のもとの項目を代わりに押して、WebView が出すウェブ検索の依頼を
 * [intercept] で受け取る。選んだ文字は WebView が渡すので、iframe の中の選択にも効く。
 *
 * WebView がメニューを作り直すと、2つに分ける前の「ウェブ検索」に戻りうる。
 * それが押されたときは「検索」と同じくこのアプリで検索し、アプリの選択の画面は「他のアプリで検索」でだけ出す。
 */
class SelectionWebSearch(private val activity: Activity, private val searchInApp: (String) -> Unit) {

    private var otherAppsRequested = false

    /**
     * 選択メニューが出た直後に項目を整える。
     */
    fun onActionModeStarted(mode: ActionMode) {
        if (mode.type != ActionMode.TYPE_FLOATING) return
        arrange(mode, mode.menu)
        mode.invalidateContentRect()
    }

    private fun arrange(mode: ActionMode, menu: Menu) {
        if (menu.findItem(R.id.selection_search_in_app) != null) return
        val webSearch = findWebSearchItem(menu) ?: return
        val webSearchId = webSearch.itemId
        val groupId = webSearch.groupId
        val order = webSearch.order

        // もとの項目は、2つの項目から代わりに押せるよう、隠して残す。
        webSearch.isVisible = false
        menu.add(groupId, R.id.selection_search_in_app, order, R.string.selection_search_in_app)
            .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER)
            .setOnMenuItemClickListener {
                menu.performIdentifierAction(webSearchId, 0)
                mode.finish()
                true
            }
        menu.add(groupId, R.id.selection_search_other_apps, order, R.string.selection_search_other_apps)
            .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER)
            .setOnMenuItemClickListener {
                otherAppsRequested = true
                try {
                    menu.performIdentifierAction(webSearchId, 0)
                } finally {
                    otherAppsRequested = false
                }
                mode.finish()
                true
            }
    }

    /**
     * WebView が出したウェブ検索の依頼なら処理して true を返す。それ以外は false。
     */
    fun intercept(intent: Intent): Boolean {
        if (intent.action != Intent.ACTION_WEB_SEARCH) return false
        if (intent.getStringExtra(Browser.EXTRA_APPLICATION_ID) != activity.packageName) return false

        val query = intent.getStringExtra(SearchManager.QUERY)
        if (!otherAppsRequested) {
            if (!query.isNullOrEmpty()) searchInApp(query)
            return true
        }

        val chooser = Intent.createChooser(Intent(intent), activity.getText(R.string.selection_search_other_apps))
        chooser.putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(activity.packageName, HANDLE_INTENT_ACTIVITY)))
        activity.startActivity(chooser)
        return true
    }

    private fun findWebSearchItem(menu: Menu): MenuItem? {
        val webViewPackage = WebView.getCurrentWebViewPackage()?.packageName ?: return null
        val res = activity.resources

        val id = res.getIdentifier("select_action_menu_web_search", "id", webViewPackage)
        if (id != 0) menu.findItem(id)?.let { return it }

        val titleId = res.getIdentifier("actionbar_web_search", "string", webViewPackage)
        if (titleId == 0) return null
        val title = res.getString(titleId)
        for (i in 0 until menu.size()) {
            val item = menu.getItem(i)
            if (item.title?.toString() == title) return item
        }
        return null
    }

    private companion object {
        const val HANDLE_INTENT_ACTIVITY = "io.github.ajichama.citrusbrowser.HandleIntentActivity"
    }
}
