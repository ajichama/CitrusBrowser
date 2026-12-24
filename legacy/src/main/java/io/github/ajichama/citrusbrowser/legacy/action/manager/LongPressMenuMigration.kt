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

import android.content.Context
import io.github.ajichama.citrusbrowser.legacy.action.Action
import io.github.ajichama.citrusbrowser.legacy.action.ActionList
import io.github.ajichama.citrusbrowser.legacy.action.SingleAction
import io.github.ajichama.citrusbrowser.legacy.action.item.CustomMenuSingleAction

/**
 * 保存済みの長押しメニュー（Yuzu Browser から取り込んだものを含む）を直す。
 * - 後から加えた項目（画像をコピー）を足す。
 * - 登録のある操作の後ろに足されてしまった、既定の独自メニューを外す（#144）。
 * それぞれ1回だけ行い、利用者がその後で変えても戻さない。設定を取り込んだときは、もう一度だけ行う。
 */
object LongPressMenuMigration {
    private const val PREFS = "long_press_menu_migration"
    private const val KEY_COPY_IMAGE = "copy_image_added"
    private const val KEY_APPENDED_DEFAULT = "appended_default_removed"

    /** 既定のメニューに後の版で加えた項目。版による違いはこの2つの有無だけなので、除いて比べる。 */
    private val ADDED_LATER = setOf(SingleAction.LPRESS_OPEN_PRIVATE, SingleAction.LPRESS_COPY_IMAGE)

    @JvmStatic
    fun migrate(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val addsCopyImage = !prefs.getBoolean(KEY_COPY_IMAGE, false)
        val removesDefault = !prefs.getBoolean(KEY_APPENDED_DEFAULT, false)
        if (!addsCopyImage && !removesDefault) return
        val manager = LongPressActionManager.getInstance(context)
        var changed = false
        if (removesDefault) {
            changed = removeAppendedDefault(manager.link.action, DefaultActions.LONG_PRESS_LINK) or
                removeAppendedDefault(manager.image.action, DefaultActions.LONG_PRESS_IMAGE) or
                removeAppendedDefault(manager.image_link.action, DefaultActions.LONG_PRESS_IMAGE_LINK)
        }
        if (addsCopyImage) {
            changed = insertCopyImage(manager.image.action) or insertCopyImage(manager.image_link.action) or changed
        }
        // 保存できなかったときは、次の起動でやり直す。
        if (changed && !manager.save(context)) return
        prefs.edit().putBoolean(KEY_COPY_IMAGE, true).putBoolean(KEY_APPENDED_DEFAULT, true).apply()
    }

    /** 設定の取り込み後に、次の起動でもう一度直すようにする。 */
    @JvmStatic
    fun resetAfterImport(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(KEY_COPY_IMAGE).remove(KEY_APPENDED_DEFAULT).apply()
    }

    /** 独自メニューに「画像の URL をコピー」があり「画像をコピー」がなければ、その前に足す。足したら true。 */
    fun insertCopyImage(action: Action): Boolean {
        var changed = false
        action.filterIsInstance<CustomMenuSingleAction>().forEach { menu ->
            val list: ActionList = menu.actionList
            if (list.any { it.hasId(SingleAction.LPRESS_COPY_IMAGE) }) return@forEach
            val index = list.indexOfFirst { it.hasId(SingleAction.LPRESS_COPY_IMAGE_URL) }
            if (index < 0) return@forEach
            list.add(index, Action(SingleAction.makeInstance(SingleAction.LPRESS_COPY_IMAGE)))
            changed = true
        }
        return changed
    }

    /**
     * 独自メニューが2つ以上あり、最後のものが既定のメニュー [defaults] のままなら外す。外したら true。
     * 1つの操作に独自メニューが2つあると、メニューが重なって出る（#144）。
     */
    fun removeAppendedDefault(action: Action, defaults: IntArray): Boolean {
        var changed = false
        while (action.count { it is CustomMenuSingleAction } > 1) {
            val last = action.last() as? CustomMenuSingleAction ?: break
            if (!last.isDefault(defaults)) break
            action.removeAt(action.lastIndex)
            changed = true
        }
        return changed
    }

    private fun CustomMenuSingleAction.isDefault(defaults: IntArray): Boolean =
        actionList.map { it.singleOrNull()?.id }.filterNot { it in ADDED_LATER } == defaults.filterNot { it in ADDED_LATER }

    private fun Action.hasId(id: Int) = any { it.id == id }
}
