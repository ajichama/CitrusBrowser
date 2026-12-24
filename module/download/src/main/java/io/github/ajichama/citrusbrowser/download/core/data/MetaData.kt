/*
 * Copyright (C) 2017-2019 Hazuki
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

package io.github.ajichama.citrusbrowser.download.core.data

import android.annotation.SuppressLint
import android.content.Context
import android.os.Parcelable
import android.webkit.CookieManager
import androidx.documentfile.provider.DocumentFile
import io.github.ajichama.citrusbrowser.core.MIME_TYPE_UNKNOWN
import io.github.ajichama.citrusbrowser.core.utility.utils.getMimeType
import io.github.ajichama.citrusbrowser.download.core.downloader.downloadValidator
import io.github.ajichama.citrusbrowser.download.core.utils.*
import kotlinx.parcelize.Parcelize
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

@SuppressLint("ParcelCreator")
@Parcelize
class MetaData constructor(val name: String, val mineType: String, val size: Long, val resumable: Boolean) : Parcelable {

    companion object {

        operator fun invoke(context: Context, okHttpClient: OkHttpClient, root: DocumentFile, url: String, request: DownloadRequest, resolvedName: String? = null): MetaData {
            if (url.startsWith("http")) {
                try {
                    val httpRequest = Request.Builder()
                            .url(url)
                            .head()
                            .setCookie(CookieManager.getInstance().getCookie(url))
                            .setReferrer(request.referrer)
                            .setUserAgent(context, request.userAgent)
                            .build()

                    val client = okHttpClient.newBuilder()
                            .connectTimeout(1, TimeUnit.SECONDS)
                            .build()

                    client.newCall(httpRequest).execute().use { response ->
                        // エラーのページの種類・大きさは、保存するファイルのものではないので使わない（#167）。
                        if (!response.isSuccessful) return@use
                        var mimeType = response.mimeType
                        if (mimeType.isEmpty()) mimeType = MIME_TYPE_UNKNOWN
                        val name = resolvedName
                                ?: response.getFileName(root, url, mimeType, request.defaultExt)
                        // 版を見分ける値がなければ続きから取得できないので、取得の応答を受けた後の判断とそろえる（#101）。
                        val resumable = response.isResumable &&
                            downloadValidator(response.header("ETag"), response.header("Last-Modified")) != null
                        return MetaData(name, mimeType, response.contentLength, resumable)
                    }
                } catch (e: IOException) {
                    // Connection error
                }
            }
            val name = resolvedName ?: guessDownloadFileName(root, url, null, request.mimeType, request.defaultExt)
            return MetaData(name, mimeTypeWithoutResponse(request.mimeType, getMimeType(name)), -1, false)
        }

        operator fun invoke(info: DownloadFileInfo): MetaData {
            return MetaData(info.name, info.mimeType, info.size, info.resumable)
        }

        /** サーバーの応答から種類が分からないときの種類。ページから受け取ったもの、名前の拡張子の順に使う（#167）。 */
        internal fun mimeTypeWithoutResponse(fromPage: String?, fromName: String): String =
            fromPage?.takeIf { it.isNotBlank() && it != MIME_TYPE_UNKNOWN } ?: fromName
    }
}
