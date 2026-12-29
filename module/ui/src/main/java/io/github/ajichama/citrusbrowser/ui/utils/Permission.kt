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

package io.github.ajichama.citrusbrowser.ui.utils

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.appcompat.app.AppCompatActivity
import jp.hazuki.asyncpermissions.AsyncPermissions
import io.github.ajichama.citrusbrowser.ui.widget.longToast
import java.lang.ref.SoftReference

/** 権限状態は OS を唯一の正とする。API 36 以下ではこの権限の要求・拒否判定を行わない。 */
@ChecksSdkIntAtLeast(api = 37)
fun isLocalNetworkPermissionRequired(): Boolean = Build.VERSION.SDK_INT >= 37

fun Context.checkLocalNetworkPermission(): Boolean = !isLocalNetworkPermissionRequired() ||
        checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
fun Activity.checkBrowserPermission(): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        return !checkNeed() || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
    return true
}

suspend fun AppCompatActivity.requestBrowserPermissions(asyncPermissions: AsyncPermissions) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        if (checkNeed()) {
            setNoNeed(true)
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                asyncPermissions.request(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

/** 正確な位置か、おおよその位置のどちらかが許可されていれば true（Android 12 以降は利用者がどちらかを選べる）。 */
fun Context.checkLocationPermission(): Boolean {
    return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
}

fun Context.openRequestPermissionSettings(text: CharSequence) {
    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .apply { data = Uri.fromParts("package", packageName, null) })
    longToast(text)
}

private const val NO_NEED = "no_need"

private fun Context.setNoNeed(noNeed: Boolean) {
    if (checkNeed() == noNeed)
        pref.edit().putBoolean(NO_NEED, noNeed).apply()
}

private fun Context.checkNeed() = !pref.getBoolean(NO_NEED, false)

private const val PREF = "permission"
private var preferences: SoftReference<SharedPreferences>? = null

private val Context.pref: SharedPreferences
    get() {
        var cache = preferences?.get()
        if (cache != null) return cache

        cache = getSharedPreferences(PREF, Context.MODE_PRIVATE)
        preferences = SoftReference(cache)
        return cache
    }
