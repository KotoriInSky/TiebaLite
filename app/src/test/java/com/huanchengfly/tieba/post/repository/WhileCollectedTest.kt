package com.huanchengfly.tieba.post.repository

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingCommand
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class WhileCollectedTest {
    private val commands = ArrayList<SharingCommand>()
    private val collectors = MutableStateFlow(0)
    private val stopRequests = MutableStateFlow(0)

    private fun run(lingerMillis: Long, test: suspend () -> Unit) = runBlocking {
        val job = whileCollected(lingerMillis, stopRequests).command(collectors)
            .onEach { commands += it }
            .launchIn(this)
        delay(STEP)
        test()
        job.cancel()
    }

    private suspend fun collectors(count: Int) {
        collectors.value = count
        delay(STEP)
    }

    private suspend fun requestStop() {
        stopRequests.value++
        delay(STEP)
    }

    private val start = SharingCommand.START
    private val stop = SharingCommand.STOP_AND_RESET_REPLAY_CACHE

    @Test
    fun `nothing starts on its own`() = run(0) {
        requestStop()
        assertEquals(emptyList<SharingCommand>(), commands)
    }

    @Test
    fun `lingers between two collectors`() = run(LONG) {
        collectors(1)
        collectors(0)
        assertEquals(listOf(start), commands)
        collectors(1)
        assertEquals(listOf(start), commands)
    }

    @Test
    fun `stops after lingering`() = run(1) {
        collectors(1)
        collectors(0)
        assertEquals(listOf(start, stop), commands)
    }

    @Test
    fun `a request ends the lingering but not a collection`() = run(LONG) {
        collectors(1)
        requestStop()
        assertEquals(listOf(start), commands)
        collectors(0)
        assertEquals(listOf(start, stop), commands)

        collectors(1)
        collectors(0)
        assertEquals(listOf(start, stop, start), commands)
        requestStop()
        assertEquals(listOf(start, stop, start, stop), commands)
    }

    @Test
    fun `a request without a connection does not shorten the next one`() = run(LONG) {
        requestStop()
        collectors(1)
        collectors(0)
        assertEquals(listOf(start), commands)
    }

    private companion object {
        const val STEP = 50L
        const val LONG = 60_000L
    }
}
