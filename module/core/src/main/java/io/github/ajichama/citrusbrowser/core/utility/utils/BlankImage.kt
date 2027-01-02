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

package io.github.ajichama.citrusbrowser.core.utility.utils

import android.webkit.WebResourceResponse

/**
 * 止めた画像の代わりにページへ渡す、何も描かない画像。
 *
 * 幅だけを決めて高さを画像の形に合わせるページでは、正方形の画像を渡すと縦にも広がり、元より大きな空間が残る（#237）。
 * 高さを 0 にすると、合わせる形（縦横の比）がなくなるので、ページが幅か高さの一方だけを決めても、もう一方は広がらない。
 * 比のある細長い画像では、高さだけを決めたページで横に長く伸びる。幅も 0 にすると、読めなかった画像として扱われる。
 */
object BlankImage {
    private val svg = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"1\" height=\"0\"/>".toByteArray()

    /** 応答は1回しか読めないので、毎回新しく作る。 */
    fun response(): WebResourceResponse = WebResourceResponse("image/svg+xml", "UTF-8", svg.inputStream())
}
