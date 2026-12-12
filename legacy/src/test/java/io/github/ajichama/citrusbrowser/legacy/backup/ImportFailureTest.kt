/* Copyright (C) 2026 CitrusBrowser contributors. Apache License 2.0. */
package io.github.ajichama.citrusbrowser.legacy.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.util.zip.ZipException

/** 取り込みに失敗したときに画面へ添える理由（#62）。 */
class ImportFailureTest {
    @Test fun fixedImportMessagesAreShownWithTheFileBeingRead() {
        val error = readingFails("files/searchUrl.json", IOException("検索設定の JSON が不正です。"))
        assertEquals("files/searchUrl.json: 検索設定の JSON が不正です。", ImportFailure.describe(error))
        assertEquals("バックアップの展開サイズが上限を超えています。", ImportFailure.describe(IOException("バックアップの展開サイズが上限を超えています。")))
    }

    @Test fun otherExceptionsShowOnlyTheirKindSoImportedDataIsNotShown() {
        // 数値に読めなかった値など、例外の文に取り込むデータが入ることがある。
        val error = readingFails("shared_prefs/main_preference.xml", NumberFormatException("For input string: \"private-value\""))
        assertEquals("shared_prefs/main_preference.xml: NumberFormatException", ImportFailure.describe(error))
        assertEquals("ZipException", ImportFailure.describe(ZipException("invalid entry")))
        assertEquals("IllegalStateException", ImportFailure.describe(IllegalStateException()))
    }

    @Test fun theInnermostFileIsKept() {
        val inner = ImportStepException("app_gestures1/0.lib.dat", IOException("x"))
        try {
            ImportFailure.reading("outer") { throw inner }
        } catch (error: ImportStepException) {
            assertSame(inner, error)
            return
        }
        fail("例外が出ていません")
    }

    private fun readingFails(file: String, error: Exception): Throwable = try {
        ImportFailure.reading(file) { throw error }
    } catch (thrown: ImportStepException) {
        thrown
    }
}
