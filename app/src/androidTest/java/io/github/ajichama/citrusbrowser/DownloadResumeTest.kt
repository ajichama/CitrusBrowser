package io.github.ajichama.citrusbrowser

import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.download.core.data.DownloadFileInfo
import io.github.ajichama.citrusbrowser.download.core.data.DownloadRequest
import io.github.ajichama.citrusbrowser.download.core.downloader.Downloader
import io.github.ajichama.citrusbrowser.download.repository.DownloadsDatabase
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import java.util.UUID
import kotlin.concurrent.thread

/**
 * フォルダを指定したダウンロードを一時停止し、再開した後に保存されたファイルの中身を確かめる（#101）。
 * 一時停止の間にサーバーのファイルが変わったときは、前の版と新しい版をつながず、新しい版の全体を保存する。
 * 再開は、アプリと同じく、データベースに残した記録を読み直して行う。
 */
@RunWith(AndroidJUnit4::class)
class DownloadResumeTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    private val first = ByteArray(SIZE) { 'A'.code.toByte() }
    private val second = ByteArray(SIZE) { 'B'.code.toByte() }

    @Test(timeout = 60_000)
    fun unchangedFileContinuesFromTheMiddle() = check(changed = false, honorsIfRange = true, tag = Tag.ETAG)

    /** 種類の分かるファイルでは、保存先が一時ファイルの名前に拡張子を足すことがある。それでも途中のファイルを見つける。 */
    @Test(timeout = 60_000)
    fun unchangedPdfContinuesFromTheMiddle() = check(changed = false, honorsIfRange = true, tag = Tag.ETAG, mimeType = "application/pdf")

    @Test(timeout = 60_000)
    fun changedFileIsDownloadedFromTheBeginning() = check(changed = true, honorsIfRange = true, tag = Tag.ETAG)

    @Test(timeout = 60_000)
    fun changedFileIsDownloadedFromTheBeginningByModifiedDate() = check(changed = true, honorsIfRange = true, tag = Tag.DATE)

    /** 条件つきの要求（If-Range）を見ずに、いつも途中から返すサーバー。応答の ETag で見分ける。 */
    @Test(timeout = 60_000)
    fun changedFileIsDetectedWhenTheServerIgnoresTheCondition() = check(changed = true, honorsIfRange = false, tag = Tag.ETAG)

    /** 取得の途中でアプリが終わったときに、続きから取得できるものだけを、再開できる一時停止として残す。 */
    @Test(timeout = 60_000)
    fun onlyResumableDownloadsStayPausedAfterTheAppIsKilled() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(context, DownloadsDatabase::class.java).build()
        try {
            val dao = database.downloadsDao()
            fun state(resumable: Boolean, validator: String?): () -> Int {
                val info = DownloadFileInfo("http://127.0.0.1/", UNKNOWN_TYPE, Uri.EMPTY, "file.bin", 1L, resumable)
                info.validator = validator
                val id = dao.insert(info)
                return { dao[id].state }
            }
            val resumable = state(resumable = true, validator = "\"v1\"")
            val defaultFolder = state(resumable = false, validator = "\"v1\"")
            val withoutValidator = state(resumable = true, validator = null)
            dao.cleanUp()
            assertEquals(DownloadFileInfo.STATE_UNKNOWN_ERROR or DownloadFileInfo.STATE_PAUSED, resumable())
            assertEquals(DownloadFileInfo.STATE_UNKNOWN_ERROR, defaultFolder())
            assertEquals(DownloadFileInfo.STATE_UNKNOWN_ERROR, withoutValidator())
        } finally {
            database.close()
        }
    }

    private fun check(changed: Boolean, honorsIfRange: Boolean, tag: Tag, mimeType: String = UNKNOWN_TYPE) = runBlocking {
        val folder = File(context.cacheDir, "resume-${UUID.randomUUID()}").apply { check(mkdirs()) }
        val database = DownloadsDatabase.createInstance(context)
        val dao = database.downloadsDao()
        var id = 0L
        try {
            RangeServer(first, honorsIfRange, tag).use { server ->
                val info = DownloadFileInfo(server.url, mimeType, Uri.fromFile(folder), "file.bin", SIZE.toLong(), true)
                id = dao.insert(info)
                info.id = id

                // 半分まで届いたところで一時停止する。
                val downloader = Downloader.getDownloader(context, OkHttpClient(), info, REQUEST)
                downloader.downloadListener = Listener { dao.update(it) }
                val worker = thread { downloader.download() }
                val partial = { folder.listFiles().orEmpty().singleOrNull()?.length() ?: 0L }
                while (partial() < SIZE / 4) Thread.sleep(20)
                downloader.pause()
                worker.join(10_000)
                assertEquals("一時停止していません", DownloadFileInfo.STATE_PAUSED, dao[id].state)
                val kept = partial()
                assertTrue("一時停止で、途中までのファイルが残っていません", kept in SIZE / 4 until SIZE)

                if (changed) server.replace(second)
                val saved = dao[id]
                val resumed = Downloader.getDownloader(context, OkHttpClient(), saved, REQUEST, isResume = true)
                resumed.downloadListener = Listener { dao.update(it) }
                assertTrue("再開したダウンロードが完了していません", resumed.download())

                val expected = if (changed) second else first
                val actual = File(folder, "file.bin").readBytes()
                assertEquals("保存したファイルに、前の版の中身が混ざっています", 0, actual.count { it != expected[0] })
                assertArrayEquals(expected, actual)
                if (!changed) assertEquals("変わっていないファイルを、途中から取得していません", listOf(0L, kept), server.offsets.toList())
                assertEquals("途中のファイルが残っています", listOf("file.bin"), folder.list().orEmpty().toList())
            }
        } finally {
            if (id != 0L) dao.delete(dao[id])
            database.close()
            folder.deleteRecursively()
        }
    }

    private enum class Tag { ETAG, DATE }

    private class Listener(private val save: (DownloadFileInfo) -> Unit) : Downloader.DownloadListener {
        override fun onStartDownload(info: DownloadFileInfo) = save(info)
        override fun onFileDownloaded(info: DownloadFileInfo, downloadedFile: DocumentFile) = save(info)
        override fun onFileDownloadAbort(info: DownloadFileInfo) = save(info)
        override fun onFileDownloadFailed(info: DownloadFileInfo, cause: String?) = save(info)
        override fun onFileDownloading(info: DownloadFileInfo, progress: Long) = Unit
    }

    /** 途中からの取得に対応したサーバー。最初の応答は半分で止め、相手が切るまで待つ。 */
    private class RangeServer(@Volatile private var body: ByteArray, private val honorsIfRange: Boolean, private val tag: Tag) : AutoCloseable {
        private val server = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        @Volatile private var version = 1
        /** 返した本文の始まりの位置。 */
        val offsets: MutableList<Long> = Collections.synchronizedList(mutableListOf())
        val url = "http://127.0.0.1:${server.localPort}/file.bin"

        private val listener = thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { runCatching { socket.use(::respond) } }
            }
        }

        fun replace(next: ByteArray) {
            body = next
            version++
        }

        private fun respond(socket: Socket) {
            val reader = socket.getInputStream().bufferedReader()
            val headers = generateSequence { reader.readLine()?.takeIf { it.isNotEmpty() } }.toList()
            fun header(name: String) = headers.firstOrNull { it.startsWith("$name:", true) }?.substringAfter(':')?.trim()
            val validator = if (tag == Tag.ETAG) "\"v$version\"" else "Mon, 0$version Dec 2025 00:00:00 GMT"
            val condition = header("If-Range")
            val requested = header("Range")?.let { Regex("bytes=([0-9]+)-").matchEntire(it)?.groupValues?.get(1)?.toInt() } ?: 0
            val offset = if (honorsIfRange && condition != null && condition != validator) 0 else requested
            val isFirst = offsets.isEmpty()
            offsets += offset.toLong()
            socket.getOutputStream().run {
                val range = if (offset > 0) "Content-Range: bytes $offset-${body.size - 1}/${body.size}\r\n" else ""
                write(("HTTP/1.1 ${if (offset > 0) "206 Partial Content" else "200 OK"}\r\n$range" +
                    "Accept-Ranges: bytes\r\n${if (tag == Tag.ETAG) "ETag" else "Last-Modified"}: $validator\r\n" +
                    "Content-Length: ${body.size - offset}\r\nConnection: close\r\n\r\n").toByteArray())
                if (isFirst) {
                    write(body, 0, body.size / 2)
                    flush()
                    socket.getInputStream().read()
                } else {
                    write(body, offset, body.size - offset)
                    flush()
                }
            }
        }

        override fun close() {
            server.close()
            listener.join(2_000)
        }
    }

    private companion object {
        const val SIZE = 400_000
        /** 拡張子の決まっていない種類。一時ファイルは、アプリが付けた名前のまま作られる。 */
        const val UNKNOWN_TYPE = "application/x-citrus-test"
        val REQUEST = DownloadRequest(null, "test", null)
    }
}
