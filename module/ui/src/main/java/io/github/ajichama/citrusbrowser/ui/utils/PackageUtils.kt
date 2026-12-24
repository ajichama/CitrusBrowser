/*
 * Copyright (C) 2017-2019 Hazuki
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

package io.github.ajichama.citrusbrowser.ui.utils

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.os.Build
import android.widget.Toast
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.net.toUri
import io.github.ajichama.citrusbrowser.core.utility.utils.ImageUtils
import io.github.ajichama.citrusbrowser.ui.ACTIVITY_MAIN_BROWSER
import io.github.ajichama.citrusbrowser.ui.R
import io.github.ajichama.citrusbrowser.ui.app.OpenWithActivity

object PackageUtils {
    @JvmStatic
    fun isPermissionDerivedFromMyPackage(context: Context, permissionName: String): Boolean =
        try {
            context.packageManager.getPermissionInfo(permissionName, 0).packageName == context.packageName
        } catch (e: PackageManager.NameNotFoundException) {
            e.printStackTrace()
            false
        }

    @JvmStatic
    fun createChooser(context: Context, url: String, title: CharSequence?): Intent =
        createChooser(context, Intent(Intent.ACTION_VIEW, url.toUri()), title)

    /**
     * [query] を開くほかのアプリを選ぶ画面を開く Intent。
     * Android 12 以降の選択の画面は、リンクの候補を、既定のブラウザとそのサイトを確認済みのアプリだけに絞る。
     * このアプリが既定のブラウザだと候補が無くなるので、漏れるアプリがあるときは自分の一覧（[OpenWithActivity]）を使う（#116）。
     */
    @JvmStatic
    fun createChooser(context: Context, query: Intent, title: CharSequence?): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val shown = queryActivities(context, query, 0).map { it.activityInfo.packageName }
            if (findOtherApps(context, query).any { it.activityInfo.packageName !in shown }) {
                return OpenWithActivity.createIntent(context, query, title)
            }
        }
        val own = queryActivities(context, query, PackageManager.MATCH_ALL)
            .filter { it.activityInfo.packageName == context.packageName }
            .map { ComponentName(it.activityInfo.packageName, it.activityInfo.name) }
        return Intent.createChooser(query, title).apply {
            if (own.isNotEmpty()) putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, own.toTypedArray())
        }
    }

    /** [query] を開けるほかのアプリの画面。既定のブラウザやサイトの確認の有無によらず、すべて返す。 */
    internal fun findOtherApps(context: Context, query: Intent): List<ResolveInfo> =
        queryActivities(context, query, PackageManager.MATCH_ALL)
            .filter { it.activityInfo.packageName != context.packageName && it.activityInfo.exported }

    private fun queryActivities(context: Context, query: Intent, flags: Int): List<ResolveInfo> {
        val manager = context.packageManager
        val allFlags = flags or PackageManager.MATCH_DEFAULT_ONLY
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.queryIntentActivities(query, PackageManager.ResolveInfoFlags.of(allFlags.toLong()))
        } else {
            manager.queryIntentActivities(query, allFlags)
        }
    }

    @JvmStatic
    fun createShortcut(context: Context, title: String?, url: String?, favicon: Bitmap?) {
        if (url == null || title.isNullOrEmpty() || !ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            Toast.makeText(context, R.string.failed, Toast.LENGTH_SHORT).show()
            return
        }
        val target = Intent(Intent.ACTION_VIEW, url.toUri()).setClassName(context, ACTIVITY_MAIN_BROWSER)
        val icon = if (favicon != null) {
            IconCompat.createWithBitmap(ImageUtils.trimSquare(favicon, 192))
        } else {
            IconCompat.createWithResource(context, R.mipmap.ic_link_shortcut)
        }
        val shortcut = ShortcutInfoCompat.Builder(context, System.currentTimeMillis().toString())
            .setShortLabel(title)
            .setIcon(icon)
            .setIntent(target)
            .build()
        ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    }
}
