package com.huanchengfly.tieba.post.api

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class PreferNewTest {
    private fun <T> failing(message: String): Flow<T> = flow { throw IOException(message) }

    private fun ask(new: Flow<String>, old: Flow<String>) = runBlocking {
        preferNew(new, old) { it.isNotEmpty() }.toList()
    }

    @Test
    fun `asks the old way only without a usable answer`() {
        assertEquals(listOf("new"), ask(flowOf("new"), failing("not needed")))
        assertEquals(listOf("old"), ask(flowOf(""), flowOf("old")))
        assertEquals(listOf("old"), ask(failing("new"), flowOf("old")))
    }

    @Test
    fun `tells why nothing works`() {
        val error = assertThrows(IOException::class.java) { ask(failing("new"), failing("old")) }
        assertEquals("old", error.message)
    }
}
