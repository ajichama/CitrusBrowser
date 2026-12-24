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
import io.github.ajichama.citrusbrowser.legacy.action.ActionList
import io.github.ajichama.citrusbrowser.legacy.action.SingleAction
import io.github.ajichama.citrusbrowser.legacy.action.item.CustomMenuSingleAction
import io.github.ajichama.citrusbrowser.legacy.action.item.FinishSingleAction

/**
 * 初めての起動で入れる、ボタン・メニュー・長押しなどの既定の操作。
 * 起動した版の記録だけが無く、操作は保存されていることがあるので、すでに登録のある操作には足さない（#144）。
 */
object DefaultActions {
    /** リンクの長押しのメニュー */
    @JvmField
    val LONG_PRESS_LINK = intArrayOf(
        SingleAction.LPRESS_OPEN,
        SingleAction.LPRESS_OPEN_NEW,
        SingleAction.LPRESS_OPEN_BG,
        SingleAction.LPRESS_OPEN_PRIVATE,
        SingleAction.LPRESS_SHARE,
        SingleAction.LPRESS_OPEN_OTHERS,
        SingleAction.LPRESS_COPY_URL,
        SingleAction.LPRESS_COPY_LINK_TEXT,
        SingleAction.LPRESS_SAVE_PAGE,
        SingleAction.LPRESS_SAVE_PAGE_AS,
        SingleAction.LPRESS_PATTERN_MATCH,
        SingleAction.LPRESS_ADD_BLACK_LIST,
        SingleAction.LPRESS_ADD_WHITE_LIST,
    )

    /** 画像の長押しのメニュー */
    @JvmField
    val LONG_PRESS_IMAGE = intArrayOf(
        SingleAction.LPRESS_OPEN_IMAGE,
        SingleAction.LPRESS_OPEN_IMAGE_NEW,
        SingleAction.LPRESS_OPEN_IMAGE_BG,
        SingleAction.LPRESS_SHARE_IMAGE,
        SingleAction.LPRESS_SHARE_IMAGE_URL,
        SingleAction.LPRESS_OPEN_IMAGE_OTHERS,
        SingleAction.LPRESS_COPY_IMAGE,
        SingleAction.LPRESS_COPY_IMAGE_URL,
        SingleAction.LPRESS_SAVE_IMAGE,
        SingleAction.LPRESS_SAVE_IMAGE_AS,
        SingleAction.LPRESS_GOOGLE_IMAGE_SEARCH,
        SingleAction.LPRESS_PATTERN_MATCH,
        SingleAction.LPRESS_ADD_IMAGE_BLACK_LIST,
        SingleAction.LPRESS_ADD_IMAGE_WHITE_LIST,
    )

    /** リンクの付いた画像の長押しのメニュー */
    @JvmField
    val LONG_PRESS_IMAGE_LINK = intArrayOf(
        SingleAction.LPRESS_OPEN,
        SingleAction.LPRESS_OPEN_NEW,
        SingleAction.LPRESS_OPEN_BG,
        SingleAction.LPRESS_OPEN_PRIVATE,
        SingleAction.LPRESS_SHARE,
        SingleAction.LPRESS_OPEN_OTHERS,
        SingleAction.LPRESS_COPY_URL,
        SingleAction.LPRESS_SAVE_PAGE_AS,
        SingleAction.LPRESS_ADD_BLACK_LIST,
        SingleAction.LPRESS_ADD_WHITE_LIST,
        SingleAction.LPRESS_OPEN_IMAGE,
        SingleAction.LPRESS_OPEN_IMAGE_NEW,
        SingleAction.LPRESS_OPEN_IMAGE_BG,
        SingleAction.LPRESS_SHARE_IMAGE,
        SingleAction.LPRESS_SHARE_IMAGE_URL,
        SingleAction.LPRESS_OPEN_IMAGE_OTHERS,
        SingleAction.LPRESS_COPY_IMAGE,
        SingleAction.LPRESS_COPY_IMAGE_URL,
        SingleAction.LPRESS_SAVE_IMAGE,
        SingleAction.LPRESS_SAVE_IMAGE_AS,
        SingleAction.LPRESS_GOOGLE_IMAGE_SEARCH,
        SingleAction.LPRESS_PATTERN_MATCH,
        SingleAction.LPRESS_ADD_IMAGE_BLACK_LIST,
        SingleAction.LPRESS_ADD_IMAGE_WHITE_LIST,
    )

