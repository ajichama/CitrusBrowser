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
package io.github.ajichama.citrusbrowser.download.core.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** サーバーの応答から種類が分からないときに、保存するファイルの種類を何から決めるか（#167）。 */
class MetaDataTest {
    private fun type(fromPage: String?, fromName: String) = MetaData.mimeTypeWithoutResponse(fromPage, fromName)

    @Test
    fun usesTheTypeFromThePageFirst() {
        assertEquals("application/pdf", type("application/pdf", "application/octet-stream"))
        assertEquals("image/webp", type("image/webp", "image/jpeg"))
    }

    @Test
    fun usesTheExtensionWhenThePageDoesNotTellTheType() {
        for (unknown in listOf(null, "", " ", "application/octet-stream")) {
            assertEquals("application/pdf", type(unknown, "application/pdf"))
        }
        assertEquals("application/octet-stream", type(null, "application/octet-stream"))
    }
}
