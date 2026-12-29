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

package io.github.ajichama.citrusbrowser.ui.app

import android.annotation.SuppressLint
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.ajichama.citrusbrowser.core.utility.utils.createLanguageConfig
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import io.github.ajichama.citrusbrowser.ui.theme.ThemeData

@SuppressLint("Registered")
open class ThemeActivity : AppCompatActivity() {

    override fun attachBaseContext(newBase: Context) {
        val application = newBase.applicationContext
        if (!ThemeData.isLoaded()) {
            ThemeData.createInstance(application, PrefPool.getSharedPref(application).getString(theme_setting, ThemeData.THEME_LIGHT))
        }

        val isLightMode = isLightMode()
        val config = newBase.createLanguageConfig(AppPrefs.language.get())

        applyThemeMode(isLightMode)
        config.updateTheme(isLightMode)

        super.attachBaseContext(ContextCompat(newBase.createConfigurationContext(config), newBase))
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        setupEdgeToEdgeInsets()
    }

    override fun onResume() {
        super.onResume()
        // Android 13 以前では、ほかの画面で押し始めたキーを離しても戻らない（12 以前）か、長押しを見分けられない（13）。
        if (HeldBackKey.shared.isHeld && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ignoreBackKeyHeldOnPreviousScreen()
    }

    /** 「戻る」の長押しでこの画面が開いたとき、押したままのキーを離したことでは閉じない。次に押したときは閉じる。 */
    protected open fun ignoreBackKeyHeldOnPreviousScreen() {
        onBackPressedDispatcher.addCallback(object : OnBackPressedCallback(true) {
            /** 新しく押し始めた。 */
            override fun handleOnBackStarted(backEvent: BackEventCompat) {
                HeldBackKey.shared.isHeld = false
                remove()
            }

            override fun handleOnBackPressed() {
                remove()
                // 前の画面で離していたら、これは新しい「戻る」。
                if (HeldBackKey.shared.isHeld) HeldBackKey.shared.isHeld = false else onBackPressedDispatcher.onBackPressed()
            }
        })
    }

    // Android 15〜17 (API 35〜37) の Edge-to-Edge 強制化に伴い、システムバー・画面の切り欠き・IME の余白を適用する
    private fun setupEdgeToEdgeInsets() {
        val rootView = findViewById<View>(androidx.appcompat.R.id.action_bar_root)
            ?: findViewById<View>(android.R.id.content)
            ?: return
        ViewCompat.setOnApplyWindowInsetsListener(rootView) { view, windowInsets ->
            val bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            val cutout = windowInsets.getInsets(WindowInsetsCompat.Type.displayCutout())
            // 全画面でステータスバーを隠しているときは、上の切り欠きの横まで画面を使う。
            // 切り欠きの分を空けると、隠したステータスバーの位置に帯が残る（#75）。
            val top = if (windowInsets.isVisible(WindowInsetsCompat.Type.statusBars())) maxOf(bars.top, cutout.top) else bars.top
            view.setPadding(
                maxOf(bars.left, cutout.left),
                top,
                maxOf(bars.right, cutout.right),
                maxOf(bars.bottom, cutout.bottom),
            )
            windowInsets
        }
    }

    // フルスクリーン設定に応じてステータスバーの表示・非表示を制御する
    protected fun setStatusBarHidden(hidden: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (hidden) {
            controller.hide(WindowInsetsCompat.Type.statusBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            controller.show(WindowInsetsCompat.Type.statusBars())
        }
    }

    private fun applyThemeMode(isLightMode: Boolean) {
        val defaultMode = AppCompatDelegate.getDefaultNightMode()
        if (isLightMode) {
            if (defaultMode != AppCompatDelegate.MODE_NIGHT_NO) {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
            }
        } else {
            if (defaultMode != AppCompatDelegate.MODE_NIGHT_YES) {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
            }
        }
    }

    private fun isLightMode(): Boolean {
        return ThemeData.getInstance()?.lightTheme ?: false
    }

    private fun Configuration.updateTheme(isLightMode: Boolean) {
        val newNightMode = if (isLightMode) Configuration.UI_MODE_NIGHT_NO else Configuration.UI_MODE_NIGHT_YES

        uiMode = newNightMode or (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv())
    }

    private class ContextCompat(
        configContext: Context,
        private val baseActivityContext: Context
    ) : ContextWrapper(configContext) {

        override fun getSystemService(name: String): Any? {
            return baseActivityContext.getSystemService(name)
        }

        override fun getSystemServiceName(serviceClass: Class<*>): String? {
            return baseActivityContext.getSystemServiceName(serviceClass)
        }
    }

    companion object {
        private const val theme_setting = "theme_setting"
        private const val language = "language"
    }
}
