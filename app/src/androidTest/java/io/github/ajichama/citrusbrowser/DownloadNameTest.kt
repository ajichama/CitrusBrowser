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

package io.github.ajichama.citrusbrowser

import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.core.utility.storage.DEFAULT_DOWNLOAD_PATH
import io.github.ajichama.citrusbrowser.core.utility.storage.toDocumentFile
import io.github.ajichama.citrusbrowser.download.core.data.DownloadFile
import io.github.ajichama.citrusbrowser.download.core.data.DownloadFileInfo
import io.github.ajichama.citrusbrowser.download.core.data.DownloadRequest
import io.github.ajichama.citrusbrowser.download.download
import io.github.ajichama.citrusbrowser.download.repository.DownloadsDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import kotlin.concurrent.thread

/**
 * 保存の前の確認の要求（HEAD）にエラーで答えるサーバーから、既定の保存先へ保存したファイルの名前を確かめる（#167）。
 * エラーのページの種類（text/html）を使うと、保存先が名前に「.html」を足してしまう。
 */
@RunWith(AndroidJUnit4::class)
class DownloadNameTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext.applicationContext

    @Test(timeout = 60_000)
    fun keepsTheNameWhenTheServerRejectsHead() = check("application/pdf")

    /** ページから種類が渡されないときは、名前の拡張子から種類を決める。 */
    @Test(timeout = 60_000)
    fun keepsTheNameWithoutTheTypeFromThePage() = check(null)

    private fun check(mimeType: String?) = runBlocking {
        val name = "citrus-${UUID.randomUUID()}.pdf"
        val database = DownloadsDatabase.createInstance(context)
        val dao = database.downloadsDao()
        var saved: DownloadFileInfo? = null
        try {
            HeadlessServer(name).use { server ->
                val root = android.net.Uri.parse(DEFAULT_DOWNLOAD_PATH).toDocumentFile(context).uri
                val file = DownloadFile(server.url, name, DownloadRequest(null, "test", null, mimeType = mimeType))
                instrumentation.runOnMainSync { context.download(root, file, null) }
                val end = System.currentTimeMillis() + 30_000
                while (System.currentTimeMillis() < end) {
                    saved = dao.getList(0, 20).firstOrNull { it.url == server.url }
                    if (saved?.state == DownloadFileInfo.STATE_DOWNLOADED) break
                    Thread.sleep(200)
                }
                assertNotNull("ダウンロードの記録がありません", saved)
                assertEquals("ダウンロードが終わっていません", DownloadFileInfo.STATE_DOWNLOADED, saved!!.state)
                val actual = context.contentResolver.query(saved!!.root, arrayOf(MediaStore.Downloads.DISPLAY_NAME), null, null, null)!!
                    .use { it.moveToFirst(); it.getString(0) }
                assertEquals("保存したファイルの名前が変わっています", name, actual)
                assertEquals("中身が違います", BODY, context.contentResolver.openInputStream(saved!!.root)!!.use { it.readBytes().decodeToString() })
            }
        } finally {
            saved?.let {
                runCatching { context.contentResolver.delete(it.root, null, null) }
                dao.delete(it)
            }
            database.close()
        }
    }

    /** HEAD には 405 と HTML のエラーのページの種類を、GET には PDF を返すサーバー。 */
    private class HeadlessServer(name: String) : AutoCloseable {
        private val server = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val url = "http://127.0.0.1:${server.localPort}/$name"

        private val listener = thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { runCatching { socket.use(::respond) } }
            }
        }

        private fun respond(socket: Socket) {
            val reader = socket.getInputStream().bufferedReader()
            val request = reader.readLine() ?: return
            while (!reader.readLine().isNullOrEmpty()) Unit
            val response = if (request.startsWith("HEAD ")) {
                "HTTP/1.1 405 Method Not Allowed\r\nContent-Type: text/html\r\nContent-Length: 120\r\nConnection: close\r\n\r\n"
            } else {
                "HTTP/1.1 200 OK\r\nContent-Type: application/pdf\r\nContent-Length: ${BODY.length}\r\nConnection: close\r\n\r\n$BODY"
            }
            socket.getOutputStream().run { write(response.toByteArray()); flush() }
        }

        override fun close() {
            server.close()
            listener.join(2_000)
        }
    }

    private companion object {
        const val BODY = "%PDF-1.4 citrus test"
    }
}
