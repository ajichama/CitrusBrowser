/*
 * Copyright (C) 2017-2019 Hazuki
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.github.ajichama.citrusbrowser.browser.view

import android.content.Context
import android.content.res.Configuration
import android.view.MotionEvent
import android.view.View
import io.github.ajichama.citrusbrowser.browser.databinding.BrowserActivityBinding
import io.github.ajichama.citrusbrowser.browser.manager.BrowserToolbarManager
import io.github.ajichama.citrusbrowser.legacy.action.manager.ActionController
import io.github.ajichama.citrusbrowser.legacy.action.manager.ActionIconManager
import io.github.ajichama.citrusbrowser.legacy.action.manager.TabActionManager
import io.github.ajichama.citrusbrowser.legacy.browser.BrowserController
import io.github.ajichama.citrusbrowser.legacy.tab.manager.MainTabData
import io.github.ajichama.citrusbrowser.legacy.toolbar.main.RequestCallback
import io.github.ajichama.citrusbrowser.legacy.utils.view.tab.TabLayout
import io.github.ajichama.citrusbrowser.ui.settings.container.ToolbarVisibilityContainer

class Toolbar(
    context: Context,
    binding: BrowserActivityBinding,
    private val controller: BrowserController,
    private val actionController: ActionController,
    iconManager: ActionIconManager
) : BrowserToolbarManager(context, binding, actionController, iconManager, object : RequestCallback {
    override fun hidingConditions(visibility: ToolbarVisibilityContainer, tabData: MainTabData?, config: Configuration?): Int {
        var hiding = 0
        if (visibility.isHideWhenFullscreen && controller.isFullscreenMode)
            hiding = hiding or ToolbarVisibilityContainer.HIDE_WHEN_FULLSCREEN

        val orientation = (config ?: controller.resourcesByInfo.configuration).orientation
        if (visibility.isHideWhenPortrait && orientation == Configuration.ORIENTATION_PORTRAIT)
            hiding = hiding or ToolbarVisibilityContainer.HIDE_WHEN_PORTRAIT

        if (visibility.isHideWhenLandscape && orientation == Configuration.ORIENTATION_LANDSCAPE)
            hiding = hiding or ToolbarVisibilityContainer.HIDE_WHEN_LANDSCAPE

        if (visibility.isHideWhenLayoutShrink && controller.isImeShown)
            hiding = hiding or ToolbarVisibilityContainer.HIDE_WHEN_LAYOUT_SHRINK

        val tab = tabData ?: controller.currentTabData
        if (visibility.isHideWhenEndLoading && tab != null && !tab.isInPageLoad)
            hiding = hiding or ToolbarVisibilityContainer.HIDE_WHEN_END_LOADING

        return hiding
    }
}), TabLayout.OnTabClickListener {

    private val tabActionManager = TabActionManager.getInstance(controller.applicationContextInfo)
    private val targetInfoCache = ActionController.TargetInfo()

    init {
        setOnTabClickListener(this)
    }

    override fun onTabTouch(v: View?, ev: MotionEvent?, id: Int, selected: Boolean) = false

    override fun onTabDoubleClick(id: Int) {
        targetInfoCache.target = id
        actionController.run(tabActionManager.tab_press.action, targetInfoCache)
    }

    override fun onTabChangeClick(from: Int, to: Int) {
        controller.setCurrentTab(to)
    }

    override fun onTabLongClick(id: Int) {
        targetInfoCache.target = id
        actionController.run(tabActionManager.tab_lpress.action, targetInfoCache)
    }

    override fun onChangeCurrentTab(from: Int, to: Int) {
        val fromTab = controller.getTabOrNull(from)
        val toTab = controller.getTabOrNull(to)

        val res = controller.resourcesByInfo
        val theme = controller.themeByInfo

        fromTab?.onMoveTabToBackground(res, theme)
        toTab?.onMoveTabToForeground(res, theme)
    }

    override fun onTabSwipeUp(id: Int) {
        targetInfoCache.target = id
        actionController.run(tabActionManager.tab_up.action, targetInfoCache)
    }

    override fun onTabSwipeDown(id: Int) {
        targetInfoCache.target = id
        actionController.run(tabActionManager.tab_down.action, targetInfoCache)
    }
}
