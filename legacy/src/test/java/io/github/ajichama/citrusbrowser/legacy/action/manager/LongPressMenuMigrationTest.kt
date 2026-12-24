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
 * 登録のある操作の後ろに足されてしまった既定の独自メニューを外す移行（#144）も確かめる。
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

    private val own = listOf(SingleAction.LPRESS_OPEN, SingleAction.LPRESS_OPEN_IMAGE, SingleAction.LPRESS_SAVE_IMAGE)

    private fun menus(vararg menus: List<Int>) = Action(menus.joinToString(",", "[", "]") { menu(*it.toIntArray()).toJsonString()!!.drop(1).dropLast(1) })

    private fun Action.allMenuIds() = map { menu -> (menu as CustomMenuSingleAction).actionList.map { it.single().id } }

    /** 既定のメニューは版で違う。Yuzu には「プライベートタブで開く」「画像をコピー」が、1.0.1 までは前者が無い（#144）。 */
    @Test fun removesDefaultMenuOfEveryVersionAppendedToOwnMenu() {
        val now = DefaultActions.LONG_PRESS_IMAGE_LINK.toList()
        val before102 = now - SingleAction.LPRESS_OPEN_PRIVATE
        val yuzu = before102 - SingleAction.LPRESS_COPY_IMAGE
        for (defaults in listOf(now, before102, yuzu)) {
            val action = menus(own, defaults)
            assertTrue(LongPressMenuMigration.removeAppendedDefault(action, DefaultActions.LONG_PRESS_IMAGE_LINK))
            assertEquals(listOf(own), action.allMenuIds())
        }
        // 何度も足されたものと、既定のメニューだけが重なったものは、1つにする。
        val repeated = menus(own, now, now)
        assertTrue(LongPressMenuMigration.removeAppendedDefault(repeated, DefaultActions.LONG_PRESS_IMAGE_LINK))
        assertEquals(listOf(own), repeated.allMenuIds())
        val twice = menus(yuzu, now)
        assertTrue(LongPressMenuMigration.removeAppendedDefault(twice, DefaultActions.LONG_PRESS_IMAGE_LINK))
        assertEquals(listOf(yuzu), twice.allMenuIds())
    }

    @Test fun keepsMenusThatAreNotAnAppendedDefault() {
        val now = DefaultActions.LONG_PRESS_IMAGE_LINK.toList()
        // 1つだけ・利用者が作った2つ・既定のメニューが先のものは、そのまま残す。
        for (menus in listOf(listOf(now), listOf(own), listOf(own, own.reversed()), listOf(now, own), listOf(own, now.drop(1)))) {
            val action = menus(*menus.toTypedArray())
            assertFalse(LongPressMenuMigration.removeAppendedDefault(action, DefaultActions.LONG_PRESS_IMAGE_LINK))
            assertEquals(menus, action.allMenuIds())
        }
        // 独自メニューでない操作の後ろの既定のメニューは、選んで並べたものと見分けられないので残す。
        val single = Action(SingleAction.makeInstance(SingleAction.LPRESS_OPEN)).apply { addAll(menus(now)) }
        assertFalse(LongPressMenuMigration.removeAppendedDefault(single, DefaultActions.LONG_PRESS_IMAGE_LINK))
        assertEquals(2, single.size)
    }
}
