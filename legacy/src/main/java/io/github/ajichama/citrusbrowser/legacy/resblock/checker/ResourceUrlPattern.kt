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

package io.github.ajichama.citrusbrowser.legacy.resblock.checker

/**
 * リソース割り込みの URL の照合。書いた文字列が URL のどこかにあれば一致し、`*` は任意の文字列（空を含む）に一致する（#70）。
 */
internal object ResourceUrlPattern {
    fun matches(pattern: String, url: String): Boolean {
        var from = 0
        for (part in pattern.split('*')) {
            val found = url.indexOf(part, from)
            if (found < 0) return false
            from = found + part.length
        }
        return true
    }
}
