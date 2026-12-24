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

import android.app.Instrumentation
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.MotionEvent.PointerCoords
import android.view.MotionEvent.PointerProperties
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.browser.BrowserActivity
import io.github.ajichama.citrusbrowser.legacy.action.Action
import io.github.ajichama.citrusbrowser.legacy.action.SingleAction
import io.github.ajichama.citrusbrowser.legacy.gesture.multiFinger.data.MultiFingerGestureItem
import io.github.ajichama.citrusbrowser.legacy.gesture.multiFinger.data.MultiFingerGestureManager
import io.github.ajichama.citrusbrowser.legacy.gesture.multiFinger.detector.MultiFingerGestureDetector
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * 操作で切り替えた機能が、設定の画面を開いて戻った後も切り替えたままになること（#164）と、
 * マルチタッチジェスチャを操作で切ると、2本の指の操作が働かなくなること（#163）を確かめる。
 * マルチタッチジェスチャは、実際に2本の指で画面をなぞり、割り当てた操作（新しいタブ）が動くかで見る。
 * 画面の向きは実際の向きで、ほかはブラウザが持つ有効・無効の状態で見る。
 */
@RunWith(AndroidJUnit4::class)
class ActionTogglesAfterSettingsTest {
    private val instrumentation: Instrumentation = InstrumentationRegistry.getInstrumentation()

    private class Toggle(val name: String, val action: Int, val enabled: (BrowserActivity) -> Boolean)

    private val toggles = listOf(
        Toggle("クイックコントロール", SingleAction.TOGGLE_QUICK_CONTROL) { it.isEnableQuickControl },
        Toggle("マルチタッチジェスチャ", SingleAction.TOGGLE_MULTI_FINGER_GESTURE) { it.isEnableMultiFingerGesture },
        Toggle("Webジェスチャー", SingleAction.TOGGLE_WEB_GESTURE) { it.isEnableGesture },
        Toggle("広告ブロック", SingleAction.TOGGLE_AD_BLOCK) { it.isEnableAdBlock },
        Toggle("ユーザースクリプト", SingleAction.TOGGLE_USERJS) { it.isEnableUserScript },
    )

    @Test(timeout = 90_000)
    fun togglesByActionsContinueAfterSettings() = withEngineNavigationFixture { fixture ->
        val id = fixture.newTab()
        fixture.load(id, fixture.server.page("toggles"))
        val before = states(fixture)
        val orientation = fixture.onActivity { it.requestedOrientationByCtrl }
        val rendering = fixture.onActivity { it.defaultRenderingMode }
        try {
            toggles.forEach { fixture.run(id, SingleAction.makeInstance(it.action)) }
            val toggled = states(fixture)
            assertEquals("操作で切り替わらない機能があります", emptyList<String>(), toggles.map { it.name }.filter { before[it] == toggled[it] })
            // 操作「画面の向き」「レンダリングの設定」で選んだときと同じ値を入れる。
            fixture.onActivity {
                it.requestedOrientationByCtrl = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                it.defaultRenderingMode = rendering + 1
            }
            fixture.await("横向きになる") { isLandscape(fixture) }

            repeat(2) { fixture.openSettingsAndReturn() }
            Thread.sleep(1_500)
            val after = states(fixture)
            assertEquals("設定の画面から戻ると、元に戻る機能があります", emptyList<String>(), toggles.map { it.name }.filter { toggled[it] != after[it] })
            assertEquals("設定の画面から戻ると、画面の向きが元に戻りました", true, isLandscape(fixture))
            assertEquals("設定の画面から戻ると、レンダリングの設定が元に戻りました", rendering + 1, fixture.onActivity { it.defaultRenderingMode })
        } finally {
            val now = states(fixture)
            toggles.filter { now[it.name] != before[it.name] }.forEach { fixture.run(id, SingleAction.makeInstance(it.action)) }
            fixture.onActivity {
                it.requestedOrientationByCtrl = orientation
                it.defaultRenderingMode = rendering
            }
            fixture.await("画面の向きが戻る") { !isLandscape(fixture) }
        }
    }

