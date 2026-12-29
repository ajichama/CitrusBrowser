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

package io.github.ajichama.citrusbrowser.ui.app

import android.annotation.SuppressLint
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.ViewConfiguration
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedCallback

@SuppressLint("Registered")
open class LongPressFixActivity : ThemeActivity() {
    private val longPressTimeout = ViewConfiguration.getLongPressTimeout()
    private val handler = Handler(Looper.getMainLooper())

    private val longPress: Runnable = Runnable {
        backPress.onLongPress()
        onBackKeyLongPressed()
    }

    private val backPress: BackPressTracker = BackPressTracker(HeldBackKey.shared) { start ->
        handler.removeCallbacks(longPress)
        if (start) handler.postDelayed(longPress, longPressTimeout.toLong())
    }

    /** 長押しの操作があるか。なければ、長く押しても、離したときに1つ戻る。 */
    protected open val hasBackKeyLongPressAction: Boolean get() = false

    /**
     * OS からの戻る通知（ジェスチャー・画面のボタン・キー）を受ける。
     * 届くものは OS の版で違う。Android 12 以前はキーだけ、13〜15 と 17 はこの通知だけ、
     * 16 のキーは、この通知に加えて、押すキーと、取り消し済み（isCanceled）の離すキーも届く。
     * 押し始めの通知（handleOnBackStarted）は Android 14 から届く。13 では長押しを見分けられない。
     */
    private val backPressedCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackStarted(backEvent: BackEventCompat) {
            // ボタンとキーの押し始めは、位置が (0, 0) で届く。swipeEdge は、Android 15 以前では左端と同じ値になる。
            // 端からのジェスチャーは指の位置が届く。途中で指を止めても長押しにしない。
            if (backEvent.touchX == 0f && backEvent.touchY == 0f) {
                backPress.press(hasBackKeyLongPressAction)
            } else {
                backPress.gesture()
            }
        }

        override fun handleOnBackCancelled() = backPress.cancel()

        override fun handleOnBackPressed() {
            if (backPress.releaseByCallback()) onBackKeyPressed()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, backPressedCallback)
    }

    /** 前の画面で離していないキーは、[BackPressTracker] が見分ける。 */
    override fun ignoreBackKeyHeldOnPreviousScreen() = Unit

    override fun onStop() {
        super.onStop()
        // 押している間に画面が裏へ回ったら、長押しの操作を動かさない。長押しの後だったことは残す
        // （長押しで別の画面を開いた後に離しても、戻らないようにするため）。
        handler.removeCallbacks(longPress)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            when (event.action) {
                // 押し続けの繰り返しは数えない。長押しで開いた画面に届くと、離したときにその画面を閉じてしまう。
                KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) backPress.press(hasBackKeyLongPressAction)
                KeyEvent.ACTION_UP -> {
                    // 取り消し済みのキーでは戻らない（通知で戻った後の重複か、OS が取り消した入力）。
                    if (backPress.releaseByKey(event.isCanceled)) onBackKeyPressed()
                    return true
                }
                else -> backPress.cancel()
            }
        }
        return super.dispatchKeyEvent(event)
    }

    fun onDestroyActionMode() = backPress.cancel()

    open fun onBackKeyPressed() {
        backPressedCallback.isEnabled = false
        onBackPressedDispatcher.onBackPressed()
        backPressedCallback.isEnabled = true
    }

    open fun onBackKeyLongPressed() {

    }
}
