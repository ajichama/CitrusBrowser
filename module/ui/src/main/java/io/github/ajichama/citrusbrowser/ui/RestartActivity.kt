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

package io.github.ajichama.citrusbrowser.ui

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock

// 半透明の Android 標準のテーマで表示するので、AppCompat の画面にはしない
// （AppCompat の画面は AppCompat のテーマでないと、作り終えた時点で落ちる）。
class RestartActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pid = intent.getIntExtra(EXTRA_PID, -1)
        if (pid > 0) Process.killProcess(pid)

        // 止める合図は非同期で届く。元のプロセスがまだ残っているうちに起動を求めると、
        // システムが止まりかけのプロセスで画面を作ろうとして失敗し、2回失敗すると起動を諦めて
        // ホームへ戻ってしまう（テーマの変更の後にアプリが閉じたままになる）。
        // 元のプロセスがシステムの一覧から消えるのを待ってから起動を求める。
        val startedAt = SystemClock.uptimeMillis()
        handler.post(object : Runnable {
            override fun run() {
                if (isProcessAlive(pid) && SystemClock.uptimeMillis() - startedAt < WAIT_LIMIT_MS) {
                    handler.postDelayed(this, POLL_INTERVAL_MS)
                } else {
                    restartApp()
                }
            }
        })
    }

    private fun isProcessAlive(pid: Int): Boolean {
        if (pid <= 0) return false
        val manager = getSystemService(ActivityManager::class.java) ?: return false
        return manager.runningAppProcesses?.any { it.pid == pid } == true
    }

    private fun restartApp() {
        val context = applicationContext
        context.startActivity(context.createHomeIntent())
        finish()

        // 起動の依頼をシステムが受け取ってから、このプロセスを終える
        handler.postDelayed({ Process.killProcess(Process.myPid()) }, EXIT_DELAY_MS)
    }

    private fun Context.createHomeIntent(): Intent {
        return packageManager.getLaunchIntentForPackage(packageName)!!.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    companion object {
        private const val EXTRA_PID = "pid"
        private const val POLL_INTERVAL_MS = 50L
        private const val WAIT_LIMIT_MS = 3000L
        private const val EXIT_DELAY_MS = 500L

        fun createIntent(context: Context) = Intent(context, RestartActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_PID, Process.myPid())
        }
    }
}
