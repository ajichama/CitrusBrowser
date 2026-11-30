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
 * 「検索」は、WebView のもとの項目を代わりに押して、WebView が出すウェブ検索の依頼を
 * [intercept] で受け取る。選んだ文字は WebView が渡すので、iframe の中の選択にも効く。
 */
class SelectionWebSearch(private val activity: Activity, private val searchInApp: (String) -> Unit) {

    private var searchInAppRequested = false

    /**
     * 選択メニューが出た直後に項目を整える。選択の範囲を変えて WebView がメニューを作り直すと
     * 元の「ウェブ検索」に戻ることがあるが、その場合も [intercept] でこのアプリ自身を選択肢から除く。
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

        // 「検索」を先に並べるため、もとの項目を外して後ろに付け直す。押したときは同じ id で WebView が処理する。
        menu.removeItem(webSearchId)
        menu.add(groupId, R.id.selection_search_in_app, order, R.string.selection_search_in_app)
            .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER)
            .setOnMenuItemClickListener {
                searchInAppRequested = true
                try {
                    menu.performIdentifierAction(webSearchId, 0)
                } finally {
                    searchInAppRequested = false
                }
                mode.finish()
                true
            }
        menu.add(groupId, webSearchId, order, R.string.selection_search_other_apps)
            .setShowAsActionFlags(MenuItem.SHOW_AS_ACTION_NEVER)
    }

    /**
     * WebView が出したウェブ検索の依頼なら処理して true を返す。それ以外は false。
     */
    fun intercept(intent: Intent): Boolean {
        if (intent.action != Intent.ACTION_WEB_SEARCH) return false
        if (intent.getStringExtra(Browser.EXTRA_APPLICATION_ID) != activity.packageName) return false

        val query = intent.getStringExtra(SearchManager.QUERY)
        if (searchInAppRequested) {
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
