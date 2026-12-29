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

import io.github.ajichama.citrusbrowser.adblock.service.AbpUpdateProgress.Stage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class AbpUpdateProgressTest {
    private val progress = AbpUpdateProgress()

    private fun stages(vararg ids: Int) = ids.map { progress.state.value.stageOf(it) }

    @Test
    fun bulkUpdateMovesEachSubscriptionFromWaitingToRunningToIdle() = runBlocking {
        val seen = mutableListOf<List<Stage>>()
        progress.eachWaiting(listOf(1, 2, 3)) { id ->
            seen += stages(1, 2, 3)
            progress.running(id) { seen += stages(1, 2, 3) }
        }
        assertEquals(listOf(
            listOf(Stage.Waiting, Stage.Waiting, Stage.Waiting),
            listOf(Stage.Running, Stage.Waiting, Stage.Waiting),
            listOf(Stage.Idle, Stage.Waiting, Stage.Waiting),
            listOf(Stage.Idle, Stage.Running, Stage.Waiting),
            listOf(Stage.Idle, Stage.Idle, Stage.Waiting),
            listOf(Stage.Idle, Stage.Idle, Stage.Running),
        ), seen)
        assertFalse(progress.state.value.isActive)
    }

    @Test
    fun failureLeavesNothingWaitingOrRunning() = runBlocking {
        val result = runCatching {
            progress.eachWaiting(listOf(1, 2)) { id -> progress.running(id) { throw IOException("test") } }
        }
        assertTrue(result.exceptionOrNull() is IOException)
        assertEquals(AbpUpdateProgress.State(), progress.state.value)
    }

    @Test
    fun anotherUpdateWaitingForTheSameSubscriptionKeepsWaiting() = runBlocking {
        progress.eachWaiting(listOf(1)) {
            progress.eachWaiting(listOf(1, 2)) { }
            assertEquals(listOf(Stage.Waiting, Stage.Idle), stages(1, 2))
        }
        assertFalse(progress.state.value.isActive)
    }
}
