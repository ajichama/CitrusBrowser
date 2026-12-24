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

package io.github.ajichama.citrusbrowser.legacy.toolbar.main

import android.content.Context
import android.content.res.Configuration
import android.view.View
import io.github.ajichama.citrusbrowser.legacy.tab.manager.MainTabData
import io.github.ajichama.citrusbrowser.legacy.toolbar.AbstractToolbar
import io.github.ajichama.citrusbrowser.ui.settings.container.ToolbarContainer

abstract class ToolbarBase(context: Context, preference: ToolbarContainer, request_callback: RequestCallback) : AbstractToolbar(context) {
    val toolbarPreferences: ToolbarContainer = preference
    protected val mRequestCallback: RequestCallback = request_callback

    private val display = ToolbarDisplay(preference.visibility)

    open fun onPreferenceReset() {
        display.reset()
        updateVisibility(null)
    }

    open fun onFullscreenChanged(isFullscreen: Boolean) {
        updateVisibility(null)
    }

    open fun notifyChangeWebState(data: MainTabData?) {
        if (data != null) updateVisibility(data)
    }

    open fun resetToolBar() {

    }

    fun toggleVisibility() {
        display.toggle(visibility == View.VISIBLE, mRequestCallback.hidingConditions(toolbarPreferences.visibility, null))
        updateVisibility(null)
    }

    fun onActivityConfigurationChanged(newConfig: Configuration) {
        updateVisibility(null, newConfig)
    }

    private fun updateVisibility(data: MainTabData?, config: Configuration? = null) {
        val hiding = mRequestCallback.hidingConditions(toolbarPreferences.visibility, data, config)
        visibility = if (display.shouldShow(hiding)) View.VISIBLE else View.GONE
    }
}
