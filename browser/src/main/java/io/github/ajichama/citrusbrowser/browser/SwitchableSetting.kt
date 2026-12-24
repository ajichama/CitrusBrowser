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

/**
 * 設定の値のほかに、操作でも切り替えられる項目。設定の画面から戻るたびに設定の値を当て直すと、
 * 操作で切り替えた状態が消えるので、設定の値が前に見たときから変わったときだけ、それを当てる（#107・#164）。
 */
class SwitchableSetting<T : Any> {
    private var seen: T? = null

    /** 今の設定の値 [setting] と、画面の今の状態 [current] から、当てる値を返す。初めてのときは設定の値を返す。 */
    fun resolve(setting: T, current: T): T {
        val changed = setting != seen
        seen = setting
        return if (changed) setting else current
    }
}
