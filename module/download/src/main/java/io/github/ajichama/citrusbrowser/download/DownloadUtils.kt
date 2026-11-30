/*
 * Copyright (C) 2017-2021 Hazuki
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

package io.github.ajichama.citrusbrowser.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.appcompat.app.AlertDialog
import androidx.documentfile.provider.DocumentFile
import io.github.ajichama.citrusbrowser.core.MIME_TYPE_UNKNOWN
import io.github.ajichama.citrusbrowser.core.utility.storage.toDocumentFile
import io.github.ajichama.citrusbrowser.core.utility.utils.getMimeType
import io.github.ajichama.citrusbrowser.download.core.data.DownloadFileInfo
import io.github.ajichama.citrusbrowser.ui.BrowserApplication
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs


fun createFileOpenIntent(context: Context, uri: Uri, mimeType: String, name: String): Intent {
    val target = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
            val provider = (context.applicationContext as BrowserApplication).providerManager.downloadFileProvider
            provider.getUriFromUri(uri)
        }
        else -> {
            val provider = (context.applicationContext as BrowserApplication).providerManager.downloadFileProvider
            val path = uri.path ?: ""
            if (uri.scheme == "file") provider.getUriFromPath(path) else provider.getUriFromUri(uri)
        }
    }

    var resolvedMineType = getMimeType(name)
    if (resolvedMineType == MIME_TYPE_UNKNOWN) {
        resolvedMineType = mimeType
    }

    return Intent(Intent.ACTION_VIEW).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        setDataAndType(target, resolvedMineType)
    }
}

private const val MIME_TYPE_APK = "application/vnd.android.package-archive"

/**
 * アプリ内からダウンロードしたファイルを開く。
 * APK を開くときに、このアプリが「不明なアプリのインストール」を許可されていなければ、
 * 理由を示して設定の画面へ案内する（Android 8 以降）。
 */
fun Context.startFileOpenActivity(intent: Intent) {
    if (intent.type == MIME_TYPE_APK && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        !packageManager.canRequestPackageInstalls()) {
        AlertDialog.Builder(this)
            .setTitle(R.string.install_unknown_apps_title)
            .setMessage(R.string.install_unknown_apps_message)
            .setPositiveButton(R.string.install_unknown_apps_open_settings) { _, _ ->
                startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
        return
    }
    startActivity(intent)
}

fun Context.getDownloadDocumentFile(): DocumentFile {
    return getDownloadFolderUri(this).toDocumentFile(this)
}

fun getDownloadFolderUri(context: Context): Uri {
    return Uri.parse(AppPrefs.download_folder.get())
}

fun Context.registerDownloadNotification() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val service = NotificationChannel(
            NOTIFICATION_CHANNEL_DOWNLOAD_SERVICE,
            getString(R.string.download_service),
            NotificationManager.IMPORTANCE_MIN)

        service.lockscreenVisibility = Notification.VISIBILITY_PRIVATE

        val notify = NotificationChannel(
                NOTIFICATION_CHANNEL_DOWNLOAD_NOTIFY,
                getString(R.string.download_notify),
                NotificationManager.IMPORTANCE_LOW)

        notify.lockscreenVisibility = Notification.VISIBILITY_PRIVATE

        manager.createNotificationChannels(listOf(service, notify))
    }
}

fun DownloadFileInfo.createFileOpenIntent(context: Context, downloadedFile: DocumentFile): Intent {
    return createFileOpenIntent(context, downloadedFile.uri, mimeType, name)
}

fun Context.getBlobDownloadJavaScript(url: String, secretKey: String, type: Int = 0): String {
    return "var xhr=new XMLHttpRequest;xhr.open('GET','$url',!0),xhr." +
            "responseType='blob',xhr.onload=function(){if(200==this.status){var e=this.re" +
            "sponse,n=new FileReader;n.onloadend=function(){base64data=n.result,window.lo" +
            "cation.href='citrus:download-file/$secretKey&$type&'+encodeURIComponent(base64" +
            "data)},n.readAsDataURL(e)}},xhr.onerror=function(){alert('" +
            "${getString(R.string.js_download_cross_origin)}')},xhr.send();"
}
