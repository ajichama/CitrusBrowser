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

package io.github.ajichama.citrusbrowser.legacy.toolbar.main

import io.github.ajichama.citrusbrowser.ui.settings.container.ToolbarVisibilityContainer

/**
 * ツールバー1本を出すかどうかの判断（#145）。
 *
 * 「フルスクリーン時に隠す」などの条件は、操作でバーを出し消ししても設定のまま残す。条件で隠れているバーを
 * 操作で出したときは、そのとき隠していた条件だけを、その条件が終わるまで（全画面なら全画面をやめるまで）無視する。
 */
class ToolbarDisplay(private val setting: ToolbarVisibilityContainer) {
    private var ignored = 0

    /** [hiding] は、いま成り立っている「隠す」条件のビット。 */
    fun shouldShow(hiding: Int): Boolean {
        // 「読み込み後に隠す」は、読み込みのたびに終わる条件なので、次のページでも出したままにする。
        ignored = ignored and (hiding or ToolbarVisibilityContainer.HIDE_WHEN_END_LOADING)
        return setting.isVisible && hiding and ignored.inv() == 0
    }

    /** 操作で出し消しする。[shown] は今出ているか。 */
    fun toggle(shown: Boolean, hiding: Int) {
        setting.isVisible = !shown
        ignored = if (shown) 0 else hiding
    }

    /** 設定を読み直したときは、設定どおりの表示へ戻す。 */
    fun reset() {
        ignored = 0
    }
}
