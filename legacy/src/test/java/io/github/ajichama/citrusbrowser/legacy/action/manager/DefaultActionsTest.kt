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
import org.junit.Assert.assertTrue
import org.junit.Test

/** 初めての起動で入れる既定の操作が、すでに登録のある操作に足されないこと（#144）。 */
class DefaultActionsTest {
    private val softButton = SoftButtonActionManager()
    private val softButtonArray = SoftButtonActionArrayManager()
    private val hardButton = HardButtonActionManager()
    private val toolbar = ToolbarActionManager()
    private val quickControl = QuickControlActionManager()
    private val tab = TabActionManager()
    private val menu = MenuActionManager()
    private val longPress = LongPressActionManager()

    private fun fillAll() {
        DefaultActions.fill(softButton)
        DefaultActions.fill(softButtonArray)
        DefaultActions.fill(hardButton)
        DefaultActions.fill(toolbar)
        DefaultActions.fill(quickControl)
        DefaultActions.fill(tab)
        DefaultActions.fill(menu)
        DefaultActions.fill(longPress)
    }

    /** 登録の数。操作の名前と、その場所に並ぶ操作の数。 */
    private fun counts() = mapOf(
        "URL 欄" to softButton.btn_url_center.press.size,
        "タブバーの右" to softButtonArray.btn_tab_right.list.size,
        "URL 欄の左" to softButtonArray.btn_url_left.list.size,
        "URL 欄の右" to softButtonArray.btn_url_right.list.size,
        "戻るキー" to hardButton.back_press.action.size,
        "検索キー" to hardButton.search_press.action.size,
        "カスタムバー" to toolbar.custombar1.list.size,
        "クイックコントロール 1" to quickControl.level1.list.size,
        "クイックコントロール 2" to quickControl.level2.list.size,
        "タブを押したとき" to tab.tab_press.action.size,
        "メインメニュー" to menu.browser_activity.list.size,
        "長押し（リンク）" to longPress.link.action.size,
        "長押し（画像）" to longPress.image.action.size,
        "長押し（画像リンク）" to longPress.image_link.action.size,
    )

    @Test fun fillsEveryEmptyAction() {
        fillAll()
        assertEquals(mapOf(
            "URL 欄" to 1, "タブバーの右" to 1, "URL 欄の左" to 1, "URL 欄の右" to 1, "戻るキー" to 1, "検索キー" to 1,
            "カスタムバー" to 5, "クイックコントロール 1" to 4, "クイックコントロール 2" to 5, "タブを押したとき" to 1,
            "メインメニュー" to 15, "長押し（リンク）" to 1, "長押し（画像）" to 1, "長押し（画像リンク）" to 1,
        ), counts())
        val link = longPress.link.action.single() as CustomMenuSingleAction
        assertEquals(DefaultActions.LONG_PRESS_LINK.toList(), link.actionList.map { it.single().id })
    }

    @Test fun secondFillAddsNothing() {
        fillAll()
        val once = counts()
        fillAll()
        assertEquals(once, counts())
    }

    @Test fun keepsActionsChosenByTheUser() {
        val own = """[[${SingleAction.CUSTOM_MENU},{"0":[[[${SingleAction.LPRESS_OPEN},null]]]}]]"""
        longPress.image_link.action = Action(own)
        quickControl.level3.list.add(SingleAction.makeInstance(SingleAction.GO_HOME))
        fillAll()
        assertEquals(own, longPress.image_link.action.toJsonString())
        assertTrue("自分で選んだクイックコントロールの項目が置き換わっています",
            quickControl.level1.list.isEmpty() && quickControl.level3.list.single().single().id == SingleAction.GO_HOME)
        assertEquals("登録の無い操作には、既定の操作を入れる", 1, longPress.link.action.size)
    }
}
