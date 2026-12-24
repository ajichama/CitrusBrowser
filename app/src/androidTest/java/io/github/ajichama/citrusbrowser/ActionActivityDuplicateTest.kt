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
import android.content.Intent
import android.os.Parcelable
import android.view.View
import androidx.core.content.IntentCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.legacy.action.Action
import io.github.ajichama.citrusbrowser.legacy.action.SingleAction
import io.github.ajichama.citrusbrowser.legacy.action.view.ActionActivity
import io.github.ajichama.citrusbrowser.legacy.action.view.ActionNameArrayAdapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import io.github.ajichama.citrusbrowser.legacy.R as LegacyR

/**
 * 操作を選ぶ画面で、同じ操作が2つ登録されているときにチェックを外すと、2つとも消えることを確かめる（#144）。
 * 画面には1つにしか見えないので、残っていると、もう一度選んだときにまた2つになる。
 */
@RunWith(AndroidJUnit4::class)
class ActionActivityDuplicateTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test(timeout = 30_000)
    fun uncheckingRemovesEveryActionOfTheSameKind() {
        val registered = Action().apply {
            repeat(2) { add(SingleAction.makeInstance(SingleAction.CUSTOM_MENU)) }
            add(SingleAction.makeInstance(SingleAction.GO_HOME))
        }
        val intent = Intent(instrumentation.targetContext, ActionActivity::class.java)
            .putExtra(ActionActivity.EXTRA_ACTION, registered as Parcelable)
        // OK で画面が自分で閉じるので、閉じる処理（close）は呼ばない。
        val scenario = ActivityScenario.launchActivityForResult<ActionActivity>(intent)
        // 開いたときに、選んである最初の操作の行まで動いている。
        instrumentation.waitForIdleSync()
        scenario.onActivity { activity ->
            val list = activity.findViewById<RecyclerView>(LegacyR.id.recyclerView)
            val adapter = list.adapter as ActionNameArrayAdapter
            val position = (0 until adapter.itemCount).first { adapter.getItemValue(it) == SingleAction.CUSTOM_MENU }
            val row = list.findViewHolderForAdapterPosition(position)
            assertNotNull("独自メニューの行が画面にありません", row)
            row!!.itemView.performClick()
        }
        instrumentation.waitForIdleSync()
        scenario.onActivity { it.findViewById<View>(LegacyR.id.okButton).performClick() }

        val result = scenario.result
        assertEquals(Activity.RESULT_OK, result.resultCode)
        result.resultData.setExtrasClassLoader(Action::class.java.classLoader)
        val action = IntentCompat.getParcelableExtra(result.resultData, ActionActivity.EXTRA_ACTION, Action::class.java)!!
        assertEquals("チェックを外した操作が残っています", listOf(SingleAction.GO_HOME), action.map { it.id })
    }
}
