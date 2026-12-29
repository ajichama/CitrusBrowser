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

package io.github.ajichama.citrusbrowser.browser.behavior

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.LinearLayout
import com.google.android.material.appbar.AppBarLayout
import io.github.ajichama.citrusbrowser.browser.R


class BottomBarBehavior(context: Context, attrs: AttributeSet) : androidx.coordinatorlayout.widget.CoordinatorLayout.Behavior<LinearLayout>(context, attrs) {

    private var isInitialized = false
    private lateinit var webToolbar: View
    private lateinit var topToolbar: View
    private lateinit var bottomToolbar: View
    private lateinit var bottomBar: View

    override fun layoutDependsOn(parent: androidx.coordinatorlayout.widget.CoordinatorLayout, bottomBar: LinearLayout, dependency: View): Boolean {
        if (dependency is AppBarLayout) {
            this.bottomBar = bottomBar
            webToolbar = dependency.findViewById(R.id.webToolbar)
            topToolbar = dependency.findViewById(R.id.topToolbar)
            bottomToolbar = bottomBar.findViewById(R.id.bottomOverlayToolbar)
            isInitialized = true
            return true
        }
        return false
    }

    override fun onDependentViewChanged(parent: androidx.coordinatorlayout.widget.CoordinatorLayout, bottomBar: LinearLayout, dependency: View): Boolean {
        val bottomBarHeight = bottomToolbar.height

        if (topToolbar.height != 0) {
            // 「Webバー」は「上部」のバーより上にあり、先に隠れる。下のバーは「上部」のバーが隠れた分だけ動かす。
            val hidden = Math.max(0, -dependency.top - webToolbar.height)
            val height = hidden * bottomBarHeight / topToolbar.height

            bottomBar.translationY = Math.min(height, bottomBarHeight).toFloat()
        } else if (webToolbar.height != 0 && dependency.top == 0) {
            // 「上部」のバーが無いときは、指の動きで下のバーを動かす（BrowserToolbarManager.onWebViewScroll）。
            // 「先頭へ」のリンクやタブの切り替えで「Webバー」が現れるときは指が動かないので、ここで一緒に出す。
            bottomBar.translationY = 0f
        }
        // true を返すと、指のスクロールの後に上のバーが一度に動いたとき（タブの切り替えなど）の通知が、1回飛ばされる。
        // 上の計算は何度呼ばれても同じ結果になるので、飛ばさせない。
        return false
    }

    fun setExpanded(expanded: Boolean) {
        if (isInitialized && expanded) {
            bottomBar.translationY = 0f
        }
    }
}
