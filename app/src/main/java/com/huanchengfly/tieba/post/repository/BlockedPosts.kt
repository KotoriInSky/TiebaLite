package com.huanchengfly.tieba.post.repository

import android.content.Context
import androidx.core.content.edit
import com.huanchengfly.tieba.post.App
import com.huanchengfly.tieba.post.api.GuestApi
import com.huanchengfly.tieba.post.utils.appPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** Finds out which posts of the user only the user can see. The server does not tell. */
object BlockedPosts {
    /** Checks 20 seconds, 2 minutes and 5 minutes after posting. */
    private val PAUSES_MILLIS = listOf(20_000L, 100_000L, 180_000L)
    private const val MAX_ITEMS = 200
    private const val KEY = "items"

    // Outlives the page, as the user will have left it by then
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // One change at a time, and none before the saved ones are loaded
    @OptIn(ExperimentalCoroutinesApi::class)
    private val storage = Dispatchers.IO.limitedParallelism(1)

    private val preferences by lazy {
        App.INSTANCE.getSharedPreferences("blocked_posts", Context.MODE_PRIVATE)
    }

    private val guest = GuestView(page = GuestApi::page, floor = GuestApi::floor)

    private val rechecked = ConcurrentHashMap.newKeySet<PostedItem>()

    private val _items = MutableStateFlow(emptySet<PostedItem>())
    val items: StateFlow<Set<PostedItem>> = _items.asStateFlow()

    init {
        scope.launch(storage) {
            _items.value = decodeItems(preferences.getString(KEY, null).orEmpty())
        }
    }

    fun checkAfterPosting(item: PostedItem) {
        if (!App.INSTANCE.appPreferences.checkPostVisibility) return
        scope.launch {
            if (isBlockedAfterPosting(PAUSES_MILLIS) { guest.canSee(item) }) {
                update { it + item }
            }
        }
    }

    /** Posts can come back, so one that is shown as blocked is checked again, once in each run. */
    fun recheck(item: PostedItem) {
        if (!rechecked.add(item)) return
        scope.launch {
            val isVisible = runCatchingExceptions { guest.canSee(item) }.getOrNull()
            if (isVisible == true) update { it - item }
        }
    }

    private suspend fun update(change: (Set<PostedItem>) -> Set<PostedItem>) = withContext(storage) {
        val items = change(_items.value).toList().takeLast(MAX_ITEMS).toSet()
        _items.value = items
        preferences.edit { putString(KEY, items.encodeItems()) }
    }
}
