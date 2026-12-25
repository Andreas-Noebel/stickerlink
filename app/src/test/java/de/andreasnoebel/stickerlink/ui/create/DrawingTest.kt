package de.andreasnoebel.stickerlink.ui.create

import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.ui.geometry.Offset
import de.andreasnoebel.stickerlink.libwebp.DrawnLine
import de.andreasnoebel.stickerlink.libwebp.StickerEdit
import de.andreasnoebel.stickerlink.ui.create.components.EditHistory
import de.andreasnoebel.stickerlink.ui.create.components.Pen
import de.andreasnoebel.stickerlink.ui.create.components.withLine
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawingTest {

    private fun zigzag(points: Int) = List(points) { Offset(0.1f + it % 2 * 0.8f, it.toFloat() / points) }

    @Test
    fun linesAreAddedWithThePen() {
        val edit = StickerEdit().withLine(listOf(Offset(0.12345f, 0.5f), Offset(0.1236f, 0.5f)), Pen(20, 7))
        // The second point is too close
        assertEquals(listOf(DrawnLine(listOf(0.123f, 0.5f), 20, 7)), edit.drawing)
        assertTrue(edit.isValid)
        assertEquals(edit, Json.decodeFromString<StickerEdit>(Json.encodeToString(edit)))
        assertTrue(edit.withLine(zigzag(2), Pen(isEraser = true)).drawing.last().isEraser)
    }

    @Test
    fun nothingCanBeErasedWithoutADrawing() =
        assertEquals(StickerEdit(), StickerEdit().withLine(zigzag(2), Pen(isEraser = true)))

    @Test
    fun linesFarOutsideStayValid() =
        assertTrue(StickerEdit().withLine(listOf(Offset(-9f, 0f), Offset(0f, 9f)), Pen()).isValid)

    @Test
    fun drawingCanNotGrowForever() {
        var edit = StickerEdit()
        repeat(4) { edit = edit.withLine(zigzag(5_000), Pen(2)) }
        assertEquals(DrawnLine.MAX_POINTS, edit.drawnPoints)
        assertTrue(edit.isValid)
        assertEquals(edit, edit.withLine(zigzag(2), Pen()))
    }

    @Test
    fun damagedLinesAreRecognized() {
        for (line in listOf(
            DrawnLine(emptyList(), 5), DrawnLine(listOf(0f), 5), DrawnLine(listOf(0f, 9f), 5),
            DrawnLine(listOf(0f, Float.NaN), 5), DrawnLine(listOf(0f, 0f), 0)
        )) assertFalse("$line", StickerEdit(drawing = listOf(line)).isValid)
    }

    @Test
    fun largeDrawingsCanBeKeptWhileTheAppIsClosed() {
        val history = EditHistory(StickerEdit(), now = { 0 })
        repeat(20) { history.change(history.edit.withLine(zigzag(1_000), Pen(2)), isSingleStep = true) }
        val saved = with(EditHistory.Saver) { SaverScope { true }.save(history) }!!
        @Suppress("UNCHECKED_CAST")
        val length = (saved as List<String>).sumOf { it.length }
        assertTrue("$length", length < 400_000)
        val restored = EditHistory.Saver.restore(saved)!!
        assertEquals(history.edit, restored.edit)

        // Small changes keep all of their steps
        val small = EditHistory(StickerEdit(), now = { 0 })
        repeat(20) { small.change(StickerEdit(padding = it + 1), isSingleStep = true) }
        val steps = with(EditHistory.Saver) { SaverScope { true }.save(small) } as List<*>
        assertEquals(21, steps.size)
    }
}
