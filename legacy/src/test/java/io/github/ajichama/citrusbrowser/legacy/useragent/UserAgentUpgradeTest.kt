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
package io.github.ajichama.citrusbrowser.legacy.useragent

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 版を上げたときの UserAgent の一覧の更新（#23）。組み込みの項目だけを今の値に入れ替え、
 * 利用者が足した項目と並びは変えない。
 */
class UserAgentUpgradeTest {
    @Test fun upgradeReplacesOnlyTheBuiltInEntriesAndKeepsUserEntriesAndOrder() {
        val fresh = UserAgentList().apply { init() }
        val saved = UserAgentList().apply {
            add(UserAgent("mine", "Custom/1.0"))
            fresh.forEach { add(UserAgent(it.name, "Old/${it.name}")) }
            add(UserAgent("Android", "Custom/2.0"))
        }
        saved.upgrade()

        assertEquals(listOf("mine") + fresh.map { it.name } + "Android", saved.map { it.name })
        assertEquals("利用者が足した項目が変わりました", "Custom/1.0", saved.first().useragent)
        assertEquals("名前の大文字・小文字が違う項目は、組み込みの項目ではありません", "Custom/2.0", saved.last().useragent)
        assertEquals("組み込みの項目が今の値になっていません", fresh.map { it.useragent }, saved.drop(1).dropLast(1).map { it.useragent })
    }
}
