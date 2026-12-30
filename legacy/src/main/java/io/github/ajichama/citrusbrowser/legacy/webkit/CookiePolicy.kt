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

package io.github.ajichama.citrusbrowser.legacy.webkit

import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs

/** Cookie を許すかを、設定の3つの項目から決める。許可の判断はここだけで行う。 */
data class CookiePolicy(
    private val accept: Boolean,
    private val acceptInPrivate: Boolean,
    private val acceptThirdParty: Boolean,
) {
    /**
     * Cookie を許すか。[private] は、プライベートモードかプライベートタブであること。
     * [site] は、サイトごとの設定で決めた値。null なら全体の設定に従う。
     */
    fun accepts(private: Boolean, site: Boolean? = null): Boolean = site ?: (accept && (!private || acceptInPrivate))

    /** ほかのサイトの Cookie も許すか。[private] と [site] の意味は [accepts] と同じ。 */
    fun acceptsThirdParty(private: Boolean, site: Boolean? = null): Boolean = site ?: (accepts(private) && acceptThirdParty)

    companion object {
        /** 今の設定の値。 */
        @JvmStatic
        fun current() = CookiePolicy(AppPrefs.accept_cookie.get(), AppPrefs.accept_cookie_private.get(), AppPrefs.accept_third_cookie.get())
    }
}
