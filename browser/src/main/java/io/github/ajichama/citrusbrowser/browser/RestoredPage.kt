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

package io.github.ajichama.citrusbrowser.browser

/**
 * 戻る・進むで、WebView が保持していたページをそのまま表示したか（back/forward cache）の判定（#125）。
 *
 * WebView は保持していたページかどうかを知らせないので、外から見える様子での推測になる。主文書の要求が通知されない
 * 開き方（起動し直した後の復元・ポップアップ・Service Worker が扱うページ）では、新しいページも true になる（#180）。
 * 読み込みが済んでいることだけは確かなので、表示の更新のように、新しいページで行っても害のない処理にだけ使う。
 * ユーザースクリプトなどを「行わない」と決める根拠にはしない。
 */
internal object RestoredPage {
    /**
     * ページの表示の始まり（onPageStarted）で判定する。保持していたページは、読み込みが済んでいるので始まりの時点で
     * 進み具合が 100 で、主文書を要求せず、終わり（onPageFinished）は通知されない。
     * about:blank なども始まりで 100 になるが、終わりが通知されるので、http と https だけを対象にする。
     *
     * @param progress 表示の始まりでの進み具合
     * @param requestedUrl 前のページの表示の後に、最後に要求した主文書の URL（要求していなければ null）
     * @param isLastInHistory 表示したページが、履歴の最後にあるか。要求した URL と表示した URL が違うときだけ調べる
     */
    fun isRestored(url: String, progress: Int, requestedUrl: String?, isLastInHistory: () -> Boolean): Boolean {
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) return false
        // 小さなページは、始まりが通知される前に読み込みが済んで 100 になりうるので、要求の有無も見る。
        if (progress != 100) return false
        if (requestedUrl == null) return true
        if (requestedUrl.substringBefore('#') == url.substringBefore('#')) return false
        // 要求と違うページが始まるのは、転送（リダイレクト。転送先の要求は通知されない）で開いたときと、要求したページを
        // 表示しないまま戻ったときがある。新しく開いたページは履歴の最後に入り、戻ったページは最後にならない。
        return !isLastInHistory()
    }
}
