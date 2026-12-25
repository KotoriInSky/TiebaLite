package com.huanchengfly.tieba.post.ui.page.forum

import org.junit.Assert.assertEquals
import org.junit.Test

class ForumFabFunctionsTest {
    @Test
    fun showsAllButtonsByDefault() {
        assertEquals(ForumFabFunctions.All, ForumFabFunctions.resolve(null, null))
        assertEquals(ForumFabFunctions.All, ForumFabFunctions.resolve(null, "post"))
        assertEquals(ForumFabFunctions.All, ForumFabFunctions.resolve(null, "refresh"))
    }

    @Test
    fun staysHiddenAfterUpdateWhenItWasHidden() {
        assertEquals(emptySet<String>(), ForumFabFunctions.resolve(null, "hide"))
    }

    @Test
    fun newChoiceWinsOverOldOne() {
        assertEquals(setOf("refresh"), ForumFabFunctions.resolve(setOf("refresh"), "hide"))
        assertEquals(emptySet<String>(), ForumFabFunctions.resolve(emptySet(), "post"))
    }

    @Test
    fun ignoresUnknownEntries() {
        assertEquals(setOf("post"), ForumFabFunctions.resolve(setOf("post", "other"), null))
    }
}
