package de.andreasnoebel.stickerlink.libwebp

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageShapeTest {

    private val all = (0..3).flatMap { listOf(ImageShape(it), ImageShape(it, isMirrored = true)) }

    @Test
    fun pointsAreTurnedAndMirroredAsSeen() {
        for (shape in all) {
            val (x, y) = shape.toView(0.2f, 0.3f)
            val (turnedX, turnedY) = shape.turned().toView(0.2f, 0.3f)
            assertEquals("$shape", 1 - y, turnedX, 0.001f)
            assertEquals("$shape", x, turnedY, 0.001f)
            val (mirroredX, mirroredY) = shape.mirrored().toView(0.2f, 0.3f)
            assertEquals("$shape", 1 - x, mirroredX, 0.001f)
            assertEquals("$shape", y, mirroredY, 0.001f)
            val (oldX, oldY) = shape.toOriginal(x, y)
            assertEquals("$shape", 0.2f, oldX, 0.001f)
            assertEquals("$shape", 0.3f, oldY, 0.001f)
        }
    }

    @Test
    fun fourTurnsAndTwoMirrorsChangeNothing() {
        val edit = StickerEdit(offsetX = 0.1f, offsetY = 0.2f, shape = ImageShape(left = 0.5f))
        assertEquals(edit, edit.turned().turned().turned().turned())
        assertEquals(edit, edit.mirrored().mirrored())
        assertEquals(edit.turned().turned().mirrored(), edit.mirrored().turned().turned())
        assertEquals(StickerEdit(), StickerEdit().mirrored().mirrored())
    }

    @Test
    fun sizeDependsOnPartAndRotation() {
        assertEquals(50 to 100, ImageShape(left = 0.5f).sizeOf(100, 100))
        assertEquals(100 to 50, ImageShape(1, left = 0.5f).sizeOf(100, 100))
        assertEquals(1 to 1, ImageShape(left = 0.95f, top = 0.95f).sizeOf(2, 2))
    }

    @Test
    fun damagedValuesAreRecognized() {
        val outline = listOf(0f, 0f, 1f, 0f, 1f, 1f)
        assertTrue(all.all { it.isValid } && ImageShape(outline = outline).isValid)
        for (shape in listOf(
            ImageShape(4), ImageShape(-1), ImageShape(left = 0.6f, right = 0.5f),
            ImageShape(top = -1f), ImageShape(right = Float.NaN), ImageShape(outline = listOf(0f, 1f)),
            ImageShape(outline = outline + 1f), ImageShape(outline = outline + listOf(2f, 0f))
        )) assertFalse("$shape", StickerEdit(shape = shape).isValid)
    }

    @Test
    fun shapeSurvivesSaving() {
        val edit = StickerEdit(shape = ImageShape(1, true, 0.1f, outline = List(6) { 0.5f }))
        assertEquals(edit, Json.decodeFromString<StickerEdit>(Json.encodeToString(edit)))
        assertEquals(ImageShape(), Json.decodeFromString<StickerEdit>("""{"zoom":2}""").shape)
    }
}
