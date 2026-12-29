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

package io.github.ajichama.citrusbrowser.browser.behavior

import android.content.Context
import android.util.AttributeSet
import android.view.View
import androidx.coordinatorlayout.widget.CoordinatorLayout
import com.google.android.material.appbar.AppBarLayout
import io.github.ajichama.citrusbrowser.browser.R

/**
 * 上のツールバーの動き。「Webバー」は、ページの一番上まで戻ったときだけ現れるようにする（#154）。
 *
 * ページの表示は、途中でも、指で戻した量をすべて「余り」として渡してくる。そのまま受け取ると、
 * 「Webバー」がページの途中で現れるので、一番上に着くまでは受け取らない。
 * 途中で戻す「上部」のバーは、余りになる前（onNestedPreScroll）に動くので、影響しない。
 */
class TopBarBehavior(context: Context, attrs: AttributeSet) : AppBarLayout.Behavior(context, attrs) {

    override fun onNestedScroll(
        coordinatorLayout: CoordinatorLayout, child: AppBarLayout, target: View,
        dxConsumed: Int, dyConsumed: Int, dxUnconsumed: Int, dyUnconsumed: Int, type: Int, consumed: IntArray
    ) {
        if (dyUnconsumed < 0 && child.findViewById<View>(R.id.webToolbar).height > 0 && !isPageAtTop(coordinatorLayout)) return
        super.onNestedScroll(coordinatorLayout, child, target, dxConsumed, dyConsumed, dxUnconsumed, dyUnconsumed, type, consumed)
    }

    // target は、間にある「引っ張って更新」の部品になるので、ページの位置は表示中のタブから読む。
    private fun isPageAtTop(parent: CoordinatorLayout): Boolean {
        val params = parent.findViewById<View>(R.id.webGestureOverlayView).layoutParams as CoordinatorLayout.LayoutParams
        return (params.behavior as WebViewBehavior).isPageAtTop
    }
}
