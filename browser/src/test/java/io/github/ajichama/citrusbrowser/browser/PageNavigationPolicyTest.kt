/*
 * Copyright (C) 2026 CitrusBrowser contributors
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

package io.github.ajichama.citrusbrowser.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageNavigationPolicyTest {

    @Test
    fun webPagesAreExternal() {
        listOf(
            "https://example.com/", "http://example.com/", "data:text/html,x", "file:///sdcard/a.html",
            "about:blank", "javascript:void(0)", "blob:https://example.com/1", "", null,
        ).forEach { assertTrue("外部として扱う: $it", PageNavigationPolicy.isFromWebContent(it)) }
    }

    @Test
    fun internalPagesAreNotExternal() {
        listOf("citrus:speeddial", "citrus://help", "CITRUS:home", "yuzu:speeddial").forEach {
            assertFalse("内部として扱う: $it", PageNavigationPolicy.isFromWebContent(it))
        }
    }

    @Test
    fun webPagesCannotOpenAppScreens() {
        listOf("settings", "setting", "debug", "history", "histories", "downloads", "bookmarks", "resblock", "adblock", "readitlater", "search", "Debug")
            .forEach { assertFalse("ページから開けない: $it", PageNavigationPolicy.allowsInternalAction(it, fromWebContent = true)) }
    }

    @Test
    fun webPagesKeepPageActions() {
        listOf("download-file", "speeddial", "home").forEach {
            assertTrue("ページからも使える: $it", PageNavigationPolicy.allowsInternalAction(it, fromWebContent = true))
        }
    }

    @Test
    fun internalPagesAndUserInputOpenEverything() {
        listOf("settings", "debug", "bookmarks", "adblock").forEach {
            assertTrue("内部のページからは開ける: $it", PageNavigationPolicy.allowsInternalAction(it, fromWebContent = false))
        }
    }

    @Test
    fun pageIntentsNeedATarget() {
        assertTrue(PageNavigationPolicy.allowsExternalIntent(fromWebContent = true, hasData = true, hasPackage = false))
        assertTrue(PageNavigationPolicy.allowsExternalIntent(fromWebContent = true, hasData = false, hasPackage = true))
        assertFalse("データもアプリの指定も無い", PageNavigationPolicy.allowsExternalIntent(fromWebContent = true, hasData = false, hasPackage = false))
        assertTrue("利用者が開いたものは今までどおり", PageNavigationPolicy.allowsExternalIntent(fromWebContent = false, hasData = false, hasPackage = false))
    }

    @Test
    fun fallbackUrlMustBeAWebPage() {
        listOf("https://example.com/app", "http://example.com/", " HTTPS://example.com/").forEach {
            assertTrue("代わりに開ける: $it", PageNavigationPolicy.isAllowedFallbackUrl(it))
        }
        listOf("javascript:alert(1)", "citrus:debug", "yuzu:settings", "intent:#Intent;end", "file:///sdcard/a", "data:text/html,x", "", null)
            .forEach { assertFalse("代わりに開かない: $it", PageNavigationPolicy.isAllowedFallbackUrl(it)) }
    }
}
