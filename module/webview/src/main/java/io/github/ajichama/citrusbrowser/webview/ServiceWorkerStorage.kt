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

import android.content.Context
import androidx.annotation.VisibleForTesting
import io.github.ajichama.citrusbrowser.core.utility.log.ErrorReport
import java.io.File
import java.io.IOException

/**
 * サイトの Service Worker の保存（Cache Storage など）を消す（#118）。
 *
 * WebView は、端末に空きがある限りこの保存を貯め続ける。公開の API には、Cookie を残してこれだけを消す手段がない
 * （`WebStorage.deleteAllData()` は含まず、`WebStorageCompat.deleteBrowsingData()` は Cookie も消す）。
 * そこで、キャッシュの消去のときに印を残し、次の起動の最初（WebView を使い始める前）に、WebView のデータの中の
 * 「Service Worker」のフォルダを消す。Cookie・Local Storage・IndexedDB には触れない。
 * フォルダの場所は WebView の内部の作りで、公式には保証されない。見つからなければ何もしない。
 */
object ServiceWorkerStorage {
    private const val MARKER = "clear_service_worker_storage"
    private const val WEBVIEW_DIR = "app_webview"
    private const val TARGET = "Service Worker"

    /** 「Service Worker」のフォルダを探す深さ（app_webview/Default/… と app_webview/Profiles/<名前>/…）。 */
    private const val SEARCH_DEPTH = 3

    /** 次の起動の最初に消すよう依頼する。 */
    @JvmStatic
    fun requestClear(context: Context) = requestClear(context.filesDir)

    /** 依頼があれば消す。アプリの起動の最初、WebView を使う前に呼ぶ。 */
    @JvmStatic
    fun clearIfRequested(context: Context) = clearIfRequested(context.filesDir, context.dataDir)

    @VisibleForTesting
    internal fun requestClear(filesDir: File) {
        try {
            File(filesDir, MARKER).createNewFile()
        } catch (e: IOException) {
            ErrorReport.printAndWriteLog(e)
        }
    }

    @VisibleForTesting
    internal fun clearIfRequested(filesDir: File, dataDir: File) {
        val marker = File(filesDir, MARKER)
        if (!marker.exists()) return
        deleteServiceWorkerDirs(File(dataDir, WEBVIEW_DIR), SEARCH_DEPTH)
        marker.delete()
    }

    private fun deleteServiceWorkerDirs(dir: File, depth: Int) {
        val children = dir.listFiles() ?: return
        for (child in children) {
            if (!child.isDirectory) continue
            if (child.name == TARGET) {
                child.deleteRecursively()
            } else if (depth > 1) {
                deleteServiceWorkerDirs(child, depth - 1)
            }
        }
    }
}
