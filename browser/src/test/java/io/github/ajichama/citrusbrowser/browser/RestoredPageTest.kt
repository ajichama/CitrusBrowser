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

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RestoredPageTest {
    private val url = "https://example.com/a"

    @Test
    fun keptPageIsRestored() {
        assertTrue(isRestored(url, 100, null))
        // ダウンロードや読み込み待ちなど、ページを表示しなかった別の要求の後に戻ったとき。
        assertTrue(isRestored(url, 100, "https://example.com/file.zip", isLast = false))
    }

    @Test
    fun redirectedPageIsNotRestored() {
        // 転送先の要求は通知されないので、転送元の URL が残っている。
        assertFalse(isRestored(url, 100, "https://example.com/go", isLast = true))
    }

    @Test
    fun loadingPageIsNotRestored() {
        assertFalse(isRestored(url, 20, url))
        assertFalse(isRestored(url, 20, null))
    }

    @Test
    fun pageLoadedBeforeTheStartIsNotRestored() {
        assertFalse(isRestored(url, 100, url))
        assertFalse(isRestored("$url#top", 100, url))
    }

    @Test
    fun pagesWithoutRequestAreNotRestored() {
        assertFalse(isRestored("about:blank", 100, null))
        assertFalse(isRestored("citrus:speeddial", 100, null))
        assertFalse(isRestored("data:text/html,x", 100, null))
    }

    private fun isRestored(url: String, progress: Int, requestedUrl: String?, isLast: Boolean = true) =
        RestoredPage.isRestored(url, progress, requestedUrl) { isLast }
}
