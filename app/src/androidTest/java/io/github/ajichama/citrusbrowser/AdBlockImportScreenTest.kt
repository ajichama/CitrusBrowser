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
import android.net.Uri
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.adblock.repository.original.AdBlockManager
import io.github.ajichama.citrusbrowser.adblock.ui.original.AdBlockActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID
import io.github.ajichama.citrusbrowser.adblock.R as AdBlockR

/**
 * 広告ブロックの一覧へファイルから取り込む画面の動きを確かめる（#178）。
 * 自分で足した項目だけを、最後に一覧から消す。
 */
@RunWith(AndroidJUnit4::class)
class AdBlockImportScreenTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val tag = "import" + UUID.randomUUID().toString().take(8)
    private val list = AdBlockManager.getProvider(context.applicationContext, AdBlockManager.TYPE_DENY_TABLE)

    @After
    fun removeImported() {
        list.allItems.filter { tag in it.match }.forEach { list.delete(it.id) }
    }

    /** ファイルの中身が編集の欄に出て、直した中身が一覧へ入る。 */
    @Test(timeout = 60_000)
    fun editedTextIsImportedWithoutComments() = checkEdited(excludeComments = true)

    /** 「コメントを除く」を切ると、コメントの行も一覧へ入る。 */
    @Test(timeout = 60_000)
    fun commentsAreImportedWhenUnchecked() = checkEdited(excludeComments = false)

    private fun checkEdited(excludeComments: Boolean) {
        openImport("$tag-file.example\n") { scenario ->
            scenario.onActivity { activity ->
                val text = activity.findViewById<EditText>(AdBlockR.id.editText)
                assertEquals("$tag-file.example\n", text.text.toString())
                val box = activity.findViewById<CheckBox>(AdBlockR.id.excludeCheckBox)
                assertTrue("「コメントを除く」が初めから入っていません", box.isChecked)
                if (!excludeComments) box.performClick()
                text.append("$tag-edited.example\n#$tag-comment.example\n")
                activity.findViewById<Button>(AdBlockR.id.okButton).performClick()
            }
            await(scenario, "取り込みの画面が閉じません", shown = false)
        }
        val comment = if (excludeComments) emptySet() else setOf("#$tag-comment.example")
        assertEquals(setOf("$tag-file.example", "$tag-edited.example") + comment, imported())
    }

    /** 画面を作り直しても、直した中身と「コメントを除く」の入切が残り、そのまま取り込める（#197）。 */
    @Test(timeout = 60_000)
    fun editsAreImportedAfterRecreation() {
        openImport("$tag-file.example\n") { scenario ->
            scenario.onActivity { activity ->
                activity.findViewById<CheckBox>(AdBlockR.id.excludeCheckBox).performClick()
                activity.findViewById<EditText>(AdBlockR.id.editText).append("#$tag-edited.example\n")
            }
            scenario.recreate()
            await(scenario, "作り直した後に、取り込みの画面が出ません", shown = true)
            scenario.onActivity { activity ->
                assertEquals("$tag-file.example\n#$tag-edited.example\n",
                    activity.findViewById<EditText>(AdBlockR.id.editText).text.toString())
                assertEquals(false, activity.findViewById<CheckBox>(AdBlockR.id.excludeCheckBox).isChecked)
                activity.findViewById<Button>(AdBlockR.id.okButton).performClick()
            }
            await(scenario, "取り込みの画面が閉じません", shown = false)
            // 戻った一覧に、取り込んだ項目が並ぶ。
            scenario.onActivity { activity ->
                val items = activity.findViewById<RecyclerView>(AdBlockR.id.recyclerView).adapter
                assertEquals(list.allItems.size, items?.itemCount)
            }
        }
        assertEquals(setOf("$tag-file.example", "#$tag-edited.example"), imported())
    }

    /** 取り込みの画面を開いたまま作り直して、そのまま閉じても落ちない（#197）。 */
    @Test(timeout = 60_000)
    fun closingAfterRecreationDoesNotCrash() {
        openImport("$tag-close.example\n") { scenario ->
            scenario.recreate()
            await(scenario, "作り直した後に、取り込みの画面が出ません", shown = true)
        }
        // 閉じた後の処理は裏で動くので、落ちるならその間に落ちる。
        Thread.sleep(1_000)
        assertEquals(emptySet<String>(), imported())
    }

    @Test(timeout = 60_000)
    fun cancelImportsNothing() {
        openImport("$tag-cancel.example\n") { scenario ->
            scenario.onActivity { it.findViewById<Button>(AdBlockR.id.cancelButton).performClick() }
            await(scenario, "取り込みの画面が閉じません", shown = false)
        }
        assertEquals(emptySet<String>(), imported())
    }

    /** 大きなファイルは、中身の代わりに案内を出して編集できないが、取り込める。 */
    @Test(timeout = 60_000)
    fun largeFileIsImportedWithoutEditing() {
        val filler = "#" + "x".repeat(1023) + "\n"
        openImport("$tag-large.example\n" + filler.repeat(1100)) { scenario ->
            scenario.onActivity { activity ->
                val text = activity.findViewById<EditText>(AdBlockR.id.editText)
                assertEquals(activity.getString(AdBlockR.string.adblock_file_large_mes), text.text.toString())
                assertNull("案内を編集できます", text.keyListener)
                activity.findViewById<Button>(AdBlockR.id.okButton).performClick()
            }
            await(scenario, "取り込みの画面が閉じません", shown = false)
        }
        assertEquals(setOf("$tag-large.example"), imported())
    }

    /** 大きなファイルを読み取っている間に画面が作り直されても落ちず、もう一度取り込める。 */
    @Test(timeout = 90_000)
    fun recreationWhileReadingLargeFileDoesNotCrash() {
        val filler = "#" + "x".repeat(1023) + "\n"
        openImport(filler.repeat(12_000) + "$tag-large.example\n") { scenario ->
            scenario.onActivity { it.findViewById<Button>(AdBlockR.id.okButton).performClick() }
            scenario.recreate()
            await(scenario, "作り直した後に、取り込みの画面が出ません", shown = true)
            Thread.sleep(2_000)
            scenario.onActivity { activity ->
                val ok = activity.findViewById<Button>(AdBlockR.id.okButton)
                assertTrue("作り直した後に、OK を押せません", ok.isEnabled)
                ok.performClick()
            }
            await(scenario, "取り込みの画面が閉じません", shown = false)
        }
        assertEquals(setOf("$tag-large.example"), imported())
    }

    private fun imported(): Set<String> = list.allItems.map { it.match }.filter { tag in it }.toSet()

    private fun openImport(content: String, action: (ActivityScenario<AdBlockActivity>) -> Unit) {
        val file = File(context.cacheDir, "$tag.txt").apply { writeText(content) }
        try {
            val screen = Intent(context, AdBlockActivity::class.java).setAction(AdBlockActivity.ACTION_OPEN_BLACK)
            ActivityScenario.launch<AdBlockActivity>(screen).use { scenario ->
                scenario.onActivity { it.requestImport(Uri.fromFile(file)) }
                await(scenario, "取り込みの画面が出ません", shown = true)
                action(scenario)
            }
        } finally {
            file.delete()
        }
    }

    private fun await(scenario: ActivityScenario<AdBlockActivity>, message: String, shown: Boolean) {
        repeat(100) {
            var current = !shown
            scenario.onActivity { current = it.findViewById<CheckBox>(AdBlockR.id.excludeCheckBox) != null }
            // 画面の部品への反映は次の描画まで遅れることがあるので、出た後に少し待つ。
            Thread.sleep(200)
            if (current == shown) return
        }
        throw AssertionError(message)
    }
}
