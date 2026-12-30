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

package io.github.ajichama.citrusbrowser.search.repository

import android.content.Context
import io.github.ajichama.citrusbrowser.search.model.provider.SearchSettings
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs

/**
 * 「貼り付けて移動」・選んだ文字の検索・ほかのアプリからの検索は、検索エンジンの一覧ではなく、設定の search_url を使う。
 * 一覧を書き換えたときに search_url が古いまま残らないよう、一覧で選ばれている検索エンジンに合わせる（#209）。
 */
object SelectedSearchUrl {
    /** 一覧で選ばれている検索エンジンの URL。選んだものが一覧にないときは、検索の画面と同じく先頭。一覧が空なら null。 */
    fun of(settings: SearchSettings): String? =
        (settings.items.firstOrNull { it.id == settings.selectedId } ?: settings.items.firstOrNull())?.url

    fun apply(context: Context, settings: SearchSettings) {
        val url = of(settings) ?: return
        if (url == AppPrefs.search_url.get()) return
        AppPrefs.search_url.set(url)
        AppPrefs.commit(context, AppPrefs.search_url)
    }
}
