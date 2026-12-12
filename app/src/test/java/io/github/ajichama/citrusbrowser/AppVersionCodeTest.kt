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
package io.github.ajichama.citrusbrowser

import io.github.ajichama.citrusbrowser.legacy.settings.data.LaunchUpgrade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 版を上げるときの内部の版番号（#23）。版名と「主版×1000000＋副版×1000＋修正版」で合い、Yuzu Browser の最後の版より大きいこと。
 * 合わないと、上書きの更新ができない・古い Yuzu 向けの移行が動く、などが起きる。
 */
class AppVersionCodeTest {
    @Test fun versionCodeMatchesTheVersionNameAndExceedsYuzu() {
        val parts = BuildConfig.VERSION_NAME.split('.').map { it.toInt() }
        assertEquals("版名は「主版.副版.修正版」です: ${BuildConfig.VERSION_NAME}", 3, parts.size)
        val (major, minor, patch) = parts
        assertTrue("副版・修正版は 0〜999 です: ${BuildConfig.VERSION_NAME}", minor in 0..999 && patch in 0..999)
        assertEquals("内部の版番号が版名と合いません", major * 1_000_000 + minor * 1_000 + patch, BuildConfig.VERSION_CODE)
        assertTrue("内部の版番号が Yuzu Browser の最後の版以下です", BuildConfig.VERSION_CODE > LaunchUpgrade.YUZU_LAST_VERSION_CODE)
    }
}
