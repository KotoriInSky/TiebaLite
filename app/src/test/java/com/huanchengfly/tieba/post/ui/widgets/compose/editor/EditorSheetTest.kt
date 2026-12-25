package com.huanchengfly.tieba.post.ui.widgets.compose.editor

import androidx.compose.foundation.gestures.DraggableAnchors
import org.junit.Assert.assertEquals
import org.junit.Test

class EditorSheetTest {
    private val anchors = DraggableAnchors {
        EditorSheetValue.Hidden at 2000f
        EditorSheetValue.Open at 900f
        EditorSheetValue.Full at 100f
    }

    private fun release(offset: Float, velocity: Float = 0f) =
        anchors.valueAfterFling(offset, velocity, minFlingVelocity = 300f)

    @Test
    fun slowReleaseGoesToTheClosestPosition() {
        assertEquals(EditorSheetValue.Open, release(offset = 700f))
        assertEquals(EditorSheetValue.Full, release(offset = 300f))
        assertEquals(EditorSheetValue.Hidden, release(offset = 1800f))
        assertEquals(EditorSheetValue.Open, release(offset = 700f, velocity = -299f))
    }

    @Test
    fun flingGoesToTheNextPositionInItsDirection() {
        assertEquals(EditorSheetValue.Full, release(offset = 850f, velocity = -800f))
        assertEquals(EditorSheetValue.Open, release(offset = 150f, velocity = 800f))
        assertEquals(EditorSheetValue.Hidden, release(offset = 950f, velocity = 800f))
        assertEquals(EditorSheetValue.Open, release(offset = 1900f, velocity = -800f))
    }
}
