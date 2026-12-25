package com.huanchengfly.tieba.post.ui.widgets.compose.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max

class KeyboardSpaceTest {
    private fun KeyboardSpace.height(keyboard: Int) = max(reserved, keyboard)

    @Test
    fun editorStaysInPlaceWhileKeyboardOpens() {
        val space = KeyboardSpace(1092, minPanelHeight = 700, waitForKeyboard = true)
        assertEquals(1092, space.height(0))
        for (current in listOf(0, 300, 800, 1092)) {
            space.onKeyboardChange(current, 1092)
            assertEquals(1092, space.height(current))
        }
        assertFalse(space.isWaiting)
        assertEquals(0, space.reserved)
    }

    @Test
    fun followsKeyboardOnceItIsOpen() {
        val space = KeyboardSpace(1092, minPanelHeight = 700, waitForKeyboard = true)
        space.onKeyboardChange(1092, 1092)
        for (current in listOf(900, 400, 0)) {
            space.onKeyboardChange(current, 0)
            assertEquals(current, space.height(current))
        }
    }

    @Test
    fun editorStaysInPlaceWhenPanelAndKeyboardSwap() {
        val space = KeyboardSpace(1092, minPanelHeight = 700, waitForKeyboard = false)
        space.onKeyboardChange(1092, 1092)

        space.showPanel()
        for (current in listOf(1092, 500, 0)) {
            space.onKeyboardChange(current, 0)
            assertEquals(1092, space.height(current))
        }

        space.waitForKeyboard()
        for (current in listOf(0, 600, 1092)) {
            space.onKeyboardChange(current, 1092)
            assertEquals(1092, space.height(current))
        }
    }

    @Test
    fun usesTheRealHeightOfADifferentKeyboard() {
        val space = KeyboardSpace(800, minPanelHeight = 700, waitForKeyboard = true)
        space.onKeyboardChange(0, 1092)
        assertEquals(1092, space.reserved)
        assertTrue(space.isWaiting)
        assertEquals(1092, space.keyboardHeight)
    }

    @Test
    fun panelIsNeverTooLow() {
        val space = KeyboardSpace(120, minPanelHeight = 700, waitForKeyboard = false)
        space.showPanel()
        assertEquals(700, space.reserved)
    }

    @Test
    fun releaseFreesTheRoom() {
        val space = KeyboardSpace(1092, minPanelHeight = 700, waitForKeyboard = true)
        space.release()
        assertEquals(0, space.reserved)
        assertFalse(space.isWaiting)
    }

    @Test
    fun raisedSheetGrowsFromItsOwnToTheFullHeight() {
        assertEquals(1800, raisedSheetHeight(fitted = 1800, full = 2500, fraction = 0f))
        assertEquals(2150, raisedSheetHeight(fitted = 1800, full = 2500, fraction = 0.5f))
        assertEquals(2500, raisedSheetHeight(fitted = 1800, full = 2500, fraction = 1f))
        // The keyboard closed in the meantime
        assertEquals(2500, raisedSheetHeight(fitted = 700, full = 2500, fraction = 1f))
        assertEquals(1000, raisedSheetHeight(fitted = 1800, full = 1000, fraction = 0f))
    }
}
