package com.huanchengfly.tieba.post.arch

import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UiStateFlowTest {
    private data class State(val isLoading: Boolean = true)

    @Test
    fun `a page that comes back shows what it had`() {
        val initial = State()
        val states = MutableStateFlow(initial)
        val flow = UiStateFlow(states, initial)
        assertNull(flow.restored)
        states.value = State(isLoading = false)
        assertEquals(State(isLoading = false), flow.restored)
        assertEquals(State(isLoading = false), flow.value)
    }
}
