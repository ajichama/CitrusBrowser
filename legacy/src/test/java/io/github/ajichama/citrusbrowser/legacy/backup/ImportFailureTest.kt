/* Copyright (C) 2026 CitrusBrowser contributors. Apache License 2.0. */
package io.github.ajichama.citrusbrowser.legacy.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.io.IOException
import java.util.zip.ZipException

/** 取り込みで読めなかったファイルの記録と、画面へ添える理由（#62）。 */
class ImportFailureTest {
    @Test fun fixedImportMessagesAreShownWithTheFileBeingRead() {
        val problems = ImportProblems()
        assertNull(problems.readOrSkip<Unit>("files/searchUrl.json") { throw IOException("検索設定の JSON が不正です。") })
        assertEquals(listOf("files/searchUrl.json: 検索設定の JSON が不正です。"), problems.broken)
        assertEquals("バックアップの展開サイズが上限を超えています。", ImportFailure.describe(IOException("バックアップの展開サイズが上限を超えています。")))
    }

    @Test fun otherExceptionsShowOnlyTheirKindSoImportedDataIsNotShown() {
        // 数値に読めなかった値など、例外の文に取り込むデータが入ることがある。
        val problems = ImportProblems()
        problems.readOrSkip<Unit>("shared_prefs/main_preference.xml") { throw NumberFormatException("For input string: \"private-value\"") }
        assertEquals(listOf("shared_prefs/main_preference.xml: NumberFormatException"), problems.broken)
        assertEquals("ZipException", ImportFailure.describe(ZipException("invalid entry")))
        assertEquals("IllegalStateException", ImportFailure.describe(IllegalStateException()))
    }

    @Test fun readableFilesAreReturnedAndTheFirstFailureIsKept() {
        val problems = ImportProblems()
        assertEquals(1, problems.readOrSkip("a") { 1 })
        assertNull(problems.first)
        problems.readOrSkip<Unit>("b") { throw IOException("x") }
        problems.readOrSkip<Unit>("c") { throw IOException("y") }
        assertEquals("b", problems.first!!.file)
        assertEquals(listOf("b: x", "c: y"), problems.broken)
        // 内側で名前を付けた例外は、その名前のまま残す。
        val inner = ImportStepException("app_gestures1/0.lib.dat", IOException("z"))
        assertSame(inner, ImportProblems().also { it.readOrSkip<Unit>("outer") { throw inner } }.first)
    }
}
