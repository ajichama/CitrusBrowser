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

package io.github.ajichama.citrusbrowser.legacy.tab.manager

/**
 * 固定したタブだけを残したときに、選ぶタブの位置を求める（#102）。
 */
object PinnedTabSelection {
    /**
     * [kept] は消す前のタブの並びで、残るタブが true。[current] は消す前に選んでいたタブの位置。
     *
     * 選んでいたタブが残れば、残ったタブの中でのその位置を返す。消えたときは、その位置より前に残ったタブの数
     * （元の位置の次に残ったタブ）を返し、末尾を超えたら最後のタブにする。タブが1つも残らなければ -1。
     */
    @JvmStatic
    fun indexAfterClear(kept: BooleanArray, current: Int): Int {
        val remaining = kept.count { it }
        if (remaining == 0) return -1
        val end = current.coerceIn(0, kept.size)
        val before = (0 until end).count { kept[it] }
        return before.coerceAtMost(remaining - 1)
    }
}
