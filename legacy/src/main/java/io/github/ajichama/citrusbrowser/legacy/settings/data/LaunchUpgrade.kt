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

/**
 * 起動したときに、前に起動した版（[AppData] が保存する内部の版番号。初めての起動では負）と今の版から、
 * どの移行を行うかを決める（#23）。判断だけを置き、実際の処理は [AppData] が行う。
 */
object LaunchUpgrade {
    /**
     * Yuzu Browser の最後の版（6.0.2）の内部の版番号。CitrusBrowser の内部の版番号は、これより大きく保つ
     * （Yuzu から引き継いだ利用者で、古い版向けの移行を再び動かさないため）。
     */
    const val YUZU_LAST_VERSION_CODE = 410021

    /** 初めての起動（既定のボタン・メニューなどを入れる）。 */
    @JvmStatic
    fun isFirstLaunch(lastLaunch: Int): Boolean = lastLaunch < 0

    /** 古い Yuzu の版からの更新の処理を行うか。[prefVersion] は保存した設定の形式の版、[currentPrefVersion] は今の形式の版。 */
    @JvmStatic
    fun runsLegacyUpgrade(lastLaunch: Int, prefVersion: Int, currentPrefVersion: Int): Boolean =
        lastLaunch >= 0 && (lastLaunch < 410010 || prefVersion < currentPrefVersion)

    /** 広告ブロックのフィルタを作り直す（Yuzu 4.1.10 より前から）。 */
    @JvmStatic
    fun resetsAdBlockFilters(lastLaunch: Int): Boolean = lastLaunch < 410010

    /** 購読しているフィルタをすべて取り直す（Yuzu 4.1.13 以前から）。 */
    @JvmStatic
    fun updatesAllFilters(lastLaunch: Int): Boolean = lastLaunch <= 410013

    /** 古い形式のダウンロード先を、今の既定に移す（Yuzu 4.1.15 以前から）。 */
    @JvmStatic
    fun movesClassicDownloadFolder(lastLaunch: Int): Boolean = lastLaunch <= 410015

    /** 前に起動した版より新しい版で起動した（起動した版を記録し直す）。初めての起動も含む。 */
    @JvmStatic
    fun isNewerVersion(lastLaunch: Int, versionCode: Int): Boolean = versionCode > lastLaunch

    /** 版を上げたとき（初めての起動を除く）に、組み込みの UserAgent を今の値に入れ替える。 */
    @JvmStatic
    fun upgradesUserAgents(lastLaunch: Int, versionCode: Int): Boolean =
        !isFirstLaunch(lastLaunch) && isNewerVersion(lastLaunch, versionCode)
}
