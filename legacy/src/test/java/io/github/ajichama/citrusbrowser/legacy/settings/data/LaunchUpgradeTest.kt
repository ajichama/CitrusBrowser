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
package io.github.ajichama.citrusbrowser.legacy.settings.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 版を上げて起動したときに、どの移行を行うか（#23）。前に起動した版ごとに、行う処理の組を確かめる。
 * 古い Yuzu 向けの処理（フィルタの作り直しなど）を、Yuzu 6.0.2 や CitrusBrowser から上げた利用者で再び動かさないこと。
 */
class LaunchUpgradeTest {
    private data class Plan(
        val firstLaunch: Boolean,
        val legacyUpgrade: Boolean,
        val resetFilters: Boolean,
        val updateAllFilters: Boolean,
        val moveDownloadFolder: Boolean,
        val recordVersion: Boolean,
        val upgradeUserAgents: Boolean,
    )

    private fun plan(lastLaunch: Int, versionCode: Int, prefVersion: Int = PREF_VERSION): Plan {
        val legacy = LaunchUpgrade.runsLegacyUpgrade(lastLaunch, prefVersion, PREF_VERSION)
        return Plan(
            firstLaunch = LaunchUpgrade.isFirstLaunch(lastLaunch),
            legacyUpgrade = legacy,
            // AppData と同じく、古い Yuzu 向けの3つの処理は、古い版からの更新の処理の中でだけ行う。
            resetFilters = legacy && LaunchUpgrade.resetsAdBlockFilters(lastLaunch),
            updateAllFilters = legacy && LaunchUpgrade.updatesAllFilters(lastLaunch),
            moveDownloadFolder = legacy && LaunchUpgrade.movesClassicDownloadFolder(lastLaunch),
            recordVersion = LaunchUpgrade.isNewerVersion(lastLaunch, versionCode),
            upgradeUserAgents = LaunchUpgrade.upgradesUserAgents(lastLaunch, versionCode),
        )
    }

    @Test fun firstLaunchSetsDefaultsAndRecordsTheVersionWithoutUpgrades() {
        assertEquals(Plan(firstLaunch = true, legacyUpgrade = false, resetFilters = false, updateAllFilters = false,
            moveDownloadFolder = false, recordVersion = true, upgradeUserAgents = false), plan(-1, CITRUS_1_1_0))
    }

    @Test fun updatingFromYuzu602OnlyRecordsTheVersionAndUpgradesUserAgents() {
        assertEquals(Plan(firstLaunch = false, legacyUpgrade = false, resetFilters = false, updateAllFilters = false,
            moveDownloadFolder = false, recordVersion = true, upgradeUserAgents = true),
            plan(LaunchUpgrade.YUZU_LAST_VERSION_CODE, CITRUS_1_1_0))
    }

    @Test fun updatingFromAnEarlierCitrusBrowserOnlyRecordsTheVersionAndUpgradesUserAgents() {
        assertEquals(Plan(firstLaunch = false, legacyUpgrade = false, resetFilters = false, updateAllFilters = false,
            moveDownloadFolder = false, recordVersion = true, upgradeUserAgents = true), plan(CITRUS_1_0_16, CITRUS_1_1_0))
    }

    @Test fun relaunchingTheSameOrAnOlderVersionChangesNothing() {
        val nothing = Plan(firstLaunch = false, legacyUpgrade = false, resetFilters = false, updateAllFilters = false,
            moveDownloadFolder = false, recordVersion = false, upgradeUserAgents = false)
        assertEquals(nothing, plan(CITRUS_1_1_0, CITRUS_1_1_0))
        assertEquals(nothing, plan(CITRUS_1_1_0, CITRUS_1_0_16))
    }

    @Test fun updatingFromAnOldYuzuRunsTheOldUpgradeSteps() {
        assertEquals(Plan(firstLaunch = false, legacyUpgrade = true, resetFilters = true, updateAllFilters = true,
            moveDownloadFolder = true, recordVersion = true, upgradeUserAgents = true), plan(410000, CITRUS_1_1_0, prefVersion = 1))
        assertEquals(Plan(firstLaunch = false, legacyUpgrade = true, resetFilters = false, updateAllFilters = false,
            moveDownloadFolder = true, recordVersion = true, upgradeUserAgents = true), plan(410015, CITRUS_1_1_0, prefVersion = 1))
    }

    private companion object {
        /** AppData の設定の形式の版（PREF_VERSION）。 */
        const val PREF_VERSION = 2
        const val CITRUS_1_0_16 = 1_000_016
        const val CITRUS_1_1_0 = 1_001_000
    }
}
