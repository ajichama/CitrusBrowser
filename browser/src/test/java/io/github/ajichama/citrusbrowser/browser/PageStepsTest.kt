/*
 * Copyright (C) 2026 CitrusBrowser contributors
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
 */

package io.github.ajichama.citrusbrowser.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PageStepsTest {
    private val steps = PageSteps()
    private val log = mutableListOf<String>()

    @Test
    fun runsAtOnceWhenNothingWaits() {
        for (name in listOf("始まり", "終わり")) {
            steps.add { done -> log += name; done() }
            log += "足した"
        }
        assertEquals(listOf("始まり", "足した", "終わり", "足した"), log)
    }

    @Test
    fun laterStepsWaitForTheReply() {
        lateinit var reply: () -> Unit
        steps.add { done -> reply = { log += "始まり"; done() } }
        steps.add { done -> log += "終わり"; done() }
        steps.add { done -> log += "落ち着いた後"; done() }
        assertEquals(emptyList<String>(), log)
        reply()
        assertEquals(listOf("始まり", "終わり", "落ち着いた後"), log)
    }

    @Test
    fun secondDoneOfAStepIsIgnored() {
        val replies = mutableListOf<() -> Unit>()
        for (name in listOf("始まり", "終わり", "落ち着いた後")) steps.add { done -> log += name; replies += done }
        // 待つのを打ち切った後に返事が届いても、次の処理の終わりとは数えない。
        replies[0]()
        replies[0]()
        assertEquals(listOf("始まり", "終わり"), log)
    }

    @Test
    fun nothingRunsAfterThePageChanged() {
        lateinit var done: () -> Unit
        steps.add { done = it }
        steps.add { log += "終わり" }
        steps.close()
        done()
        steps.add { log += "落ち着いた後" }
        assertFalse(steps.isOpen)
        assertEquals(emptyList<String>(), log)
    }
}
