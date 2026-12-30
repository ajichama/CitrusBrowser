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

package io.github.ajichama.citrusbrowser.search.repository

import io.github.ajichama.citrusbrowser.search.model.provider.SearchSettings
import io.github.ajichama.citrusbrowser.search.model.provider.SearchSuggestProviders
import io.github.ajichama.citrusbrowser.search.model.provider.SearchUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** いま使う検索 URL が、検索の画面で選ばれる検索エンジンと同じになることを確かめる（#209）。 */
class SelectedSearchUrlTest {
    private val items = listOf(SearchUrl(5, "A", "https://a.example/?q=%s", 0), SearchUrl(9, "B", "https://b.example/?q=%s", 0))

    @Test fun usesTheSelectedEngine() {
        assertEquals("https://b.example/?q=%s", SelectedSearchUrl.of(SearchSettings(9, 9, items)))
    }

    @Test fun missingSelectionFallsBackToTheSameEngineAsTheSearchScreen() {
        // 0 は新しくインストールしたときの値、7 は使っていた検索エンジンを消した場合。
        for (selected in listOf(0, 7)) {
            val settings = SearchSettings(selected, 9, items)
            val screen = SearchSuggestProviders(settings)
            assertEquals(screen[screen.getSelectedIndex()].url, SelectedSearchUrl.of(settings))
        }
    }

    @Test fun emptyListKeepsTheCurrentUrl() {
        assertNull(SelectedSearchUrl.of(SearchSettings(0, 0, emptyList())))
    }
}
