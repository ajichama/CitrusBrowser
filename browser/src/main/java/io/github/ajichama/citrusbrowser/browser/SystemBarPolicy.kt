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

package io.github.ajichama.citrusbrowser.browser

import io.github.ajichama.citrusbrowser.ui.app.SystemUiController

/** ステータスバーとナビゲーションバーを出すかどうかの判断。 */
internal object SystemBarPolicy {
    /**
     * ページの全画面（動画など、[pageFullscreen]）の間は、ブラウザの全画面の設定に関係なく両方を隠す（#146）。
     * それ以外は、ブラウザの全画面 [browserFullscreen] と、隠すバーの種類 [hideMode] に従う。
     */
    fun state(pageFullscreen: Boolean, browserFullscreen: Boolean, hideMode: Int): SystemUiController.State = when {
        pageFullscreen -> SystemUiController.State.HIDE_ALL_BAR
        !browserFullscreen -> SystemUiController.State.NORMAL
        hideMode == 1 -> SystemUiController.State.HIDE_NAVIGATION_BAR
        hideMode == 2 -> SystemUiController.State.HIDE_ALL_BAR
        else -> SystemUiController.State.HIDE_STATUS_BAR
    }
}
