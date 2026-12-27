package com.huanchengfly.tieba.post.ui.page.pictureeditor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureEditTest {
    private val sticker = PlacedSticker(1, "a", x = 0.2f, y = 0.3f, size = 0.1f, degrees = 10f)
    private val edit = PictureEdit(
        crop = PicturePart(0.1f, 0.2f, 0.5f, 0.9f),
        stickers = listOf(sticker)
    )

    private fun assertSame(expected: PicturePart, actual: PicturePart) {
        assertEquals(expected.left, actual.left, 1e-4f)
        assertEquals(expected.top, actual.top, 1e-4f)
        assertEquals(expected.right, actual.right, 1e-4f)
        assertEquals(expected.bottom, actual.bottom, 1e-4f)
    }

    private fun assertSame(expected: PictureEdit, actual: PictureEdit) {
        assertEquals(expected.isMirrored, actual.isMirrored)
        assertEquals(expected.quarterTurns, actual.quarterTurns)
        assertSame(expected.crop, actual.crop)
        expected.stickers.zip(actual.stickers).forEach { (a, b) ->
            assertEquals(a.x, b.x, 1e-4f)
            assertEquals(a.y, b.y, 1e-4f)
            assertEquals(0f, (b.degrees - a.degrees) % 360, 1e-3f)
        }
    }

    /** Where a point of the original picture ends up, in the order the editor draws it. */
    private fun PictureEdit.place(x: Float, y: Float): Pair<Float, Float> {
        var point = (if (isMirrored) 1 - x else x) to y
        repeat(quarterTurns) { point = 1 - point.second to point.first }
        return point
    }

    @Test
    fun fourTurnsChangeNothing() {
        assertSame(edit, edit.turned().turned().turned().turned())
        assertSame(edit, edit.mirrored().mirrored())
        assertSame(edit.turned(), edit.turned().mirrored().mirrored())
    }

    @Test
    fun mirroringSwapsLeftAndRightOfWhatIsSeen() {
        var turned = PictureEdit()
        repeat(4) {
            val (x, y) = turned.place(0.2f, 0.3f)
            val (mirroredX, mirroredY) = turned.mirrored().place(0.2f, 0.3f)
            assertEquals(1 - x, mirroredX, 1e-4f)
            assertEquals(y, mirroredY, 1e-4f)
            turned = turned.turned()
        }
    }

    @Test
    fun stickersStayOnTheSameSpotOfThePicture() {
        var current = edit
        listOf(
            PictureEdit::turned, PictureEdit::mirrored, PictureEdit::turned,
            PictureEdit::turned, PictureEdit::mirrored, PictureEdit::turned
        ).forEach { change ->
            current = change(current)
            val (x, y) = current.place(sticker.x, sticker.y)
            assertEquals(x, current.stickers.single().x, 1e-4f)
            assertEquals(y, current.stickers.single().y, 1e-4f)
        }
    }

    @Test
    fun theCropFrameStaysInThePicture() {
        val part = PicturePart(0.2f, 0.2f, 0.6f, 0.6f)
        assertSame(
            PicturePart(0.6f, 0f, 1f, 0.4f),
            part.dragged(CropSides.All, 5f, -5f, 0.1f, 0.1f)
        )
        assertSame(
            PicturePart(0f, 0.2f, 0.6f, 1f),
            part.dragged(CropSides(left = true, bottom = true), -5f, 5f, 0.1f, 0.1f)
        )
        assertSame(
            PicturePart(0.5f, 0.2f, 0.6f, 0.6f),
            part.dragged(CropSides(left = true), 5f, 5f, 0.1f, 0.1f)
        )
        // Already smaller than allowed
        assertSame(part, part.dragged(CropSides(left = true), 5f, 0f, 0.8f, 0.8f))
    }

    @Test
    fun fingersHoldTheNearestSides() {
        val part = PicturePart(0.2f, 0.2f, 0.6f, 0.6f)
        fun at(x: Float, y: Float) = CropSides.at(part, x, y, 0.05f, 0.05f)
        assertEquals(CropSides(left = true, top = true), at(0.17f, 0.22f))
        assertEquals(CropSides(right = true), at(0.62f, 0.4f))
        assertEquals(CropSides.All, at(0.4f, 0.4f))
        assertTrue(at(0.8f, 0.4f).isNone)
        val small = CropSides.at(PicturePart(0.4f, 0.4f, 0.42f, 0.42f), 0.43f, 0.39f, 0.05f, 0.05f)
        assertEquals(CropSides(right = true, top = true), small)
    }

    @Test
    fun theVisiblePartFillsTheArea() {
        val part = PicturePart(0.5f, 0f, 1f, 0.5f)
        val frame = PictureFrame.fit(400f, 200f, part, 220f, 500f, 10f)
        assertEquals(10f, frame.toScreenX(part.left), 1e-3f)
        assertEquals(210f, frame.toScreenX(part.right), 1e-3f)
        assertEquals(200f, frame.toScreenY(part.top), 1e-3f)
        assertEquals(300f, frame.toScreenY(part.bottom), 1e-3f)
    }

    private val frame = PictureFrame(100f, 50f, 1000f, 500f)

    private fun PlacedSticker.moved(
        pivotX: Float = 0f, pivotY: Float = 0f, panX: Float = 0f, panY: Float = 0f,
        zoom: Float = 1f, turn: Float = 0f
    ) = transformed(
        frame, PicturePart.Whole, pivotX, pivotY, panX, panY, zoom, turn, 0.05f, 2f
    )

    @Test
    fun stickersFollowTheFingers() {
        val moved = sticker.moved(panX = 100f, panY = -50f)
        assertEquals(0.3f, moved.x, 1e-4f)
        assertEquals(0.2f, moved.y, 1e-4f)
        // Around the middle nothing moves
        val box = sticker.boxIn(frame, 1f)
        val turned = sticker.moved(box.centerX, box.centerY, zoom = 2f, turn = 45f)
        assertEquals(sticker.x, turned.x, 1e-4f)
        assertEquals(sticker.y, turned.y, 1e-4f)
        assertEquals(0.2f, turned.size, 1e-4f)
        assertEquals(55f, turned.degrees, 1e-4f)
        // The point under the fingers stays under them
        val (cornerX, cornerY) = box.corner(right = true, bottom = true)
        val (newX, newY) = sticker.moved(cornerX, cornerY, zoom = 2f, turn = 30f)
            .boxIn(frame, 1f).corner(right = true, bottom = true)
        assertEquals(cornerX, newX, 0.1f)
        assertEquals(cornerY, newY, 0.1f)
    }

    @Test
    fun stickersCannotGetLost() {
        assertEquals(1f, sticker.moved(panX = 1e6f).x, 0f)
        assertEquals(0.05f, sticker.moved(zoom = 0.001f).size, 1e-4f)
        assertEquals(2f, sticker.moved(zoom = 1000f).size, 1e-4f)
    }

    @Test
    fun touchesHitTurnedStickers() {
        val box = StickerBox(100f, 100f, width = 200f, height = 20f, degrees = 90f)
        assertTrue(box.contains(100f, 190f, minReach = 5f))
        assertFalse(box.contains(190f, 100f, minReach = 5f))
        assertTrue(box.contains(120f, 100f, minReach = 24f))
    }

    @Test
    fun anEditedPictureKeepsItsPlace() {
        assertEquals(listOf("a", "x", "c"), listOf("a", "b", "c").replacePicture("b", "x"))
        assertEquals(listOf("a", "c"), listOf("a", "b", "c").replacePicture("b", "a"))
        assertTrue(isReplacement(listOf("a", "b"), listOf("a", "x")))
        assertFalse(isReplacement(listOf("a", "b"), listOf("a")))
        assertFalse(isReplacement(listOf("a", "b"), listOf("a", "b")))
        assertFalse(isReplacement(listOf("a", "b"), listOf("b", "a")))
    }
}
