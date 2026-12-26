package io.github.ajichama.citrusbrowser.adblock.core

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class AdBlockLoadGateTest {
    @Test
    fun overlappingLoadsReleaseEachTicketAndThenTheWaiters() {
        val gate = AdBlockLoadGate()
        val first = gate.begin()
        val second = gate.begin()
        gate.finish(first)
        val executor = Executors.newSingleThreadExecutor()
        try {
            executor.submit { first.await() }.get(1, TimeUnit.SECONDS)
            gate.finish(second)
            executor.submit { second.await(); gate.await() }.get(1, TimeUnit.SECONDS)
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun failedNewestLoadDoesNotLeaveAWaiterBlocked() {
        val gate = AdBlockLoadGate()
        val first = gate.begin()
        val second = gate.begin()
        gate.finish(second)
        gate.finish(first)
        val executor = Executors.newSingleThreadExecutor()
        try {
            executor.submit { first.await(); second.await(); gate.await() }.get(1, TimeUnit.SECONDS)
        } finally {
            executor.shutdownNow()
        }
    }

    /** 後の依頼が先に終わっても（先の依頼に取り消されたときなど）、先の依頼が読んでいる間は待たせる。 */
    @Test
    fun waitersStayBlockedUntilEveryLoadHasFinished() {
        val gate = AdBlockLoadGate()
        val first = gate.begin()
        val second = gate.begin()
        gate.finish(second)
        assertFalse("先の依頼の読み込み中に、待ちが解けています", gate.awaitAtMost(30))
        gate.finish(first)
        assertTrue(gate.awaitAtMost(30))
    }

    @Test
    fun boundedWaitReturnsFalseWhileLoadingAndTrueAfterFinish() {
        val gate = AdBlockLoadGate()
        assertTrue(gate.awaitAtMost(0))
        val ticket = gate.begin()
        // scriptlet のブリッジはレンダラーを止めるため、読み込み中は期限で諦める。
        assertFalse(gate.awaitAtMost(30))
        gate.finish(ticket)
        assertTrue(gate.awaitAtMost(30))
    }
}
