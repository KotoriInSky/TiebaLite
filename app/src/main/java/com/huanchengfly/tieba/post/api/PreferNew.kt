package com.huanchengfly.tieba.post.api

import com.huanchengfly.tieba.post.repository.runCatchingExceptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

/**
 * The server tells the nickname in Tieba only to clients like [ClientVersion.TIEBA_V12], older ones
 * get the user name instead. So this asks as the new client, and only if there is no
 * [usable][isUsable] answer as the [old] one.
 */
internal fun <T> preferNew(
    new: Flow<T>,
    old: Flow<T>,
    isUsable: (T) -> Boolean,
): Flow<T> = flow {
    val answer = runCatchingExceptions { new.first().takeIf(isUsable) }.getOrNull()
    emit(answer ?: old.first())
}
