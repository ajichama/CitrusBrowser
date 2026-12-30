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

import org.junit.Assert.assertEquals
import org.junit.Test

/** 操作で切り替えた項目を続けるか、設定の値を当てるかの判断（#164）。 */
class SwitchableSettingTest {
    private val setting = SwitchableSetting<Boolean>()

    @Test
    fun firstTimeUsesTheSetting() {
        assertEquals(true, setting.resolve(setting = true, current = false))
    }

    @Test
    fun keepsTheStateSwitchedByAnAction() {
        setting.resolve(setting = false, current = false)
        repeat(3) { assertEquals(true, setting.resolve(setting = false, current = true)) }
    }

    @Test
    fun usesTheSettingWhenItChanged() {
        setting.resolve(setting = true, current = true)
        // 操作で切った後に、設定も切り、その後で設定を入れた。
        assertEquals(false, setting.resolve(setting = false, current = false))
        assertEquals(true, setting.resolve(setting = true, current = false))
        // 入れた後に、操作で切った状態は続ける。
        assertEquals(false, setting.resolve(setting = true, current = false))
    }

    @Test
    fun usesTheSettingWhenItWasChangedAndChangedBack() {
        setting.resolve(setting = true, current = true)
        // 操作で切った後に、設定の画面で切ってから入れ直した。
        setting.onSaved(false)
        setting.onSaved(true)
        assertEquals(true, setting.resolve(setting = true, current = false))
        // その後に操作で切った状態は続ける。
        assertEquals(false, setting.resolve(setting = true, current = false))
    }

    @Test
    fun keepsTheStateAfterTheScreenIsRecreated() {
        val before = SwitchableSetting<Boolean>().apply { resolve(false, false) }
        val after = SwitchableSetting<Boolean>().apply { restore(before.appliedSetting) }
        assertEquals("操作で切り替えた状態を続ける", true, after.resolve(setting = false, current = true))
        val changed = SwitchableSetting<Boolean>().apply { restore(before.appliedSetting) }
        assertEquals("設定の値を変えていれば、それを当てる", true, changed.resolve(setting = true, current = false))
        before.onSaved(true)
        assertEquals("まだ当てていない変更があれば、次は設定の値を当てる", null, before.appliedSetting)
    }

    @Test
    fun savingTheSameValueIsNotAChange() {
        setting.resolve(setting = true, current = true)
        setting.onSaved(true)
        assertEquals(false, setting.resolve(setting = true, current = false))
    }
}
