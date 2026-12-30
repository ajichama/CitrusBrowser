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

import android.content.SharedPreferences
import io.github.ajichama.citrusbrowser.ui.settings.container.BaseContainer

/**
 * 設定の値のほかに、操作でも切り替えられる項目。設定の画面から戻るたびに設定の値を当て直すと、
 * 操作で切り替えた状態が消えるので、設定の値を変えたときだけ、それを当てる（#107・#164）。
 * 切ってから入れ直したときのように、最後の値が前と同じでも、途中で変えていれば当てる。
 */
class SwitchableSetting<T : Any> {
    private var seen: T? = null
    private var changed = false

    /** 設定の値が保存されたときに呼ぶ。前に見た値と違えば、変えたことを覚えておく。 */
    fun onSaved(setting: T) {
        if (seen != null && setting != seen) changed = true
    }

    /** 最後に当てた設定の値。画面を作り直すときに保存し、[restore] に渡す。まだ当てていない変更があれば null。 */
    val appliedSetting: T? get() = seen.takeUnless { changed }

    /** 作り直した画面で、前の画面が当てた設定の値を引き継ぐ。 */
    fun restore(appliedSetting: T?) {
        seen = appliedSetting
    }

    /** 今の設定の値 [setting] と、画面の今の状態 [current] から、当てる値を返す。初めてのときは設定の値を返す。 */
    fun resolve(setting: T, current: T): T {
        val apply = changed || setting != seen
        seen = setting
        changed = false
        return if (apply) setting else current
    }
}

/** 設定の保存を見張り、[SwitchableSetting] に伝える。使い終わったら [close] を呼ぶ。 */
class SwitchableSettings(private val preferences: SharedPreferences) : SharedPreferences.OnSharedPreferenceChangeListener {
    private val savedListeners = HashMap<String, (Any?) -> Unit>()

    init {
        preferences.registerOnSharedPreferenceChangeListener(this)
    }

    fun <T : Any> add(container: BaseContainer<T>): SwitchableSetting<T> {
        val setting = SwitchableSetting<T>()
        @Suppress("UNCHECKED_CAST")
        savedListeners[container.name] = { saved -> setting.onSaved(saved as T? ?: container.defaultValue) }
        return setting
    }

    override fun onSharedPreferenceChanged(preferences: SharedPreferences, key: String?) {
        savedListeners[key]?.invoke(preferences.all[key])
    }

    fun close() = preferences.unregisterOnSharedPreferenceChangeListener(this)
}
