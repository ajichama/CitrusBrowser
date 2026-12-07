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

package io.github.ajichama.citrusbrowser.adblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockedPageHtmlTest {

    @Test
    fun urlAndFilterAreShownAsText() {
        val uri = "https://ads.example/a?x=</pre><script>alert(1)</script>&y=\"'"
        val pattern = "||ads.example^<img src=x onerror=alert(2)>"
        val html = BlockedPageHtml.build("広告ブロック", "遮断しました", uri, "フィルタ", pattern)

        assertFalse("遮断した URL のタグが、そのまま HTML に入っています", html.contains("<script>"))
        assertFalse("フィルタのタグが、そのまま HTML に入っています", html.contains("<img"))
        assertTrue(html.contains("<pre>https://ads.example/a?x=&lt;/pre&gt;&lt;script&gt;alert(1)&lt;/script&gt;&amp;y=&quot;&#39;</pre>"))
        assertTrue(html.contains("<pre>||ads.example^&lt;img src=x onerror=alert(2)&gt;</pre>"))
        // 表示用の枠（pre）は、組み立てた2つだけ。
        assertEquals(2, Regex("<pre>").findAll(html).count())
    }

    @Test
    fun plainTextIsUnchanged() {
        assertEquals("https://example.com/path", BlockedPageHtml.escape("https://example.com/path"))
    }
}
