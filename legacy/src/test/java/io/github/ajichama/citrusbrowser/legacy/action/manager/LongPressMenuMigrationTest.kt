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
package io.github.ajichama.citrusbrowser.legacy.action.manager

import io.github.ajichama.citrusbrowser.legacy.action.Action
import io.github.ajichama.citrusbrowser.legacy.action.SingleAction
import io.github.ajichama.citrusbrowser.legacy.action.item.CustomMenuSingleAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 版を上げたときに、保存済みの長押しメニュー（Yuzu から取り込んだものを含む）へ「画像をコピー」を足す移行（#23）。
 * 「画像の URL をコピー」の前に1つだけ足し、既にあるとき・目印が無いときは変えない。
 */
class LongPressMenuMigrationTest {
    private fun menu(vararg ids: Int): Action =
        Action("""[[${SingleAction.CUSTOM_MENU},{"0":[${ids.joinToString(",") { "[[$it,null]]" }}]}]]""")

    private fun Action.menuIds(): List<Int> = (single() as CustomMenuSingleAction).actionList.map { it.single().id }

    @Test fun insertsCopyImageBeforeCopyImageUrl() {
        val action = menu(SingleAction.LPRESS_OPEN_IMAGE, SingleAction.LPRESS_COPY_IMAGE_URL, SingleAction.LPRESS_SAVE_IMAGE)
        assertTrue(LongPressMenuMigration.insertCopyImage(action))
        assertEquals(listOf(SingleAction.LPRESS_OPEN_IMAGE, SingleAction.LPRESS_COPY_IMAGE, SingleAction.LPRESS_COPY_IMAGE_URL,
            SingleAction.LPRESS_SAVE_IMAGE), action.menuIds())
    }

    @Test fun leavesMenusThatAlreadyHaveCopyImageOrLackTheMarker() {
        val already = menu(SingleAction.LPRESS_COPY_IMAGE_URL, SingleAction.LPRESS_COPY_IMAGE)
        assertFalse(LongPressMenuMigration.insertCopyImage(already))
        assertEquals(listOf(SingleAction.LPRESS_COPY_IMAGE_URL, SingleAction.LPRESS_COPY_IMAGE), already.menuIds())

        // 利用者が「画像の URL をコピー」を外したメニューには足さない。
        val removed = menu(SingleAction.LPRESS_OPEN_IMAGE, SingleAction.LPRESS_SAVE_IMAGE)
        assertFalse(LongPressMenuMigration.insertCopyImage(removed))
        assertEquals(listOf(SingleAction.LPRESS_OPEN_IMAGE, SingleAction.LPRESS_SAVE_IMAGE), removed.menuIds())
    }
}
