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
import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.DialogFragment
import jp.hazuki.asyncpermissions.AsyncPermissions
import jp.hazuki.asyncpermissions.PermissionResult
import io.github.ajichama.citrusbrowser.ui.R
import io.github.ajichama.citrusbrowser.ui.settings.AppPrefs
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
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return true
    if (checkNeed()) {
        return false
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
        return
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return
    if (checkNeed()) {
        setNoNeed(true)
    }

    val requests = arrayOf(
        Manifest.permission.WRITE_EXTERNAL_STORAGE,
        Manifest.permission.READ_EXTERNAL_STORAGE
    )

    handleResult(
        asyncPermissions,
        asyncPermissions.request(*requests),
        storage = true
    )
}

fun Context.checkStoragePermission(): Boolean {
    return if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}

suspend fun AppCompatActivity.requestStoragePermission(asyncPermissions: AsyncPermissions) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return
    handleResult(
        asyncPermissions,
        asyncPermissions.request(
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
            Manifest.permission.READ_EXTERNAL_STORAGE
        ),
        true
    )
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

private suspend fun AppCompatActivity.handleResult(asyncPermissions: AsyncPermissions, permissionResult: PermissionResult, storage: Boolean = false, location: Boolean = false) {
    when (permissionResult) {
        is PermissionResult.Granted -> Unit
        is PermissionResult.Denied -> {
            if (location && !checkLocationPermission() && AppPrefs.web_geolocation.get()) {
                AppPrefs.web_geolocation.set(false)
                AppPrefs.commit(this, AppPrefs.web_geolocation)
            }
            if (storage && !checkStoragePermission()) {
                requestStoragePermission(asyncPermissions)
            }
        }
        is PermissionResult.ShouldShowRationale -> handleResult(asyncPermissions, permissionResult.proceed(), true)
        is PermissionResult.NeverAskAgain -> {
            if (storage && !checkStoragePermission() && supportFragmentManager.findFragmentByTag("permission") == null) {
                PermissionDialog().show(supportFragmentManager, "permission")
            }
        }
    }
}

class PermissionDialog : DialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val activity = activity ?: throw IllegalStateException()

        val builder = AlertDialog.Builder(activity)
        builder.setTitle(R.string.permission_probrem)
            .setMessage(R.string.confirm_permission_storage_app)
            .setPositiveButton(android.R.string.ok) { _, _ -> activity.openRequestPermissionSettings(getString(R.string.request_permission_storage_setting)) }
            .setNegativeButton(android.R.string.cancel) { _, _ -> activity.finish() }
        isCancelable = false
        return builder.create()
    }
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
