package com.huanchengfly.tieba.post.ui.widgets.compose

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AppToastTest {
    private val hostA = Any()
    private val hostB = Any()

    @After
    fun tearDown() {
        AppToast.detachHost(hostA)
        AppToast.detachHost(hostB)
    }

    @Test
    fun hostStackPriority_attachDetachAndReattachWithoutDuplicates() {
        assertNull(AppToast.activeHost.value)

        AppToast.attachHost(hostA)
        assertSame(hostA, AppToast.activeHost.value)

        AppToast.attachHost(hostB)
        assertSame(hostB, AppToast.activeHost.value)

        AppToast.detachHost(hostB)
        assertSame(hostA, AppToast.activeHost.value)

        AppToast.attachHost(hostB)
        assertSame(hostB, AppToast.activeHost.value)

        AppToast.attachHost(hostA)
        assertSame(hostA, AppToast.activeHost.value)

        AppToast.detachHost(hostA)
        assertSame(hostB, AppToast.activeHost.value)

        AppToast.detachHost(hostB)
        assertNull(AppToast.activeHost.value)
    }

    @Test
    fun detachingLastHost_clearsActiveHostAndCurrentToast() {
        AppToast.attachHost(hostA)
        assertTrue(AppToast.showIfHosted("Hello"))
        assertNotNull(AppToast.current.value)

        AppToast.detachHost(hostA)
        assertNull(AppToast.activeHost.value)
        assertNull(AppToast.current.value)
    }

    @Test
    fun dismiss_clearsCurrentOnlyWhenIdMatches() {
        AppToast.attachHost(hostA)
        assertTrue(AppToast.showIfHosted("First"))
        val first = requireNotNull(AppToast.current.value)

        assertTrue(AppToast.showIfHosted("Second"))
        val second = requireNotNull(AppToast.current.value)

        AppToast.dismiss(first.id)
        assertEquals(second, AppToast.current.value)

        AppToast.dismiss(second.id)
        assertNull(AppToast.current.value)
    }

    @Test
    fun showIfHosted_ignoresBlankNullAndUnattachedHost() {
        assertFalse(AppToast.showIfHosted("Unattached"))
        assertNull(AppToast.current.value)

        AppToast.attachHost(hostA)
        assertFalse(AppToast.showIfHosted(null))
        assertFalse(AppToast.showIfHosted("   "))
        assertNull(AppToast.current.value)

        assertTrue(AppToast.showIfHosted("  Saved  ", durationMillis = 3500L))
        val current = requireNotNull(AppToast.current.value)
        assertEquals("Saved", current.message)
        assertEquals(3500L, current.durationMillis)

        assertFalse(AppToast.showIfHosted("  "))
        assertEquals(current, AppToast.current.value)
    }
}