    @Test(timeout = 90_000)
    fun multiFingerGestureFollowsTheAction() = withGestureFile {
        withEngineNavigationFixture { fixture ->
            val id = fixture.newTab()
            fixture.load(id, fixture.server.page("fingers"))
            if (!fixture.onActivity { it.isEnableMultiFingerGesture }) toggleMultiFinger(fixture, id)
            assertEquals("入れたときに、2本の指の操作が働きません（テストの前提）", 1, newTabsBySwipe(fixture, id))

            fixture.openSettingsAndReturn()
            assertEquals("設定の画面から戻ると、操作で入れたマルチタッチジェスチャが働きません", 1, newTabsBySwipe(fixture, id))

            toggleMultiFinger(fixture, id)
            assertEquals("操作で切っても、マルチタッチジェスチャが働いています", 0, newTabsBySwipe(fixture, id))
            fixture.openSettingsAndReturn()
            assertEquals("設定の画面から戻ると、操作で切ったマルチタッチジェスチャが働いています", 0, newTabsBySwipe(fixture, id))
        }
    }

    private fun toggleMultiFinger(fixture: WebViewEngineNavigationFixture, id: Long) {
        fixture.run(id, SingleAction.makeInstance(SingleAction.TOGGLE_MULTI_FINGER_GESTURE))
    }

    private fun states(fixture: WebViewEngineNavigationFixture): Map<String, Boolean> =
        fixture.onActivity { activity -> toggles.associate { it.name to it.enabled(activity) } }

    private operator fun Map<String, Boolean>.get(toggle: Toggle) = getValue(toggle.name)

    private fun isLandscape(fixture: WebViewEngineNavigationFixture) =
        fixture.onActivity { it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }

    /** 専用のタブの上を2本の指で下へなぞり、増えたタブの数を返す。 */
    private fun newTabsBySwipe(fixture: WebViewEngineNavigationFixture, id: Long): Int {
        val rect = fixture.onActivity { activity ->
            activity.setCurrentTab(activity.indexOf(id))
            android.graphics.Rect().also { fixture.tab(id).mWebView.view.getGlobalVisibleRect(it) }
        }
        fixture.await("窓がフォーカスを得る") { fixture.onActivity { it.hasWindowFocus() } }
        val before = fixture.onActivity { fixture.ids() }
        val x = floatArrayOf(rect.exactCenterX() - 150, rect.exactCenterX() + 150)
        val top = rect.top + rect.height() * 0.3f
        val distance = rect.height() * 0.4f
        val down = SystemClock.uptimeMillis()
        fun send(action: Int, count: Int, y: Float) {
            val properties = Array(count) { PointerProperties().apply { this.id = it; toolType = MotionEvent.TOOL_TYPE_FINGER } }
            val coords = Array(count) { PointerCoords().apply { this.x = x[it]; this.y = y; pressure = 1f; size = 1f } }
            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, count, properties, coords,
                0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
            instrumentation.sendPointerSync(event)
            event.recycle()
        }
        val second = 1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT
        send(MotionEvent.ACTION_DOWN, 1, top)
        send(MotionEvent.ACTION_POINTER_DOWN or second, 2, top)
        for (step in 1..STEPS) {
            Thread.sleep(16)
            send(MotionEvent.ACTION_MOVE, 2, top + distance * step / STEPS)
        }
        send(MotionEvent.ACTION_POINTER_UP or second, 2, top + distance)
        send(MotionEvent.ACTION_UP, 1, top + distance)
        Thread.sleep(700)
        return fixture.adoptNewTabs(before).size
    }

    /** 2本の指で下へなぞると新しいタブを開く設定だけを置き、終わりに元のファイルへ戻す。 */
    private fun withGestureFile(test: () -> Unit) {
        val context = instrumentation.targetContext.applicationContext
        val file: File = context.getFileStreamPath("multiFingerGes_1.dat")
        val saved = file.takeIf { it.exists() }?.readBytes()
        try {
            file.delete()
            MultiFingerGestureManager(context).add(MultiFingerGestureItem().apply {
                fingers = 2
                addTrace(MultiFingerGestureDetector.SWIPE_DOWN)
                action = Action(SingleAction.makeInstance(SingleAction.NEW_TAB))
            })
            test()
        } finally {
            if (saved != null) file.writeBytes(saved) else file.delete()
        }
    }

    private companion object {
        const val STEPS = 12
    }
}
