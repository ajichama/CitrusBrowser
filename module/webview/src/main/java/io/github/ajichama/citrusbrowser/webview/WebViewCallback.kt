/*
 * Copyright 2021 Hazuki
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

import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject
import kotlin.random.Random

internal class WebViewCallback(
    private val listener: OnWebViewListener
) {
    private val secretKey = Random.nextLong().toString(32)

    /**
     * DOMContentLoaded の通知を受ける窓口を登録する。JavaScript インターフェース（addJavascriptInterface）は使わず、
     * 文字列だけを受け取る WebMessageListener を使う。通知は主フレームからで、合言葉が一致したものだけを受け付ける。
     * 対応していない古い WebView では登録せず、onPageFinished 側の処理だけで動く。
     */
    fun install(web: WebView) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
        WebViewCompat.addWebMessageListener(web, INTERFACE_KEY, setOf("*")) { _, message, _, isMainFrame, _ ->
            // 呼び出しは UI スレッドで行われる。
            if (isMainFrame && message.data == secretKey) listener.onDomContentLoaded()
        }
    }

    /**
     * ページの始まりで差し込む。小さなページは、始まりが通知される前に読み込みが済み、DOMContentLoaded が過ぎている
     * ことがあるので、そのときはすぐに知らせる。戻ったときに残っていたページ（back/forward cache）にも差し込まれるので、
     * 1つのページで知らせるのは1回だけにする。
     * すぐに知らせるのは、利用者が開くページだけにする。新しいタブの空のページ（about:blank）などから知らせると、
     * 続けて開いたページに届き、そのページへ余分に当ててしまう。
     */
    fun createInjectScript(): String {
        return "(function() {var port = window.$INTERFACE_KEY; if (!port || port.installed) return;" +
            "port.installed = true;" +
            "var notify = function() {port.postMessage(\"$secretKey\")};" +
            "if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', notify);" +
            "else if (/^(https?|file):$/.test(location.protocol)) notify()}())"
    }

    companion object {
        const val INTERFACE_KEY = "_momo_browser_interface"

        // 始まりのユーザースクリプトを実行した印は、ページ（文書）ごとに作られる窓口に付ける。
        fun createStartScriptsMark(url: String): String =
            "(function() {${createPageCheck(url)} if (port && isPage) port.startScriptsRun = true}())"

        /** 実行するかを決めて窓口に残し、実行済みの印も付ける。間に別のページへ移ると、結果は残っていないので実行しない。 */
        fun createStartScriptsDecision(url: String): String =
            "(function() {${createPageCheck(url)} if (!port) return;" +
                "port.startScriptsNeeded = isPage && !port.startScriptsRun; if (isPage) port.startScriptsRun = true}())"

        /** [createStartScriptsDecision] の結果。窓口がなければ確かめられないので、実行する。 */
        const val START_SCRIPTS_NEEDED = "(!window.$INTERFACE_KEY || window.$INTERFACE_KEY.startScriptsNeeded === true)"

        /**
         * 終わりのユーザースクリプトを実行するかを決めて窓口に残し、実行済みの印も付ける（#185）。
         * 小さなページでは、DOMContentLoaded の通知より先に読み込みの終わりが届くので、どちらから呼んでも1回だけにする。
         * 読み込みの終わりは、続けて開いた次のページに届くことがあるので（新しいタブの空のページあてのものなど）、[url] のページかを
         * 確かめる。DOMContentLoaded はページ自身が知らせるので、[url] を渡さない。組み立ての途中のページでは、その通知を待つ。
         */
        fun createEndScriptsDecision(url: String?): String {
            val check = if (url != null) createPageCheck(url) else "var port = window.$INTERFACE_KEY, isPage = true;"
            return "(function() {$check if (!port) return;" +
                "port.endScriptsNeeded = isPage && !port.endScriptsRun && document.readyState !== 'loading';" +
                "if (port.endScriptsNeeded) port.endScriptsRun = true}())"
        }

        /** [createEndScriptsDecision] の結果。窓口がなければ DOMContentLoaded も知らされないので、実行する。 */
        const val END_SCRIPTS_NEEDED = "(!window.$INTERFACE_KEY || window.$INTERFACE_KEY.endScriptsNeeded === true)"

        /**
         * 続けて次のページが開くと、差し込みは次のページに届く（新しいタブの空のページあてのものなど）ので、[url] のページかを
         * 確かめる。ページは読み込みの間に自分のアドレスを書き換えられるので、ページを開いたときのアドレスでも比べる。
         */
        private fun createPageCheck(url: String): String =
            "var port = window.$INTERFACE_KEY, page = ${JSONObject.quote(url.substringBefore('#'))};" +
                "var entry = performance.getEntriesByType('navigation')[0];" +
                "var isPage = [location.href, entry ? entry.name : ''].some(function(address) {return address.split('#')[0] === page});"
    }

    interface OnWebViewListener {
        fun onDomContentLoaded()
    }
}
