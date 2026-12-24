package io.github.ajichama.citrusbrowser.ui.app

import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.Collator
import java.util.Locale

class OpenWithAppTest {
    private fun app(label: String, packageName: String, isBrowser: Boolean, activity: String = "Main") =
        OpenWithApp(label, packageName, activity, isBrowser, Unit)

    @Test
    fun appsForTheSiteComeFirstAndEachAppAppearsOnce() {
        val arranged = arrangeOpenWithApps(listOf(
            app("ブラウザ B", "b", true),
            app("動画", "video", false),
            app("ブラウザ A", "a", true),
            app("ブラウザ A", "a", true, "Alias"),
            app("地図", "map", false),
        ), Collator.getInstance(Locale.ROOT))
        assertEquals(listOf("ブラウザ A", "ブラウザ B"), arranged.takeLast(2).map { it.label })
        assertEquals(setOf("動画", "地図"), arranged.take(2).map { it.label }.toSet())
        assertEquals(4, arranged.size)
        assertEquals("Main", arranged.first { it.packageName == "a" }.activityName)
    }

    /** 名前が同じでも、別のアプリ（安定版と試験版など）は両方残す。1つのアプリの別の名前の項目も残す。 */
    @Test
    fun differentAppsWithTheSameNameAreKept() {
        val apps = listOf(app("ブラウザ", "stable", true), app("ブラウザ", "beta", true), app("ブラウザ（秘密）", "stable", true, "Private"))
        assertEquals(3, arrangeOpenWithApps(apps).size)
    }
}
