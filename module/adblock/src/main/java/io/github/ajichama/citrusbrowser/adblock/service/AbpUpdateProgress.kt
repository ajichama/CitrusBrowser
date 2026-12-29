/*
 * Copyright (C) 2026 CitrusBrowser contributors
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

package io.github.ajichama.citrusbrowser.adblock.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * フィルタの更新の進み具合（#172）。更新の処理が知らせ、一覧の画面が表示に使う。
 * 更新はアプリと同じプロセスで動くので、保存はしない（プロセスが終われば、更新も止まっている）。
 */
internal class AbpUpdateProgress {
    enum class Stage { Idle, Waiting, Running }

    /** [waitingIds] には、複数の更新が同じ購読を待っているとき、同じ ID が重ねて入る。 */
    data class State(val runningId: Int? = null, val waitingIds: List<Int> = emptyList()) {
        val isActive get() = runningId != null || waitingIds.isNotEmpty()

        fun stageOf(id: Int) = when (id) {
            runningId -> Stage.Running
            in waitingIds -> Stage.Waiting
            else -> Stage.Idle
        }
    }

    private val mutableState = MutableStateFlow(State())
    val state: StateFlow<State> = mutableState.asStateFlow()

    /** 1件の取得と保存の間だけ「更新中」にする。同時に1件しか動かない場所（更新の Mutex の中）から呼ぶ。 */
    suspend fun <T> running(id: Int, block: suspend () -> T): T {
        mutableState.update { it.copy(runningId = id) }
        try {
            return block()
        } finally {
            mutableState.update { it.copy(runningId = null) }
        }
    }

    /** [ids] を順に処理し、まだ済んでいないものを「待ち」にする。途中で失敗・中止しても「待ち」を残さない。 */
    suspend fun <T> eachWaiting(ids: List<Int>, block: suspend (Int) -> T): List<T> {
        val left = ids.toMutableList()
        mutableState.update { it.copy(waitingIds = it.waitingIds + ids) }
        try {
            return ids.map { id ->
                block(id).also {
                    left.remove(id)
                    stopWaiting(listOf(id))
                }
            }
        } finally {
            stopWaiting(left)
        }
    }

    /** ほかの更新が待っている分を残すため、ID ごとに1つだけ取り除く。 */
    private fun stopWaiting(ids: List<Int>) {
        mutableState.update { state -> state.copy(waitingIds = ids.fold(state.waitingIds) { waiting, id -> waiting - id }) }
    }

    companion object {
        val shared = AbpUpdateProgress()
    }
}
