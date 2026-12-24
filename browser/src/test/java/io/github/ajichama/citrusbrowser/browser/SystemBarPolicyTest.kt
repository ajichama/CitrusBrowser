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

import io.github.ajichama.citrusbrowser.ui.app.SystemUiController.State
import org.junit.Assert.assertEquals
import org.junit.Test

class SystemBarPolicyTest {
    @Test
    fun pageFullscreenHidesBothBarsWithAnySetting() {
        for (browser in listOf(false, true)) for (mode in 0..2) {
            assertEquals(State.HIDE_ALL_BAR, SystemBarPolicy.state(pageFullscreen = true, browser, mode))
        }
    }

    @Test
    fun browserFullscreenFollowsTheSetting() {
        assertEquals(State.HIDE_STATUS_BAR, SystemBarPolicy.state(false, browserFullscreen = true, hideMode = 0))
        assertEquals(State.HIDE_NAVIGATION_BAR, SystemBarPolicy.state(false, browserFullscreen = true, hideMode = 1))
        assertEquals(State.HIDE_ALL_BAR, SystemBarPolicy.state(false, browserFullscreen = true, hideMode = 2))
        for (mode in 0..2) assertEquals(State.NORMAL, SystemBarPolicy.state(false, browserFullscreen = false, mode))
    }
}
