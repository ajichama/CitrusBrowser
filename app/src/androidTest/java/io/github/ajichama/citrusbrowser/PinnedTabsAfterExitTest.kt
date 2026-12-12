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

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import io.github.ajichama.citrusbrowser.browser.BrowserActivity
import io.github.ajichama.citrusbrowser.legacy.webkit.TabType
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * 「固定したタブだけを残して終了」した後に起動し直すと、終了の前に表示していたタブが表示されることを確かめる（#102）。
 * 通常のタブ A、固定したタブ B・C の順に並べて B を表示し、終了の画面の「OK」と同じ処理で終了する。
 *
 * 終了で通常のタブはすべて消えるので、試験の前にタブの保存を控え、試験の後に戻す。
 */
@RunWith(AndroidJUnit4::class)
class PinnedTabsAfterExitTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val lifecycle = ActivityLifecycleMonitorRegistry.getInstance()
    private val latest = AtomicReference<BrowserActivity>()
    private val callback = ActivityLifecycleCallback { found, stage ->
        if (found is BrowserActivity && stage == Stage.RESUMED) latest.set(found)
    }

    @Test(timeout = 180_000)
    fun exitKeepingPinnedTabsReopensTheTabThatWasShown() {
        val context = instrumentation.targetContext
        val tabsDir = context.getDir("tabs", Context.MODE_PRIVATE)
        val backup = File(context.cacheDir, "pinned-tabs-after-exit-backup")
        val savedLastTabs = AppPrefs.save_last_tabs.get()
        val savedPinnedTabs = AppPrefs.save_pinned_tabs.get()
        ui { lifecycle.addLifecycleCallback(callback) }
        var restoreNeeded = false
        try {
            val first = launch(previous = null)
            ui { first.tabManager.saveData() }
            backup.deleteRecursively()
            check(tabsDir.copyRecursively(backup, overwrite = true)) { "タブの保存を控えられません" }
            restoreNeeded = true

            val urls = listOf("a", "b", "c").map { "data:text/html,citrus-102-$it" }
            val (a, b, c) = urls.map { url -> openTab(first, url) }
            ui {
                first.getTab(first.indexOf(b)).isPinning = true
                first.getTab(first.indexOf(c)).isPinning = true
                first.setCurrentTab(first.indexOf(b))
            }
            await("B を表示") { ui { first.tabManager.currentTabData.id == b } }

            AppPrefs.save_last_tabs.set(false)
            AppPrefs.save_pinned_tabs.set(true)
            // メニューの「終了」で、終了の画面の「OK」を押したときと同じ処理（消すものは選ばない）。
            ui { first.finishQuick(-1, 0) }
            await("終了したブラウザが破棄される", timeout = 30_000) { ui { first.isDestroyed } }

            val second = launch(previous = first)
            val ids = ui { second.tabManager.indexDataList.map { it.id } }
            assertTrue("通常のタブ A が残りました", a !in ids)
            assertTrue("固定したタブ B・C が残っていません", b in ids && c in ids)
            val shown = ui { second.tabManager.currentTabData.url }
            assertEquals("起動し直した後に、終了の前に表示していた B ではないタブが表示されました", urls[1], shown)
            await("B のページを表示", timeout = 30_000) {
                ui { second.tabManager.currentTabData.mWebView.let { it.url == urls[1] && it.view.isShown } }
            }
        } finally {
            AppPrefs.save_last_tabs.set(savedLastTabs)
            AppPrefs.save_pinned_tabs.set(savedPinnedTabs)
            if (restoreNeeded) {
                // 起動し直したブラウザを閉じてから、控えたタブの保存を戻す（閉じるときにも保存するため）。
                latest.get()?.let { current ->
                    ui { if (!current.isDestroyed) current.finish() }
                    await("試験のブラウザが破棄される", timeout = 30_000) { ui { current.isDestroyed } }
                }
                tabsDir.listFiles()?.forEach { it.deleteRecursively() }
                backup.copyRecursively(tabsDir, overwrite = true)
                backup.deleteRecursively()
            }
            ui { lifecycle.removeLifecycleCallback(callback) }
        }
    }

    /** ブラウザを起動し、[previous] とは別の、前面に出た画面を返す。 */
    private fun launch(previous: BrowserActivity?): BrowserActivity {
        ui {
            instrumentation.targetContext.startActivity(Intent(instrumentation.targetContext, BrowserActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
        await("ブラウザが前面に出る", timeout = 30_000) {
            ui { latest.get()?.let { it !== previous && !it.isFinishing && lifecycle.getLifecycleStageOf(it) == Stage.RESUMED } == true }
        }
        return latest.get()
    }

    /** 新しいタブで [url] を開き、読み込みが終わるのを待って、そのタブの ID を返す。 */
    private fun openTab(activity: BrowserActivity, url: String): Long {
        val before = ui { activity.tabManager.indexDataList.map { it.id }.toSet() }
        ui { activity.openInNewTab(url, TabType.WINDOW, true) }
        val id = ui { activity.tabManager.indexDataList.map { it.id }.single { it !in before } }
        await("新しいタブの読み込み", timeout = 30_000) {
            ui { activity.getTab(activity.indexOf(id)).let { it.mWebView.url == url && !it.isInPageLoad } }
        }
        return id
    }

    private fun await(label: String, timeout: Long = 10_000, predicate: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + timeout
        while (SystemClock.elapsedRealtime() < end) {
            if (predicate()) return
            SystemClock.sleep(100)
        }
        fail("待ちの期限切れ: $label")
    }

    private fun <T> ui(action: () -> T): T {
        val task = FutureTask(Callable(action))
        instrumentation.runOnMainSync(task)
        return task.get(5, TimeUnit.SECONDS)
    }
}
