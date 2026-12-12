/* Copyright (C) 2026 CitrusBrowser contributors. Apache License 2.0. */
package io.github.ajichama.citrusbrowser.legacy.tab.manager

import org.junit.Assert.assertEquals
import org.junit.Test

/** 固定したタブだけを残したときに選ぶタブの位置（#102）。 */
class PinnedTabSelectionTest {
    @Test fun keptCurrentTabStaysSelectedAfterEarlierTabsAreRemoved() {
        // 通常の A、固定した B・C で B を選んでいた。A が消えると B は先頭になる（#102 の例）。
        assertEquals(0, PinnedTabSelection.indexAfterClear(booleanArrayOf(false, true, true), 1))
        assertEquals(1, PinnedTabSelection.indexAfterClear(booleanArrayOf(false, true, true), 2))
        assertEquals(2, PinnedTabSelection.indexAfterClear(booleanArrayOf(true, false, true, false, true), 4))
    }

    @Test fun removedCurrentTabSelectsTheNextKeptTab() {
        // 選んでいた B が消えたら、その次に残った C を選ぶ。
        assertEquals(1, PinnedTabSelection.indexAfterClear(booleanArrayOf(true, false, true), 1))
        assertEquals(0, PinnedTabSelection.indexAfterClear(booleanArrayOf(false, false, true), 0))
    }

    @Test fun removedLastTabSelectsTheLastKeptTab() {
        assertEquals(1, PinnedTabSelection.indexAfterClear(booleanArrayOf(true, true, false), 2))
        assertEquals(0, PinnedTabSelection.indexAfterClear(booleanArrayOf(true, false, false), 2))
    }

    @Test fun noKeptTabsSelectsNothing() {
        assertEquals(-1, PinnedTabSelection.indexAfterClear(booleanArrayOf(false, false), 1))
        assertEquals(-1, PinnedTabSelection.indexAfterClear(booleanArrayOf(), 0))
    }

    @Test fun outOfRangeCurrentIsClamped() {
        // 保存した番号が壊れていても、範囲の中のタブを選ぶ。
        assertEquals(1, PinnedTabSelection.indexAfterClear(booleanArrayOf(true, true), 5))
        assertEquals(0, PinnedTabSelection.indexAfterClear(booleanArrayOf(false, true), -1))
    }
}
