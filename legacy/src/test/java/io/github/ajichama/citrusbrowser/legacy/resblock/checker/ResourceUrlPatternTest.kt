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

package io.github.ajichama.citrusbrowser.legacy.resblock.checker

import org.junit.Assert.assertEquals
import org.junit.Test

class ResourceUrlPatternTest {
    private val url = "https://img.example.com/ads/banner.png?w=300&h=250"

    @Test
    fun plainTextMatchesAnywhere() {
        check(true, "", ".png", "example.com", "https://", "h=250", url)
        check(false, ".jpg", "example.org", ".PNG")
    }

    @Test
    fun asteriskMatchesAnyText() {
        check(true, "*", "*.png", "*.png*", "example.com/*.png", "https://*/ads/*?w=", "ads/*banner", "**.png")
        check(false, "*.jpg", "example.com/*.gif", "*.png/")
    }

    @Test
    fun partsMustAppearInOrderWithoutOverlap() {
        check(false, "banner*ads", ".png*.png", "ads/b*banner")
    }

    private fun check(expected: Boolean, vararg patterns: String) {
        for (pattern in patterns) assertEquals(pattern, expected, ResourceUrlPattern.matches(pattern, url))
    }
}
