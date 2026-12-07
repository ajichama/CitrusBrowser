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

package io.github.ajichama.citrusbrowser.adblock

/**
 * 広告ブロックでページ全体を遮断したときに代わりに出すページの HTML。
 * 遮断した URL とフィルタはページやフィルタの作者が決められる文字なので、必ず HTML の文字として埋め込む。
 */
internal object BlockedPageHtml {

    fun build(title: CharSequence, blockedMessage: CharSequence, uri: String, filterMessage: CharSequence, pattern: String): String =
        "<meta charset=utf-8>" +
            "<meta content=\"width=device-width,initial-scale=1,minimum-scale=1\"name=viewport>" +
            "<style>body{padding:5px 15px;background:#fafafa}body,p{text-align:center}p{margin:20px 0 0}" +
            "pre{margin:5px 0;padding:5px;background:#ddd;white-space:pre-wrap;word-break:break-all}</style>" +
            "<title>${escape(title)}</title><p>${escape(blockedMessage)}<pre>${escape(uri)}</pre>" +
            "<p>${escape(filterMessage)}<pre>${escape(pattern)}</pre>"

    fun escape(text: CharSequence): String = buildString(text.length) {
        for (c in text) {
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(c)
            }
        }
    }
}
