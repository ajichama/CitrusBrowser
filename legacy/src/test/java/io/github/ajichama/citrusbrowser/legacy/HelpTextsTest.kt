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
package io.github.ajichama.citrusbrowser.legacy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** ヘルプのページ（HTML）と文言のファイルの食い違いを見つける（#73）。食い違うと、その項目が空欄になる。 */
class HelpTextsTest {
    private val main = File(
        generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle").isFile },
        "languages/src/main",
    )
    private val pages = File(main, "assets/help").listFiles { file -> file.extension == "html" }!!.sortedBy { it.name }

    @Test
    fun everyTextInThePagesExistsInEnglish() {
        assertTrue("ヘルプのページが見つかりません", pages.isNotEmpty())
        for (page in pages) {
            val used = Regex("data-i18n=\"([^\"]+)\"").findAll(page.readText()).map { it.groupValues[1] }.toSortedSet()
            // 文言にだけあるキーは、HTML の書き誤りで表示されていないもの。
            assertEquals(page.name, keys(File(main, "assets/help/locale/en/${page.nameWithoutExtension}.json")).toSortedSet(), used)
        }
    }

    @Test
    fun translationsHaveNoUnusedTexts() {
        val translations = File(main, "res").listFiles { file -> file.name.startsWith("raw") }!!
            .flatMap { it.listFiles { file -> file.name.startsWith("help_") }!!.toList() }
        assertTrue("ヘルプの翻訳が見つかりません", translations.isNotEmpty())
        for (file in translations) {
            val english = keys(File(main, "assets/help/locale/en/${file.name.removePrefix("help_")}"))
            assertEquals("${file.parentFile!!.name}/${file.name}", emptySet<String>(), keys(file) - english)
        }
    }

    private fun keys(json: File): Set<String> =
        Regex("^\\s*\\{?\\s*\"([A-Za-z0-9_.]+)\"\\s*:", RegexOption.MULTILINE).findAll(json.readText()).map { it.groupValues[1] }.toSet()
}
