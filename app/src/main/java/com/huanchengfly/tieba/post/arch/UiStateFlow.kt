package com.huanchengfly.tieba.post.arch

import kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi
import kotlinx.coroutines.flow.StateFlow

/** The state of a page, that knows if anything has happened to it since it was opened. */
@OptIn(ExperimentalForInheritanceCoroutinesApi::class)
class UiStateFlow<T : Any>(
    private val flow: StateFlow<T>,
    private val initialState: T,
) : StateFlow<T> by flow {
    /**
     * What to show at once when the user comes back to the page. Null for a new one, that begins
     * with what it was opened with instead.
     */
    val restored: T?
        get() = flow.value.takeIf { it !== initialState }
}
