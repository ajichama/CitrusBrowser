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

package io.github.ajichama.citrusbrowser.legacy.webkit

import org.junit.Assert.assertEquals
import org.junit.Test

class CookiePolicyTest {
    @Test
    fun privateNeedsItsOwnPermission() {
        assertEquals(listOf(true, false), accepts(CookiePolicy(true, false, true)))
        assertEquals(listOf(true, true), accepts(CookiePolicy(true, true, true)))
        assertEquals("全体で許していなければ、プライベートでも許さない", listOf(false, false), accepts(CookiePolicy(false, true, true)))
    }

    @Test
    fun siteSettingWins() {
        val denied = CookiePolicy(false, false, false)
        val allowed = CookiePolicy(true, true, true)
        for (private in listOf(false, true)) {
            assertEquals(true, denied.accepts(private, true))
            assertEquals(false, allowed.accepts(private, false))
        }
    }

    @Test
    fun thirdPartyNeedsBoth() {
        assertEquals(true, CookiePolicy(true, false, true).acceptsThirdParty(false))
        assertEquals(false, CookiePolicy(true, false, true).acceptsThirdParty(true))
        assertEquals(false, CookiePolicy(true, false, false).acceptsThirdParty(false))
        assertEquals(false, CookiePolicy(false, false, true).acceptsThirdParty(false))
    }

    @Test
    fun siteSettingWinsForThirdParty() {
        assertEquals(true, CookiePolicy(false, false, false).acceptsThirdParty(true, true))
        assertEquals(false, CookiePolicy(true, true, true).acceptsThirdParty(false, false))
    }

    private fun accepts(policy: CookiePolicy) = listOf(policy.accepts(false), policy.accepts(true))
}
