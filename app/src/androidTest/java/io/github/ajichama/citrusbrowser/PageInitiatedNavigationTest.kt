/*
 * Copyright (C) 2026 CitrusBrowser contributors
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

package io.github.ajichama.citrusbrowser

import android.app.Activity
import android.os.SystemClock
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import io.github.ajichama.citrusbrowser.browser.BrowserActivity
import io.github.ajichama.citrusbrowser.legacy.debug.DebugActivity
import io.github.ajichama.citrusbrowser.legacy.settings.activity.MainSettingsActivity
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * ページの中から始まった移動（スクリプトによる移動）で、アプリの内部の画面が開かないこと。
 * 利用者が自分で開いた内部の URL は、今までどおり開くこと。
 */
@RunWith(AndroidJUnit4::class)
class PageInitiatedNavigationTest {

    @Test(timeout = 180_000)
    fun pagesCannotOpenAppScreens() = withEngineNavigationFixture { fixture ->
        val id = fixture.newTab()
        val pkg = fixture.onActivity { it.packageName }
        val debug = DebugActivity::class.java.name
        val cases = linkedMapOf(
            "intent: で画面を指定" to "intent:#Intent;component=$pkg/$debug;end",
            // action は、ほかのアプリが受け取らない名前にする（MAIN などにすると、リンクから開ける端末の画面が開く）。
            "intent: で画面を指定（選び直しの指定）" to "intent:#Intent;action=$NO_RECEIVER;SEL;component=$pkg/$debug;end",
            "citrus:debug" to "citrus:debug",
            "citrus:settings" to "citrus:settings",
            "開けない intent: の代わりの URL に citrus:" to "intent:#Intent;action=$NO_RECEIVER;S.browser_fallback_url=citrus%3Adebug;end",
        )
        // すべての場合を確かめてから判定する（どの移動で開いたかを一度に分かるように）。
        val opened = cases.mapNotNull { (label, target) ->
            navigateFromPage(fixture, id, target)
            openedScreens(fixture).takeIf { it.isNotEmpty() }?.also { awaitBrowserResumed(fixture) }?.let { "$label → $it" }
        }
        assertEquals("ページからの移動で、アプリの内部の画面が開きました", emptyList<String>(), opened)

        // 利用者が自分で開いたときは、今までどおり開く（上の確認が、検出の失敗で通っていないことも確かめる）。
        // 戻るキーは、開いた画面が入力を受け取れるようになる前に押すとブラウザに届くので、画面を直接閉じる。
        fixture.onActivity { it.loadUrl(fixture.tab(id), "citrus:debug", false) }
        fixture.await("利用者が開いたデバッグの画面が前面", SCREEN_TIMEOUT_MS) {
            fixture.ui { ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).any { it is DebugActivity } }
        }
        assertEquals(listOf("DebugActivity"), openedScreens(fixture))
        awaitBrowserResumed(fixture)
    }

    /** スクリプトで target へ移動するページを開き、移動が処理されるまで待つ。 */
    private fun navigateFromPage(fixture: WebViewEngineNavigationFixture, id: Long, target: String) {
        val html = "<!doctype html><html><head><title>nav</title></head><body>" +
            "<script>setTimeout(function(){location.href=${JSONObject.quote(target)};},200);</script></body></html>"
        val url = "data:text/html;charset=utf-8;base64," + Base64.encodeToString(html.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        fixture.onActivity { it.loadUrl(fixture.tab(id), url, false) }
        SystemClock.sleep(SETTLE_MS)
    }

    private fun awaitBrowserResumed(fixture: WebViewEngineNavigationFixture) {
        fixture.await("ブラウザが前面に戻る", SCREEN_TIMEOUT_MS) {
            fixture.ui { ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).any { it is BrowserActivity } }
        }
    }

    /** 作られた・前面にある内部の画面の名前（開いていなければ空）。見つけた画面は閉じる。 */
    private fun openedScreens(fixture: WebViewEngineNavigationFixture): List<String> = fixture.ui {
        val monitor = ActivityLifecycleMonitorRegistry.getInstance()
        LIVE_STAGES.flatMap { monitor.getActivitiesInStage(it) }
            .filter { it is DebugActivity || it is MainSettingsActivity }
            .onEach(Activity::finish)
            .map { it.javaClass.simpleName }
    }

    private companion object {
        const val SETTLE_MS = 3_000L
        const val NO_RECEIVER = "io.github.ajichama.citrusbrowser.test.NONE"

        /** 画面の切り替えの待ち。CI のエミュレーターは数倍遅いことがあるので長めにとる。 */
        const val SCREEN_TIMEOUT_MS = 30_000L
        val LIVE_STAGES = listOf(Stage.PRE_ON_CREATE, Stage.CREATED, Stage.STARTED, Stage.RESUMED, Stage.PAUSED, Stage.STOPPED)
    }
}
