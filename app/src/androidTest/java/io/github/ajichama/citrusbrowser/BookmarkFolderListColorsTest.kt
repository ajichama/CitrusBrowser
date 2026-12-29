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

package io.github.ajichama.citrusbrowser

import android.app.Activity
import android.content.res.Configuration
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.bookmark.item.BookmarkFolder
import io.github.ajichama.citrusbrowser.bookmark.repository.BookmarkManager
import io.github.ajichama.citrusbrowser.bookmark.view.BookmarkFoldersDialog
import io.github.ajichama.citrusbrowser.legacy.settings.activity.MainSettingsActivity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import io.github.ajichama.citrusbrowser.ui.R as UiR

/**
 * ブックマークのフォルダを選ぶ一覧の文字が、画面のテーマに合う色で出ることを確かめる（#193）。
 * 暗いテーマでは明るい文字、明るいテーマでは暗い文字になる。
 */
@RunWith(AndroidJUnit4::class)
class BookmarkFolderListColorsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test(timeout = 60_000)
    fun folderNamesFollowTheScreenTheme() {
        val problems = mutableListOf<String>()
        ActivityScenario.launch(MainSettingsActivity::class.java).use { scenario ->
            for ((label, night) in listOf("明" to Configuration.UI_MODE_NIGHT_NO, "暗" to Configuration.UI_MODE_NIGHT_YES)) {
                val name = "$FOLDER-$label"
                scenario.onActivity { showFolders(it, night, name) }
                val luminance = awaitTextLuminance(name)
                val readable = if (night == Configuration.UI_MODE_NIGHT_YES) luminance > 0.5 else luminance < 0.5
                if (!readable) problems += "$label: 文字の明るさ %.2f".format(luminance)
            }
        }
        assertEquals("背景に対して読みにくい文字があります", emptyList<String>(), problems)
    }

    /** 保存されたブックマークには触れず、メモリの中だけのフォルダで一覧を開く */
    private fun showFolders(activity: Activity, night: Int, name: String) {
        val context = ContextThemeWrapper(activity, UiR.style.BrowserThemeDayNight).apply {
            applyOverrideConfiguration(Configuration().apply { uiMode = night })
        }
        val root = BookmarkFolder("root", null, -1)
        root.add(BookmarkFolder(name, root, 1))
        BookmarkFoldersDialog(context, BookmarkManager.getInstance(activity)).setCurrentFolder(root).show()
    }

    private fun awaitTextLuminance(name: String): Double {
        repeat(50) {
            var color: Int? = null
            instrumentation.runOnMainSync {
                color = WindowInspector.getGlobalWindowViews().firstNotNullOfOrNull { findText(it, name) }?.currentTextColor
            }
            color?.let { return ColorUtils.calculateLuminance(it or (0xFF shl 24)) }
            Thread.sleep(100)
        }
        throw AssertionError("フォルダの一覧に $name が出ません")
    }

    private fun findText(view: View, text: String): TextView? = when (view) {
        is TextView -> view.takeIf { it.text.toString() == text }
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { findText(view.getChildAt(it), text) }
        else -> null
    }

    private companion object {
        const val FOLDER = "folder-colors"
    }
}
