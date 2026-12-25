package com.huanchengfly.tieba.post.arch

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import com.huanchengfly.tieba.post.utils.PickMediasRequest
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Test

class GlobalEventTest {
    private object NoNodes : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) {}
        override fun insertBottomUp(index: Int, instance: Unit) {}
        override fun remove(index: Int, count: Int) {}
        override fun move(from: Int, to: Int, count: Int) {}
        override fun onClear() {}
    }

    @Test
    fun `a listener hears every event once, also after recompositions`() = runBlocking {
        val clock = BroadcastFrameClock()
        val job = Job()
        // The scope around it is there on purpose, like in an activity
        withContext(clock + job) {
            val recomposer = Recomposer(coroutineContext)
            val running = launch { recomposer.runRecomposeAndApplyChanges() }
            var version by mutableIntStateOf(0)
            val heard = mutableListOf<String>()
            val composition = Composition(NoNodes, recomposer)
            composition.setContent {
                val current = version
                onGlobalEvent<GlobalEvent.StartSelectImages> { heard += "$current ${it.id}" }
                onGlobalEvent<GlobalEvent.StartActivityForResult> { heard += "other" }
            }
            delay(50)
            emitGlobalEvent(GlobalEvent.StartSelectImages("a", 9, PickMediasRequest.ImageOnly))
            delay(50)
            assertEquals(listOf("0 a"), heard)

            repeat(3) {
                version++
                Snapshot.sendApplyNotifications()
                delay(20)
                clock.sendFrame(System.nanoTime())
                delay(20)
            }
            emitGlobalEvent(GlobalEvent.StartSelectImages("b", 9, PickMediasRequest.ImageOnly))
            delay(50)
            assertEquals(listOf("0 a", "3 b"), heard)

            composition.dispose()
            emitGlobalEvent(GlobalEvent.StartSelectImages("c", 9, PickMediasRequest.ImageOnly))
            delay(50)
            assertEquals(2, heard.size)
            recomposer.cancel()
            running.cancel()
        }
        job.cancel()
    }
}
