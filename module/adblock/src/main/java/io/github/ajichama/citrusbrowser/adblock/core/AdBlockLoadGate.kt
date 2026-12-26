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

package io.github.ajichama.citrusbrowser.adblock.core

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 依頼された読込がすべて終わるまで、判定を待たせる。
 *
 * 読込は依頼と違う順に動き出すことがあり、後の依頼が先に終わる（先の依頼に取り消される）こともある。
 * 最後の依頼だけを見ると、先の依頼がまだ読んでいる間に待ちが解け、古いフィルタで判定してしまう。
 */
internal class AdBlockLoadGate {
    internal class Ticket {
        private val completed = CountDownLatch(1)
        fun await() = completed.await()
        fun await(timeout: Long, unit: TimeUnit) = completed.await(timeout, unit)
        fun finish() = completed.countDown()
    }

    private val pending = LinkedHashSet<Ticket>()

    /** 終わっていない依頼の1つ。すべて終わっていれば null。 */
    @Volatile private var current: Ticket? = null

    @Synchronized fun begin(): Ticket = Ticket().also {
        pending += it
        current = it
    }

    @Synchronized fun finish(ticket: Ticket) {
        pending -= ticket
        current = pending.lastOrNull()
        ticket.finish()
    }

    /** 最大 [timeoutMs] だけ待つ。読み込みが終わっていれば true。 */
    fun awaitAtMost(timeoutMs: Long): Boolean {
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        while (true) {
            val loading = current ?: return true
            val remaining = deadline - System.nanoTime()
            if (remaining <= 0 || !loading.await(remaining, TimeUnit.NANOSECONDS)) return current == null
            if (current == null) return true
        }
    }

    fun await() {
        while (true) {
            val loading = current ?: return
            loading.await()
        }
    }
}
