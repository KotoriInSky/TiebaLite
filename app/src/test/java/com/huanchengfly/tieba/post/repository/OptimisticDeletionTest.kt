package com.huanchengfly.tieba.post.repository

import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.io.IOException

class OptimisticDeletionTest {
    private val results = mutableListOf<Throwable?>()
    private val deletion =
        OptimisticDeletion(CoroutineScope(Dispatchers.Unconfined)) { results += it }

    @Test
    fun hidesAtOnceAndStaysHiddenAfterSuccess() {
        val answer = CompletableDeferred<Unit>()
        deletion.delete(1) { answer.await() }
        assertEquals(setOf(1L), deletion.hiddenIds.value)
        assertEquals(emptySet<Long>(), deletion.deletedIds.value)

        answer.complete(Unit)
        assertEquals(setOf(1L), deletion.hiddenIds.value)
        assertEquals(setOf(1L), deletion.deletedIds.value)
        assertEquals(1, results.size)
        assertNull(results.single())
    }

    @Test
    fun comesBackWhenRefused() {
        val answer = CompletableDeferred<Unit>()
        val error = IOException("refused")
        deletion.delete(1) { answer.await() }
        deletion.delete(2) { }
        answer.completeExceptionally(error)
        assertEquals(setOf(2L), deletion.hiddenIds.value)
        assertEquals(setOf(2L), deletion.deletedIds.value)
        assertEquals(listOf(null, error.message), results.map { it?.message })
    }

    @Test
    fun sendsOnlyOneRequestButAllowsAnotherTryAfterFailure() {
        var requests = 0
        val answer = CompletableDeferred<Unit>()
        deletion.delete(1) { requests++; answer.await() }
        deletion.delete(1) { requests++ }
        assertEquals(1, requests)

        answer.completeExceptionally(IOException())
        deletion.delete(1) { requests++ }
        assertEquals(2, requests)
        assertEquals(setOf(1L), deletion.deletedIds.value)
    }

    @Test
    fun listsKeepTheirIdentityWithoutAMatch() {
        val list = persistentListOf(1L, 2L, 3L)
        assertSame(list, list.without(setOf(4L)) { it })
        assertEquals(listOf(1L, 3L), list.without(setOf(2L)) { it })
    }
}
