package io.github.ajichama.citrusbrowser.webview

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PagePullPolicyTest {
    @Test
    fun onlyTrueBlocksPull() {
        assertTrue(PagePullPolicy.isBlocked("true"))
        for (result in listOf("false", "null", "", null)) {
            assertFalse("結果が $result なら、更新を止めない", PagePullPolicy.isBlocked(result))
        }
    }
}
