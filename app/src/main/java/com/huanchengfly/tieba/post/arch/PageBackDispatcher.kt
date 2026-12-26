package com.huanchengfly.tieba.post.arch

import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedCallback
import androidx.activity.OnBackPressedDispatcher
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.NavigationEventInput

/**
 * Stands between the back gesture of the [window] and the pages in it. The pages only learn about
 * a gesture that is still going on if [isPredictive]. Otherwise they hear of it when it is done,
 * like of a press on a back button.
 *
 * Dialogs have a window and a dispatcher of their own, and are not affected.
 */
class PageBackDispatcher(
    private val window: OnBackPressedDispatcher,
    private val isPredictive: () -> Boolean,
    private val nanoTime: () -> Long = System::nanoTime,
) : NavigationEventDispatcherOwner {
    // Nothing in the pages wants it, so it is for the system: usually to leave the app
    override val navigationEventDispatcher = NavigationEventDispatcher { leave() }

    private var isWanted = false
    private var isFollowing = false
    private var completedNanos: Long? = null

    /** If the page moves with the finger, or still goes the rest of the way after it was lifted. */
    val isGestureShown: Boolean
        get() = isFollowing ||
                completedNanos?.let { nanoTime() - it < COMPLETION_NANOS } == true

    private val pages = object : NavigationEventInput() {
        override fun onHasEnabledHandlersChanged(hasEnabledHandlers: Boolean) {
            isWanted = hasEnabledHandlers
            update()
        }

        fun start(event: BackEventCompat) = dispatchOnBackStarted(event.toNavigationEvent())
        fun progress(event: BackEventCompat) = dispatchOnBackProgressed(event.toNavigationEvent())
        fun cancel() = dispatchOnBackCancelled()
        fun complete() = dispatchOnBackCompleted()
    }

    private val callback = object : OnBackPressedCallback(true) {
        override fun handleOnBackStarted(backEvent: BackEventCompat) {
            // For the whole gesture, even if the setting changes meanwhile
            isFollowing = isPredictive()
            if (isFollowing) pages.start(backEvent)
        }

        override fun handleOnBackProgressed(backEvent: BackEventCompat) {
            if (isFollowing) pages.progress(backEvent)
        }

        override fun handleOnBackCancelled() {
            if (isFollowing) pages.cancel()
            isFollowing = false
        }

        override fun handleOnBackPressed() {
            completedNanos = if (isFollowing) nanoTime() else null
            isFollowing = false
            pages.complete()
        }
    }

    init {
        window.addCallback(callback)
        navigationEventDispatcher.addInput(pages)
        update()
    }

    /**
     * To be called when the setting has changed. Without a callback the system shows a preview of
     * what is behind the app, so there has to be one if the user does not want previews.
     */
    fun update() {
        callback.isEnabled = isWanted || !isPredictive()
    }

    private fun leave() {
        callback.isEnabled = false
        window.onBackPressed()
        update()
    }

    private companion object {
        const val COMPLETION_NANOS = 400_000_000L
    }
}
