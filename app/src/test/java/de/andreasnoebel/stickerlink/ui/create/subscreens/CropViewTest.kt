package de.andreasnoebel.stickerlink.ui.create.subscreens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import de.andreasnoebel.stickerlink.libwebp.ImageShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class CropViewTest {

    private val part = Rect(0.2f, 0.2f, 0.8f, 0.8f)

    private fun drag(from: Offset, to: Offset, part: Rect = this.part) =
        part.sidesAt(from, 0.1f, 0.1f)?.let { part.dragged(it, to - from) }

    private fun assertRect(expected: Rect, actual: Rect?) {
        for (side in listOf(Rect::left, Rect::top, Rect::right, Rect::bottom)) {
            assertEquals("$actual", side.get(expected), side.get(actual!!), 0.001f)
        }
    }

    @Test
    fun cornersAndSidesCanBeDragged() {
        assertRect(Rect(0.1f, 0.3f, 0.8f, 0.8f), drag(Offset(0.2f, 0.2f), Offset(0.1f, 0.3f)))
        assertRect(Rect(0.2f, 0.2f, 0.9f, 0.8f), drag(Offset(0.85f, 0.5f), Offset(0.95f, 0.1f)))
        assertEquals(null, drag(Offset(0.05f, 0.5f), Offset(0.5f, 0.5f)))
    }

    @Test
    fun rectangleStaysInsideAndKeepsItsSizeWhenMoved() {
        assertRect(Rect(0.4f, 0f, 1f, 0.6f), drag(Offset(0.5f, 0.5f), Offset(1f, 0f)))
    }

    @Test
    fun rectangleCanNotDisappear() {
        assertRect(Rect(0.75f, 0.75f, 0.8f, 0.8f), drag(Offset(0.2f, 0.2f), Offset(1f, 1f)))
        val small = Rect(0.5f, 0.5f, 0.55f, 0.55f)
        assertRect(Rect(0.5f, 0.5f, 0.9f, 0.9f), drag(Offset(0.55f, 0.55f), Offset(0.9f, 0.9f), small))
    }

    @Test
    fun partIsTheSameInEveryDirection() {
        for (turns in 0..3) for (mirrored in listOf(false, true)) {
            val shape = ImageShape(turns, mirrored).withPartInView(Rect(0.1f, 0.2f, 0.5f, 0.9f))
            assertRect(Rect(0.1f, 0.2f, 0.5f, 0.9f), shape.partInView())
            assertTrue("$shape", shape.isValid)
        }
    }

    @Test
    fun drawnLineBecomesAnOutline() {
        val circle = List(5_000) {
            val angle = 2 * PI * it / 5_000
            Offset(0.5f + 0.3f * cos(angle).toFloat(), 0.5f + 0.2f * sin(angle).toFloat())
        }
        val shape = ImageShape(quarterTurns = 1).cutOut(circle)!!
        assertRect(Rect(0.2f, 0.3f, 0.8f, 0.7f), shape.partInView())
        assertTrue("${shape.outline.size}", shape.isValid && shape.outline.size in 100..2_000)

        assertEquals(null, ImageShape().cutOut(listOf(Offset(0.5f, 0.5f))))
        assertEquals(null, ImageShape().cutOut(List(20) { Offset(it / 20f, 0.5f) }))
    }
}