    private val MAIN_MENU = intArrayOf(
        SingleAction.GO_HOME,
        SingleAction.SHOW_BOOKMARK,
        SingleAction.SHOW_HISTORY,
        SingleAction.SHOW_DOWNLOADS,
        SingleAction.RESTORE_TAB,
        SingleAction.NEW_PRIVATE_TAB,
        SingleAction.SHARE_WEB,
        SingleAction.FIND_ON_PAGE,
        SingleAction.PAGE_TOOLS,
        SingleAction.READ_IT_LATER,
        SingleAction.READ_IT_LATER_LIST,
        SingleAction.READER_MODE,
        SingleAction.ALL_ACTION,
        SingleAction.SHOW_SETTINGS,
    )

    @JvmStatic
    fun fill(manager: SoftButtonActionManager) = fill(manager.btn_url_center.press, SingleAction.SHOW_SEARCHBOX)

    @JvmStatic
    fun fill(manager: SoftButtonActionArrayManager) {
        fill(manager.btn_tab_right) { add(SingleAction.makeInstance(SingleAction.NEW_TAB)) }
        fill(manager.btn_url_left) { add(SingleAction.makeInstance(SingleAction.ADD_BOOKMARK)) }
        fill(manager.btn_url_right) { add(SingleAction.makeInstance(SingleAction.WEB_RELOAD_STOP)) }
    }

    @JvmStatic
    fun fill(manager: HardButtonActionManager) {
        fill(manager.back_press.action, SingleAction.GO_BACK)
        fill(manager.search_press.action, SingleAction.FIND_ON_PAGE)
    }

    @JvmStatic
    fun fill(manager: ToolbarActionManager) = fill(manager.custombar1) {
        add(SingleAction.makeInstance(SingleAction.GO_BACK))
        add(SingleAction.makeInstance(SingleAction.GO_FORWARD))
        add(SingleAction.makeInstance(SingleAction.SHOW_BOOKMARK), SingleAction.makeInstance(SingleAction.SHOW_HISTORY))
        add(SingleAction.makeInstance(SingleAction.TAB_LIST))
        add(SingleAction.makeInstance(SingleAction.OPEN_OPTIONS_MENU))
    }

    /** クイックコントロールは有効にしてすぐ使えるよう、既定の項目を入れておく（#36） */
    @JvmStatic
    fun fill(manager: QuickControlActionManager) {
        if (manager.isEmpty) manager.setDefaultItems()
    }

    @JvmStatic
    fun fill(manager: TabActionManager) = fill(manager.tab_press.action, SingleAction.CLOSE_TAB)

    @JvmStatic
    fun fill(manager: MenuActionManager) {
        val list: ActionList = manager.browser_activity.list
        if (list.isNotEmpty()) return
        MAIN_MENU.forEach { list.add(SingleAction.makeInstance(it)) }
        list.add(FinishSingleAction(SingleAction.FINISH, true, false))
    }

    @JvmStatic
    fun fill(manager: LongPressActionManager) {
        fillMenu(manager.link.action, LONG_PRESS_LINK)
        fillMenu(manager.image.action, LONG_PRESS_IMAGE)
        fillMenu(manager.image_link.action, LONG_PRESS_IMAGE_LINK)
    }

    private fun fill(action: Action, id: Int) {
        if (action.isEmpty()) action.add(SingleAction.makeInstance(id))
    }

    private inline fun fill(file: SoftButtonActionArrayFile, defaults: SoftButtonActionArrayFile.() -> Unit) {
        if (file.list.isEmpty()) file.defaults()
    }

    private fun fillMenu(action: Action, ids: IntArray) {
        if (action.isNotEmpty()) return
        val menu = SingleAction.makeInstance(SingleAction.CUSTOM_MENU) as CustomMenuSingleAction
        ids.forEach { menu.actionList.add(SingleAction.makeInstance(it)) }
        action.add(menu)
    }
}
