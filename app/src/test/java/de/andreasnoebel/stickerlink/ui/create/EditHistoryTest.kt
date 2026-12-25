package de.andreasnoebel.stickerlink.ui.create

import de.andreasnoebel.stickerlink.libwebp.StickerEdit
import de.andreasnoebel.stickerlink.libwebp.StickerText
import de.andreasnoebel.stickerlink.ui.create.components.EditHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class EditHistoryTest {

    private var time = 0L
    private val history = EditHistory(StickerEdit(), now = { time })

    @Test
    fun oneMovementIsOneStep() {
        for (padding in 1..20) {
            time += 100
            history.change(StickerEdit(padding = padding))
        }
        time += 2_000
        history.change(StickerEdit(padding = 30))
        history.undo()
        assertEquals(StickerEdit(padding = 20), history.edit)
        history.undo()
        assertEquals(StickerEdit(), history.edit)
        assertFalse(history.canUndo)
        history.undo()
        assertEquals(StickerEdit(), history.edit)
    }

    @Test
    fun differentChangesAreSeparateSteps() {
        history.change(StickerEdit(padding = 5))
        history.change(StickerEdit(padding = 5, zoom = 2f))
        history.undo()
        assertEquals(StickerEdit(padding = 5), history.edit)
        // A change after undoing is a step of its own
        history.change(StickerEdit(padding = 6))
        history.undo()
        assertEquals(StickerEdit(padding = 5), history.edit)
    }

    @Test
    fun changesWithoutEffectAreIgnored() {
        history.change(StickerEdit())
        assertFalse(history.canUndo)
    }

    @Test
    fun amountOfStepsIsLimited() {
        repeat(200) {
            time += 2_000
            history.change(StickerEdit(padding = it + 1))
        }
        var steps = 0
        while (history.canUndo) {
            history.undo()
            steps++
        }
        assertEquals(50, steps)
    }

    @Test
    fun textsAreSeparateSteps() {
        val one = StickerText("One")
        val two = StickerText("Two")
        fun edit(vararg texts: StickerText) = StickerEdit().withTexts(texts.toList())
        history.change(edit(one))
        history.change(edit(one, StickerText()))
        history.change(edit(one, two))
        history.change(edit(one.copy(size = 100), two))
        history.change(edit(one.copy(size = 100), two.copy(size = 50)))
        // Two fingers change size and rotation together
        history.change(edit(one.copy(size = 100), two.copy(size = 60, rotation = 5f)))
        for (expected in listOf(
            edit(one.copy(size = 100), two), edit(one, two), edit(one, StickerText()), edit(one)
        )) {
            history.undo()
            assertEquals(expected, history.edit)
        }
    }
}
