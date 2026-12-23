package io.github.ajichama.citrusbrowser

import android.content.Intent
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * ページの文字を選んだときのメニューに、ほかのアプリの文字の処理（翻訳など）が並ぶことを確かめる（#147）。
 *
 * WebView は、選択のメニューを作るときに、このアプリの権限で PROCESS_TEXT を受けるアプリを探す。
 * Android 11 以降は、マニフェストで探す対象を宣言していないと、ランチャーのアイコンを持たないアプリが見えず、
 * メニューに出なかった。
 *
 * 資材の process-text-probe.apk は、コードを持たず、PROCESS_TEXT だけを受ける確認用のアプリ
 * （パッケージ test.processtext.only、ランチャーのアイコンなし）。マニフェストだけを aapt2 で APK にしたもの。
 * 標準入力つきのシェルの実行（executeShellCommandRw）で入れるので、Android 12 以降で動かす。
 */
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.S)
@RunWith(AndroidJUnit4::class)
class TextProcessingAppsVisibleTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @After
    fun uninstallProbe() {
        shell("pm uninstall $PROBE_PACKAGE")
    }

    @Test(timeout = 60_000)
    fun textProcessorWithoutLauncherIconIsVisible() {
        installProbe()

        val intent = Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
        val found = instrumentation.targetContext.packageManager.queryIntentActivities(intent, 0)
            .map { it.activityInfo.packageName }
        assertTrue("文字の処理のアプリの一覧に、確認用のアプリがありません: $found", PROBE_PACKAGE in found)
    }

    /** テストの APK の資材から、標準入力で pm install に渡して入れる。 */
    private fun installProbe() {
        val bytes = instrumentation.context.assets.open(PROBE_ASSET).use { it.readBytes() }
        val fds = instrumentation.uiAutomation.executeShellCommandRw("pm install -S ${bytes.size}")
        val output = fds[0]
        FileOutputStream(fds[1].fileDescriptor).use { it.write(bytes) }
        fds[1].close()
        val result = ParcelFileDescriptor.AutoCloseInputStream(output).bufferedReader().use { it.readText() }
        assertTrue("確認用のアプリを入れられません: $result", result.contains("Success"))
    }

    private fun shell(command: String): String {
        val fd = instrumentation.uiAutomation.executeShellCommand(command)
        return FileInputStream(fd.fileDescriptor).bufferedReader().use { it.readText() }.also { fd.close() }
    }

    private companion object {
        const val PROBE_ASSET = "process-text-probe.apk"
        const val PROBE_PACKAGE = "test.processtext.only"
    }
}
