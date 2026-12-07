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

package io.github.ajichama.citrusbrowser.legacy.reader

import org.junit.Assert.assertSame
import org.junit.Test
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext

/**
 * リーダーモードの取得処理を読み込んでも、アプリ全体の既定の TLS の設定（証明書の確認）が変わらないこと。
 * 以前は読み込んだ時点で、証明書を確かめない設定をプロセス全体の既定にしていた。
 */
class ReaderTlsDefaultsTest {

    @Test
    fun loadingReaderFetcherKeepsDefaultTlsSettings() {
        val context = SSLContext.getDefault()
        val factory = HttpsURLConnection.getDefaultSSLSocketFactory()

        Class.forName(FETCHER, true, javaClass.classLoader)

        assertSame("リーダーの取得処理が、既定の TLS の設定を置き換えています", context, SSLContext.getDefault())
        assertSame("リーダーの取得処理が、HTTPS の既定の接続の設定を置き換えています", factory, HttpsURLConnection.getDefaultSSLSocketFactory())
    }

    private companion object {
        const val FETCHER = "io.github.ajichama.citrusbrowser.legacy.reader.snacktory.HtmlFetcher"
    }
}
