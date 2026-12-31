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

package io.github.ajichama.citrusbrowser.browser.view

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout

/**
 * ページの「引っ張って更新」。更新は、ページの表示（WebView）が余ったスクロールを渡してくる経路でだけ始める。
 *
 * もとの部品は、指が少し下へ動いただけで指の動きを横取りし、ページへの操作を取り消す。縦にはじいて次へ進む
 * ページを止めてしまうので、横取りはしない（#117）。1画面に収まるページからも、スクロールは渡ってくる（#220）。
 */
class PullToRefreshLayout(context: Context, attrs: AttributeSet?) : SwipeRefreshLayout(context, attrs) {
    /** 渡ってきたスクロールを、ツールバーにも伝えるか。1画面に収まるページでは、ツールバーを動かさない。 */
    var movesToolbar: () -> Boolean = { true }

    override fun startNestedScroll(axes: Int): Boolean = movesToolbar() && super.startNestedScroll(axes)

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        // 押したときの、更新の印の位置を戻す処理だけは通す。
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) super.onInterceptTouchEvent(ev)
        return false
    }
}
