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
import androidx.activity.OnBackPressedCallback

@SuppressLint("Registered")
open class LongPressFixActivity : ThemeActivity() {
    private val longPressTimeout = ViewConfiguration.getLongPressTimeout()
    private val handler = Handler(Looper.getMainLooper())

    private var time: Long = 0
    private var waiting: Boolean = false

    private val longPress = Runnable { onBackKeyLongPressed() }

    /**
     * OS からの戻る通知（ジェスチャー・画面のボタン・キー）を onBackKeyPressed() へ渡す。
     * キーを離したときに届くものは OS の版で違う。Android 12 以前はキーだけ、13〜15 と 17 はこの通知だけ、
     * 16 はこの通知の後に、取り消し済み（isCanceled）にしたキーも届く。
     */
    private val backPressedCallback = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            // 長押しの操作が動いた後に、キーを離した通知では戻らない。
            val afterLongPress = waiting && isLongPressed()
            stopWaiting()
            if (!afterLongPress) onBackKeyPressed()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, backPressedCallback)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            when (event.action) {
                KeyEvent.ACTION_DOWN -> if (!waiting || event.repeatCount == 0) {
                    handler.removeCallbacks(longPress)
                    waiting = true
                    time = System.currentTimeMillis()
                    handler.postDelayed(longPress, longPressTimeout.toLong())
                }
                KeyEvent.ACTION_UP -> {
                    stopWaiting()
                    // 取り消し済みのキーでは戻らない（通知で戻った後の重複か、OS が取り消した入力）。
                    if (!event.isCanceled && !isLongPressed()) {
                        onBackKeyPressed()
                    }
                    return true
                }
                else -> stopWaiting()
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun isLongPressed() = System.currentTimeMillis() - time >= longPressTimeout

    private fun stopWaiting() {
        handler.removeCallbacks(longPress)
        waiting = false
    }

    fun onDestroyActionMode() {
        handler.removeCallbacks(longPress)
    }

    open fun onBackKeyPressed() {
        backPressedCallback.isEnabled = false
        onBackPressedDispatcher.onBackPressed()
        backPressedCallback.isEnabled = true
    }

    open fun onBackKeyLongPressed() {

    }
}
