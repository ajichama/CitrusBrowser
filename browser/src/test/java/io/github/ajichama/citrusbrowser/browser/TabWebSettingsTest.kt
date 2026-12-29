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

class TabWebSettingsTest {
    private val mobile = TabWebSettings(true, true, "mobile", 100, "UTF-8", 0, 0)

    @Test
    fun savesOnlyValuesSwitchedInTab() {
        // 全体がオンのままで、タブだけオフ。
        assertEquals(false, TabWebSettings.overrideOf(false, true, true))
        // 切り替えていない。
        assertEquals(null, TabWebSettings.overrideOf(true, true, true))
        // 全体の設定を変えた直後で、まだタブに当てていない。
        assertEquals(null, TabWebSettings.overrideOf(true, true, false))
        // タブでオフにした後、全体もオフになった。
        assertEquals(null, TabWebSettings.overrideOf(false, true, false))
        // まだ一度も全体の値を当てていない。
        assertEquals(false, TabWebSettings.overrideOf(false, null, true))
    }

    @Test
    fun firstApplyUsesGlobalValues() {
        val tab = mobile.copy(loadImages = false, textZoom = 150)
        assertEquals(mobile, TabWebSettings.resolve(tab, null, mobile))
    }

    @Test
    fun keepsEveryValueChangedInTab() {
        val tab = TabWebSettings(false, false, "desktop", 200, "Shift_JIS", 1, 2)
        assertEquals(tab, TabWebSettings.resolve(tab, mobile, mobile))
    }

    @Test
    fun unchangedValuesFollowNewGlobalValues() {
        val global = TabWebSettings(false, false, "changed", 120, "EUC-JP", 2, 1)
        assertEquals(global, TabWebSettings.resolve(mobile, mobile, global))
    }

    @Test
    fun mixesKeptAndFollowedValues() {
        val tab = mobile.copy(loadImages = false, userAgent = "desktop")
        val global = mobile.copy(textZoom = 130, loadImages = true)
        assertEquals(mobile.copy(loadImages = false, userAgent = "desktop", textZoom = 130),
            TabWebSettings.resolve(tab, mobile, global))
    }
}
