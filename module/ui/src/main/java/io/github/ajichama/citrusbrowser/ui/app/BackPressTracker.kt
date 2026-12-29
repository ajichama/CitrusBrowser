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

package io.github.ajichama.citrusbrowser.ui.app

/**
 * 「戻る」を押してから離すまでを追い、離したときに1つ戻るかを決める。
 * 長押しの操作が動いたら戻らない。どの場合も、操作と「戻る」のどちらか1つだけが起きる。
 *
 * @param setTimer 長押しの時間を測り始める（true）か、やめる（false）。時間が来たら [onLongPress] を呼ぶ。
 */
internal class BackPressTracker(private val setTimer: (Boolean) -> Unit) {
    private var pressing = false
    private var longPressed = false

    /** 押し始め。Android 16 のキーでは、通知とキーの両方から続けて呼ばれる。 */
    fun press(hasLongPressAction: Boolean) {
        pressing = true
        longPressed = false
        setTimer(hasLongPressAction)
    }

    fun onLongPress() {
        longPressed = true
    }

    /** OS の戻る通知が決まった。ジェスチャーは押し始めを数えないので、長押しの後でなければ戻る。 */
    fun releaseByCallback(): Boolean {
        val goBack = !longPressed
        cancel()
        return goBack
    }

    /** キーを離した。押し始めがこの画面でなかったキーと、OS が取り消したキーでは戻らない。 */
    fun releaseByKey(canceled: Boolean): Boolean {
        val goBack = pressing && !longPressed && !canceled
        cancel()
        return goBack
    }

    fun cancel() {
        setTimer(false)
        pressing = false
        longPressed = false
    }
}
