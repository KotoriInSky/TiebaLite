package com.huanchengfly.tieba.post.arch

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Test

class IntentFlowTest {
    private sealed interface Intent {
        data object Load : Intent
        data object LoadMore : Intent
        data object Agree : Intent
    }

    /** Like a view model that gets [intents] right after it was made. */
    private suspend fun received(
        flow: MutableSharedFlow<Intent>,
        vararg intents: Intent
    ): List<Intent> {
        val scope = CoroutineScope(Dispatchers.Default + Job())
        val state = merge(
            flow.filterIsInstance<Intent.LoadMore>(),
            flow.filterIsInstance<Intent.Agree>(),
            flow.filterIsInstance<Intent.Load>(),
        )
            .scan(emptyList<Intent>()) { all, intent -> all + intent }
            .flowOn(Dispatchers.IO)
            .stateIn(scope, SharingStarted.Eagerly, emptyList())
        intents.forEach { flow.emit(it) }
        withTimeoutOrNull(2_000) { state.first { it.size >= intents.size } }
        return state.value.also { scope.cancel() }
    }

    @Test
    fun `the first intent is never lost`() = runBlocking {
        repeat(200) {
            assertEquals(listOf(Intent.Load), received(newIntentFlow(), Intent.Load))
        }
    }

    @Test
    fun `nothing arrives twice`() = runBlocking {
        val flow = newIntentFlow<Intent>()
        val all = received(flow, Intent.Load, Intent.Agree, Intent.LoadMore)
        delay(20)
        assertEquals(3, all.size)
        assertEquals(setOf(Intent.Load, Intent.Agree, Intent.LoadMore), all.toSet())
    }
}
