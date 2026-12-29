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
 * 長押しの操作が動いた後、まだ離していないか。
 * 操作で画面が開いたり閉じたりすると、キーを離したことは次の画面に届く。次の画面がそれで戻らないように、画面をまたいで持つ。
 */
internal class HeldBackKey {
    var isHeld = false

    companion object {
        val shared = HeldBackKey()
    }
}

/**
 * 「戻る」を押してから離すまでを追い、離したときに1つ戻るかを決める。
 * 長押しの操作が動いたら戻らない。どの場合も、操作と「戻る」のどちらか1つだけが起きる。
 *
 * @param setTimer 長押しの時間を測り始める（true）か、やめる（false）。時間が来たら [onLongPress] を呼ぶ。
 */
internal class BackPressTracker(private val held: HeldBackKey, private val setTimer: (Boolean) -> Unit) {
    private var pressing = false
    private var longPressed = false

    /** 押し始め。Android 16 のキーでは、通知とキーの両方から続けて呼ばれる。 */
    fun press(hasLongPressAction: Boolean) {
        pressing = true
        longPressed = false
        held.isHeld = false
        setTimer(hasLongPressAction)
    }

    /** 端からのジェスチャーの始まり。長押しは測らない。 */
    fun gesture() {
        cancel()
        held.isHeld = false
    }

    fun onLongPress() {
        longPressed = true
        held.isHeld = true
    }

    /** OS の戻る通知が決まった。ジェスチャーは押し始めを数えないので、長押しの後（前の画面での長押しを含む）でなければ戻る。 */
    fun releaseByCallback(): Boolean {
        val goBack = !longPressed && !held.isHeld
        cancel()
        held.isHeld = false
        return goBack
    }

    /** キーを離した。押し始めがこの画面でなかったキーと、OS が取り消したキーでは戻らない。 */
    fun releaseByKey(canceled: Boolean): Boolean {
        val goBack = pressing && !longPressed && !canceled
        cancel()
        // 長押しで画面が切り替わると、前の画面に取り消しが届く。まだ離していないので、印を残す。
        if (!canceled) held.isHeld = false
        return goBack
    }

    fun cancel() {
        setTimer(false)
        pressing = false
        longPressed = false
    }
}
