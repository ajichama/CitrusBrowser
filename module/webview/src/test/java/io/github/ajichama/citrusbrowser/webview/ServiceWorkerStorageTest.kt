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

package io.github.ajichama.citrusbrowser.webview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** #118: キャッシュの消去で、サイトの Service Worker の保存を次の起動の最初に消す。 */
class ServiceWorkerStorageTest {
    @get:Rule val temporary = TemporaryFolder()

    private lateinit var filesDir: File
    private lateinit var dataDir: File

    private fun webViewData(): File {
        dataDir = temporary.newFolder("data")
        filesDir = File(dataDir, "files").apply { mkdirs() }
        val webview = File(dataDir, "app_webview")
        file(webview, "Default/Service Worker/CacheStorage/abc/index")
        file(webview, "Default/Service Worker/Database/MANIFEST")
        file(webview, "Default/Cookies")
        file(webview, "Default/Local Storage/leveldb/000003.log")
        file(webview, "Default/IndexedDB/https_example.com_0.indexeddb.leveldb/LOG")
        // 別のプロファイル（プライベートタブなど）の保存も同じ形で消す。
        file(webview, "Profiles/citrus_private/Service Worker/CacheStorage/def/index")
        return webview
    }

    private fun file(root: File, path: String) = File(root, path).apply { parentFile!!.mkdirs(); writeText("x") }

    @Test
    fun withoutRequestNothingIsDeleted() {
        val webview = webViewData()
        ServiceWorkerStorage.clearIfRequested(filesDir, dataDir)
        assertTrue(File(webview, "Default/Service Worker/CacheStorage/abc/index").exists())
        assertTrue(File(webview, "Profiles/citrus_private/Service Worker").exists())
    }

    @Test
    fun requestedClearDeletesOnlyServiceWorkerStorageOnce() {
        val webview = webViewData()
        ServiceWorkerStorage.requestClear(filesDir)
        ServiceWorkerStorage.clearIfRequested(filesDir, dataDir)

        assertFalse(File(webview, "Default/Service Worker").exists())
        assertFalse(File(webview, "Profiles/citrus_private/Service Worker").exists())
        // ログイン（Cookie）とサイトの設定（Local Storage・IndexedDB）は残す。
        assertTrue(File(webview, "Default/Cookies").exists())
        assertTrue(File(webview, "Default/Local Storage/leveldb/000003.log").exists())
        assertTrue(File(webview, "Default/IndexedDB/https_example.com_0.indexeddb.leveldb/LOG").exists())

        // 依頼は1回で終わる。次の起動では、新しく貯まった保存を消さない。
        file(webview, "Default/Service Worker/CacheStorage/new/index")
        ServiceWorkerStorage.clearIfRequested(filesDir, dataDir)
        assertTrue(File(webview, "Default/Service Worker/CacheStorage/new/index").exists())
    }

    @Test
    fun missingWebViewDataIsIgnored() {
        dataDir = temporary.newFolder("empty")
        filesDir = File(dataDir, "files").apply { mkdirs() }
        ServiceWorkerStorage.requestClear(filesDir)
        ServiceWorkerStorage.clearIfRequested(filesDir, dataDir)
        assertEquals(listOf("files"), dataDir.list()!!.toList())
        assertEquals(0, filesDir.list()!!.size)
    }
}
