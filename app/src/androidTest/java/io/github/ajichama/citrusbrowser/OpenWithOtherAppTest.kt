package io.github.ajichama.citrusbrowser

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ajichama.citrusbrowser.ui.utils.PackageUtils
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * このアプリを既定のブラウザにしていても、「他のアプリで開く」の候補にほかのブラウザが出て、選ぶとそのアプリで開くことを確かめる（#116）。
 * Android 12 以降は、リンクを開くアプリの候補が既定のブラウザだけに絞られる。
 */
@RunWith(AndroidJUnit4::class)
class OpenWithOtherAppTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test(timeout = 60_000)
    fun otherBrowsersAreListedWhenThisAppIsTheDefaultBrowser() {
        val packages = context.packageManager
        val other = packages.queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse(URL)), PackageManager.MATCH_ALL)
            .firstOrNull { !it.activityInfo.packageName.startsWith("io.github.ajichama.citrusbrowser") }
        assumeTrue("ほかのブラウザが入っていません（テストの前提）", other != null)
        val label = other!!.loadLabel(packages).toString()
        val saved = shell("cmd role get-role-holders $ROLE").trim()
        try {
            shell("cmd role add-role-holder $ROLE ${context.packageName}")
            // 始めに見えているホーム画面のアイコンを、候補と取り違えない。
            val home = instrumentation.uiAutomation.rootInActiveWindow?.packageName
            context.startActivity(PackageUtils.createChooser(context, URL, "開く").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

            await { instrumentation.uiAutomation.rootInActiveWindow?.takeIf { it.packageName != home } }
            val row = await { find(label) }
            assertNotNull("候補に $label が出ていません。画面の文字: ${texts()}", row)
            generateSequence(row) { it.parent }.first { it.isClickable }.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            assertNotNull("選んだアプリが開いていません。前面: ${instrumentation.uiAutomation.rootInActiveWindow?.packageName}",
                await { instrumentation.uiAutomation.rootInActiveWindow?.takeIf { it.packageName == other.activityInfo.packageName } })
        } finally {
            instrumentation.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            if (saved.isNotEmpty()) shell("cmd role add-role-holder $ROLE $saved") else shell("cmd role remove-role-holder $ROLE ${context.packageName}")
        }
        assertTrue("既定のブラウザを戻せていません", shell("cmd role get-role-holders $ROLE").trim() == saved)
    }

    private fun find(text: String) =
        instrumentation.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText(text)?.firstOrNull { it.text?.toString() == text }

    private fun texts(node: AccessibilityNodeInfo? = instrumentation.uiAutomation.rootInActiveWindow): List<String> =
        if (node == null) emptyList() else listOfNotNull(node.text?.toString()) + (0 until node.childCount).flatMap { texts(node.getChild(it)) }

    private fun <T : Any> await(value: () -> T?): T? {
        val end = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < end) {
            value()?.let { return it }
            Thread.sleep(200)
        }
        return null
    }

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes().decodeToString() }

    private companion object {
        const val URL = "https://example.com/"
        const val ROLE = "android.app.role.BROWSER"
    }
}
