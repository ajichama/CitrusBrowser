package io.github.ajichama.citrusbrowser.download.core.downloader

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class HttpDownloadPlanTest {
    @Test
    fun scopedStorageDownloadIsNeverResumableEvenIfTheServerAcceptsRanges() {
        // 既定の保存先では、一時停止で途中のファイルを消すので、一時停止できるようにしない（#101）。
        assertEquals(false, resumableAfterResponse(current = false, scopedStorage = true, serverAcceptsRanges = true, validator = "\"v1\""))
        assertEquals(false, resumableAfterResponse(current = true, scopedStorage = true, serverAcceptsRanges = true, validator = "\"v1\""))
    }

    @Test
    fun folderDownloadIsResumableWhenTheServerAcceptsRanges() {
        assertEquals(true, resumableAfterResponse(current = false, scopedStorage = false, serverAcceptsRanges = true, validator = "\"v1\""))
        assertEquals(true, resumableAfterResponse(current = true, scopedStorage = false, serverAcceptsRanges = false, validator = "\"v1\""))
        assertEquals(false, resumableAfterResponse(current = false, scopedStorage = false, serverAcceptsRanges = false, validator = "\"v1\""))
    }

    @Test
    fun downloadWithoutValidatorIsNeitherResumableNorContinued() {
        assertEquals(false, resumableAfterResponse(current = true, scopedStorage = false, serverAcceptsRanges = true, validator = null))
        assertEquals(0L, httpResumeOffset(isResume = true, resumable = true, partialFileSize = 3, validator = null))
    }

    @Test
    fun strongEtagIsPreferredAndWeakEtagIsNotUsed() {
        assertEquals("\"v1\"", downloadValidator("\"v1\"", DATE))
        assertEquals(DATE, downloadValidator("W/\"v1\"", DATE))
        assertEquals(DATE, downloadValidator(null, DATE))
        assertEquals(null, downloadValidator("W/\"v1\"", null))
        assertEquals(null, downloadValidator(null, " "))
    }

    @Test
    fun changedFileInPartialResponseRestartsTheDownload() {
        val range = "bytes 3-5/6"
        assertEquals(false, mustRestartDownload(206, range, "\"v1\"", null, "\"v1\"", 6))
        assertEquals(true, mustRestartDownload(206, range, "\"v2\"", null, "\"v1\"", 6))
        assertEquals(false, mustRestartDownload(206, range, "\"v2\"", DATE, DATE, 6))
        assertEquals(true, mustRestartDownload(206, range, null, "Tue, 02 Dec 2025 00:00:00 GMT", DATE, 6))
        // 版を見分ける値を返さないときは、全体のサイズで見分ける。
        assertEquals(false, mustRestartDownload(206, range, null, null, "\"v1\"", 6))
        assertEquals(true, mustRestartDownload(206, range, null, null, "\"v1\"", 9))
        assertEquals(false, mustRestartDownload(206, range, null, null, "\"v1\"", -1))
    }

    @Test
    fun rangeBeyondTheFileRestartsAndFullResponseIsUsedAsIs() {
        assertEquals(true, mustRestartDownload(416, "bytes */3", null, null, "\"v1\"", 6))
        assertEquals(false, mustRestartDownload(200, null, "\"v2\"", null, "\"v1\"", 6))
        assertEquals(false, mustRestartDownload(500, null, null, null, "\"v1\"", 6))
    }

    @Test
    fun freshDownloadCannotAppendToAnUnrelatedTemporaryFile() {
        val offset = httpResumeOffset(isResume = false, resumable = true, partialFileSize = 3, validator = "\"v1\"")
        assertEquals(0L, offset)
        assertRejected { httpDownloadPlan(206, "bytes 3-5/6", 3, offset) }
        assertEquals(HttpDownloadPlan(false, 0, 6), httpDownloadPlan(200, null, 6, offset))
    }

    @Test
    fun explicitResumeUsesItsPartialFileAndValidatesTheReturnedSuffix() {
        val offset = httpResumeOffset(isResume = true, resumable = true, partialFileSize = 3, validator = "\"v1\"")
        assertEquals(3L, offset)
        assertEquals(HttpDownloadPlan(true, 3, 6), httpDownloadPlan(206, "bytes 3-5/6", 3, offset))
    }

    @Test
    fun nonResumableOrEmptyFilesAlwaysRestartFromZero() {
        assertEquals(0L, httpResumeOffset(isResume = true, resumable = false, partialFileSize = 3, validator = "\"v1\""))
        assertEquals(0L, httpResumeOffset(isResume = true, resumable = true, partialFileSize = 0, validator = "\"v1\""))
        assertEquals(0L, httpResumeOffset(isResume = true, resumable = true, partialFileSize = -1, validator = "\"v1\""))
    }

    @Test
    fun rangeIgnoredRestartsFromZeroWithFullResponseSize() {
        assertEquals(HttpDownloadPlan(false, 0, 6), httpDownloadPlan(200, null, 6, 3))
    }

    @Test
    fun partialResponseAppendsAtTheRequestedOffsetWithTotalSize() {
        assertEquals(HttpDownloadPlan(true, 3, 6), httpDownloadPlan(206, "bytes 3-5/6", 3, 3))
    }

    @Test
    fun partialResponseWithoutContentLengthUsesContentRange() {
        assertEquals(HttpDownloadPlan(true, 3, 6), httpDownloadPlan(206, "bytes 3-5/6", -1, 3))
    }

    @Test
    fun fullResponseWithoutContentLengthRemainsUnknown() {
        assertEquals(HttpDownloadPlan(false, 0, -1), httpDownloadPlan(200, null, -1, 3))
    }

    @Test
    fun invalidRangesAreRejectedBeforeWriting() {
        val invalidRanges = listOf(
            null,
            "bytes 0-5/6",
            "bytes 3-4/6",
            "bytes 3-6/6",
            "bytes 3-2/6",
            "bytes 3-5/*",
            "bytes 3-5/99999999999999999999999999999",
            "items 3-5/6",
        )
        invalidRanges.forEach { range ->
            assertRejected { httpDownloadPlan(206, range, -1, 3) }
        }
    }

    @Test
    fun contentLengthMustMatchTheReturnedRange() {
        assertRejected { httpDownloadPlan(206, "bytes 3-5/6", 2, 3) }
        assertRejected { httpDownloadPlan(206, "bytes 3-5/6", 4, 3) }
    }

    @Test
    fun unsolicitedPartialResponseAndRangeRejectionAreNotSaved() {
        assertRejected { httpDownloadPlan(206, "bytes 0-5/6", 6, 0) }
        assertRejected { httpDownloadPlan(416, "bytes */3", 0, 3) }
        assertRejected { httpDownloadPlan(500, null, 0, 3) }
    }

    private fun assertRejected(action: () -> Unit) {
        try {
            action()
            fail("不正な部分応答を受け入れました")
        } catch (_: IOException) {
            // 書き込み前の拒否を確認する。
        }
    }

    private companion object {
        const val DATE = "Mon, 01 Dec 2025 00:00:00 GMT"
    }
}
