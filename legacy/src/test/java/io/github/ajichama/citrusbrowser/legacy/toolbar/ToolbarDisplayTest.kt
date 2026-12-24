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

package io.github.ajichama.citrusbrowser.legacy.toolbar

import io.github.ajichama.citrusbrowser.legacy.toolbar.main.ToolbarDisplay
import io.github.ajichama.citrusbrowser.ui.settings.container.ToolbarVisibilityContainer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolbarDisplayTest {
    private val fullscreen = ToolbarVisibilityContainer.HIDE_WHEN_FULLSCREEN
    private val endLoading = ToolbarVisibilityContainer.HIDE_WHEN_END_LOADING
    private val setting = ToolbarVisibilityContainer("test", 0x01 or 0x02 or 0x04 or 0x08 or 0x10 or 0x20)
    private val display = ToolbarDisplay(setting)

    @Test
    fun togglingTwiceKeepsTheConditions() {
        val before = setting.get()
        display.toggle(shown = true, hiding = 0)
        assertFalse(display.shouldShow(0))
        display.toggle(shown = false, hiding = 0)
        assertTrue(display.shouldShow(0))
        assertEquals(before, setting.get())
        assertFalse(display.shouldShow(fullscreen))
    }

    @Test
    fun shownByTheActionStaysUntilTheConditionEnds() {
        assertFalse(display.shouldShow(fullscreen))
        display.toggle(shown = false, hiding = fullscreen)
        assertTrue(display.shouldShow(fullscreen))
        assertTrue(display.shouldShow(fullscreen))
        assertTrue(display.shouldShow(0))
        assertFalse(display.shouldShow(fullscreen))
    }

    @Test
    fun otherConditionsStillHideTheBarShownByTheAction() {
        display.toggle(shown = false, hiding = fullscreen)
        assertFalse(display.shouldShow(fullscreen or ToolbarVisibilityContainer.HIDE_WHEN_LAYOUT_SHRINK))
        assertTrue(display.shouldShow(fullscreen))
    }

    @Test
    fun shownAfterLoadingStaysOnTheNextPage() {
        display.toggle(shown = false, hiding = endLoading)
        assertTrue(display.shouldShow(0))
        assertTrue(display.shouldShow(endLoading))
        display.toggle(shown = true, hiding = endLoading)
        assertFalse(display.shouldShow(endLoading))
    }

    @Test
    fun resetReturnsToTheSetting() {
        display.toggle(shown = false, hiding = fullscreen)
        display.reset()
        assertFalse(display.shouldShow(fullscreen))
        assertTrue(display.shouldShow(0))
    }
}
