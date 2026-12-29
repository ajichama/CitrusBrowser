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

import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkInfo
import io.github.ajichama.citrusbrowser.adblock.ui.abp.AbpActivity
import io.github.ajichama.citrusbrowser.adblock.ui.abp.AbpEntityAdapter
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import io.github.ajichama.citrusbrowser.adblock.R as AdBlockR

/**
 * フィルタの一覧に、更新の途中・順番待ち・終わりが出ることを、行の文字と上端の線で確かめる（#172）。
 * 端末の中のサーバーの応答を止めて、更新の途中の表示を見る。
 */
@RunWith(AndroidJUnit4::class)
class AbpUpdateProgressScreenTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext

    @Test(timeout = 120_000)
    fun rowsAndLineFollowTheUpdate() = withoutAutomaticUpdates {
        withHttpSubscription { first -> withHttpSubscription { second -> withScreen { screen ->
            val unknown = app.getString(AdBlockR.string.unknown)
            val hold = CountDownLatch(1)
            first.server.hold = hold
            try {
                await("更新の前の行の文字") { listOf(first, second).all { rowText(screen, it) == unknown } }
                assertEquals("更新していないのに、線が出ています", false, lineShown(screen))

                val firstWork = first.enqueueManual()
                await("更新中の行の文字") { rowText(screen, first) == app.getString(AdBlockR.string.abp_update_running) }
                val secondWork = second.enqueueManual()
                await("順番待ちの行の文字") { rowText(screen, second) == app.getString(AdBlockR.string.abp_update_waiting) }
                assertEquals("更新の途中で、線が出ていません", true, lineShown(screen))

                hold.countDown()
                assertEquals(WorkInfo.State.SUCCEEDED, first.awaitFinished(firstWork).state)
                assertEquals(WorkInfo.State.SUCCEEDED, second.awaitFinished(secondWork).state)
                for (subscription in listOf(first, second)) {
                    await("終わった行の更新の時刻") { rowText(screen, subscription).startsWith(lastUpdatePrefix) }
                }
                await("終わった後に線が消える") { !lineShown(screen) }
            } finally {
                hold.countDown()
            }
        } } }
    }

    /** 手動の更新の仕事によらない更新（自動の更新と同じ処理の入口）でも、同じ表示を出す。 */
    @Test(timeout = 90_000)
    fun updateNotStartedOnTheScreenIsShownToo() = withoutAutomaticUpdates {
        withHttpSubscription { subscription -> withScreen { screen -> coroutineScope {
            val hold = CountDownLatch(1)
            subscription.server.hold = hold
            try {
                await("更新の前の行の文字") { rowText(screen, subscription) == app.getString(AdBlockR.string.unknown) }
                val update = async(Dispatchers.IO) { subscription.conditionalUpdate() }
                await("更新中の行の文字") { rowText(screen, subscription) == app.getString(AdBlockR.string.abp_update_running) }
                assertEquals("更新の途中で、線が出ていません", true, lineShown(screen))
                hold.countDown()
                assertEquals("Changed", update.await())
                await("終わった行の更新の時刻") { rowText(screen, subscription).startsWith(lastUpdatePrefix) }
                await("終わった後に線が消える") { !lineShown(screen) }
            } finally {
                hold.countDown()
            }
        } } }
    }

    /** 更新の処理によらず DB の時刻だけが変わったときも、開いている一覧に出す。 */
    @Test(timeout = 90_000)
    fun rowShowsTheTimeChangedInTheBackground() = withoutAutomaticUpdates {
        withHttpSubscription { subscription -> withScreen { screen ->
            await("更新の前の行の文字") { rowText(screen, subscription) == app.getString(AdBlockR.string.unknown) }
            Thread.sleep(1_000)
            assertEquals(1, subscription.dao.markChecked(subscription.entity.entityId, subscription.server.url, System.currentTimeMillis()))
            await("裏で変わった更新の時刻") { rowText(screen, subscription).startsWith(lastUpdatePrefix) }
        } }
    }

    private val lastUpdatePrefix get() = app.getString(AdBlockR.string.last_update, "").trim()

    /** 起動の後の自動の更新が、テスト用の購読を先に更新しないよう、保存の「広告ブロック」を切り、最後に戻す。 */
    private fun withoutAutomaticUpdates(test: suspend () -> Unit) = runBlocking {
        val preferences = AppPrefs.getPreference(app)
        val saved = if (preferences.contains("ad_block")) preferences.getBoolean("ad_block", false) else null
        assertTrue(preferences.edit().putBoolean("ad_block", false).commit())
        try {
            test()
        } finally {
            val editor = preferences.edit()
            if (saved == null) editor.remove("ad_block") else editor.putBoolean("ad_block", saved)
            assertTrue("広告ブロックの保存の値を戻せません", editor.commit())
        }
    }

    private suspend fun withScreen(test: suspend (AbpActivity) -> Unit) {
        val screen = instrumentation.startActivitySync(Intent(app, AbpActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as AbpActivity
        try {
            test(screen)
        } finally {
            instrumentation.runOnMainSync { screen.finish() }
            instrumentation.waitForIdleSync()
        }
    }

    private fun <T> ui(action: () -> T): T {
        var result: Result<T>? = null
        instrumentation.runOnMainSync { result = runCatching(action) }
        return result!!.getOrThrow()
    }

    private fun lineShown(screen: AbpActivity): Boolean = ui { screen.findViewById<View>(AdBlockR.id.updateProgress).isShown }

    /** 購読の行が見える所まで送り、題の下の文字を読む。まだ出ていなければ空を返す。 */
    private fun rowText(screen: AbpActivity, subscription: HttpSubscriptionFixture): String {
        val position = ui {
            val list = screen.findViewById<RecyclerView>(AdBlockR.id.recyclerView)
            val index = (list.adapter as AbpEntityAdapter).items.indexOfFirst { it.url == subscription.server.url }
            if (index >= 0) list.scrollToPosition(index)
            index
        }
        if (position < 0) return ""
        // 線は動き続けるので、画面が落ち着くのを待たずに、次の描画の分だけ待つ。
        Thread.sleep(50)
        return ui {
            screen.findViewById<RecyclerView>(AdBlockR.id.recyclerView).findViewHolderForAdapterPosition(position)
                ?.itemView?.findViewById<TextView>(AdBlockR.id.lastUpdateTextView)?.text?.toString().orEmpty()
        }
    }

    private fun await(label: String, timeout: Long = 15_000, condition: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + timeout
        do {
            if (condition()) return
            Thread.sleep(50)
        } while (SystemClock.elapsedRealtime() < end)
        throw AssertionError("待機期限を超えました: $label")
    }
}
