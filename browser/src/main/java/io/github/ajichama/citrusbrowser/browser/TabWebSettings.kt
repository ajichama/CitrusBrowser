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
 * 操作やサイトごとの設定（パターン）で、タブごとに変えられる WebView の設定（#59）。
 * スクリプト・画像・ユーザーエージェント（PC 版の表示）・文字の大きさ・文字コード・描画モード・ページの配色。
 */
internal data class TabWebSettings(
    val javaScript: Boolean,
    val loadImages: Boolean,
    val userAgent: String?,
    val textZoom: Int,
    val encoding: String,
    val rendering: Int,
    val webTheme: Int,
) {
    companion object {
        /**
         * タブと一緒に保存する値（#69）。前回当てた全体の値 [applied] とも、今の全体の値 [global] とも違うときだけ、
         * タブで変えたものとみなす。それ以外は null（全体の設定に従う）。
         */
        fun <T : Any> overrideOf(tab: T, applied: T?, global: T): T? = tab.takeIf { it != applied && it != global }

        /**
         * 設定の画面から戻ったときに、タブへ当てる値を決める。
         * 前回当てた全体の値 [previous] と違う項目は、タブで変えたものとして [tab] の値を残し、
         * それ以外は新しい全体の値 [global] にする。[previous] が null（まだ一度も当てていない）なら全体の値。
         */
        fun resolve(tab: TabWebSettings, previous: TabWebSettings?, global: TabWebSettings): TabWebSettings {
            if (previous == null) return global
            fun <T> pick(tabValue: T, previousValue: T, globalValue: T) = if (tabValue != previousValue) tabValue else globalValue
            return TabWebSettings(
                javaScript = pick(tab.javaScript, previous.javaScript, global.javaScript),
                loadImages = pick(tab.loadImages, previous.loadImages, global.loadImages),
                userAgent = pick(tab.userAgent, previous.userAgent, global.userAgent),
                textZoom = pick(tab.textZoom, previous.textZoom, global.textZoom),
                encoding = pick(tab.encoding, previous.encoding, global.encoding),
                rendering = pick(tab.rendering, previous.rendering, global.rendering),
                webTheme = pick(tab.webTheme, previous.webTheme, global.webTheme),
            )
        }
    }
}
