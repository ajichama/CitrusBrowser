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
import android.view.Gravity
import android.view.LayoutInflater
import io.github.ajichama.citrusbrowser.core.utility.extensions.convertDpToPx
import io.github.ajichama.citrusbrowser.legacy.R
import io.github.ajichama.citrusbrowser.legacy.action.manager.ActionController
import io.github.ajichama.citrusbrowser.legacy.action.manager.ActionIconManager
import io.github.ajichama.citrusbrowser.legacy.action.manager.SoftButtonActionArrayManager
import io.github.ajichama.citrusbrowser.legacy.action.manager.SoftButtonActionManager
import io.github.ajichama.citrusbrowser.legacy.tab.PrivateTabMark
import io.github.ajichama.citrusbrowser.legacy.tab.manager.MainTabData
import io.github.ajichama.citrusbrowser.legacy.toolbar.ButtonToolbarController
import io.github.ajichama.citrusbrowser.legacy.utils.view.swipebutton.SwipeTextButton
import io.github.ajichama.citrusbrowser.ui.extensions.decodePunyCodeUrl
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import io.github.ajichama.citrusbrowser.ui.theme.ThemeData

abstract class UrlBarBase(context: Context, controller: ActionController, iconManager: ActionIconManager, layout: Int, request_callback: RequestCallback) : ToolbarBase(context, AppPrefs.toolbar_url, request_callback) {
    private val mLeftButtonController: ButtonToolbarController
    private val mRightButtonController: ButtonToolbarController
    protected val centerUrlButton: SwipeTextButton

    init {
        LayoutInflater.from(context).inflate(layout, this)
        val toolbarSizeY = context.convertDpToPx(AppPrefs.toolbar_url.size.get())

        val softbtnManager = SoftButtonActionManager.getInstance(context)

        mLeftButtonController = ButtonToolbarController(findViewById(R.id.leftLinearLayout), controller, iconManager, toolbarSizeY)
        mRightButtonController = ButtonToolbarController(findViewById(R.id.rightLinearLayout), controller, iconManager, toolbarSizeY)

        centerUrlButton = findViewById(R.id.centerUrlButton)

        centerUrlButton.setActionData(softbtnManager.btn_url_center, controller, iconManager)
        ButtonToolbarController.settingButtonSize(centerUrlButton, toolbarSizeY)

        addButtons()
    }

    override fun onPreferenceReset() {
        super.onPreferenceReset()
        addButtons()

        centerUrlButton.notifyChangeState()
        centerUrlButton.setSense(AppPrefs.swipebtn_sensitivity.get())
        centerUrlButton.textSize = AppPrefs.toolbar_text_size_url.get().toFloat()
    }

    override fun applyTheme(themeData: ThemeData?) {
        super.applyTheme(themeData)
        applyTheme(mLeftButtonController)
        applyTheme(mRightButtonController)
    }

    private fun addButtons() {
        val manager = SoftButtonActionArrayManager.getInstance(context)
        mLeftButtonController.addButtons(manager.btn_url_left.list)
        mRightButtonController.addButtons(manager.btn_url_right.list)
        onThemeChanged(ThemeData.getInstance())// TODO
    }

    override fun notifyChangeWebState(data: MainTabData?) {
        super.notifyChangeWebState(data)
        mLeftButtonController.notifyChangeState()
        mRightButtonController.notifyChangeState()
        centerUrlButton.notifyChangeState()

        if (data != null)
            changeTitle(data)
    }

    override fun resetToolBar() {
        mLeftButtonController.resetIcon()
        mRightButtonController.resetIcon()
    }

    fun changeTitle(data: MainTabData) {
        // プライベートタブは、アドレス欄の先頭に印を付けて見分けられるようにする（#15）。
        fun marked(text: String): CharSequence = if (data.mWebView.isPrivate) PrivateTabMark.prepend(context, text) else text
        //need post Runnable?
        post {
            if (!AppPrefs.toolbar_always_show_url.get() && data.title != null && !data.isInPageLoad) {
                centerUrlButton.run {
                    setTypeUrl(false)
                    text = marked(data.title.orEmpty())
                    gravity = Gravity.CENTER_HORIZONTAL or Gravity.CENTER_VERTICAL
                }
            } else {
                centerUrlButton.run {
                    setTypeUrl(true)
                    text = marked(data.url.decodePunyCodeUrl().orEmpty())
                    gravity = Gravity.START or Gravity.CENTER_VERTICAL
                }
            }
        }
    }

}
