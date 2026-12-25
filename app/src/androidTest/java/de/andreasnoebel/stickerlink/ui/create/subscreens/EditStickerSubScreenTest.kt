package de.andreasnoebel.stickerlink.ui.create.subscreens

import android.graphics.Bitmap
import android.graphics.Color
import android.view.KeyEvent
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.andreasnoebel.stickerlink.libwebp.ImageFrame
import de.andreasnoebel.stickerlink.libwebp.ImageShape
import de.andreasnoebel.stickerlink.libwebp.StickerEdit
import de.andreasnoebel.stickerlink.libwebp.StickerFont
import de.andreasnoebel.stickerlink.libwebp.StickerRenderer
import de.andreasnoebel.stickerlink.libwebp.StickerText
import de.andreasnoebel.stickerlink.libwebp.StickerTrim
import de.andreasnoebel.stickerlink.ui.create.components.asRotation
import de.andreasnoebel.stickerlink.ui.create.components.newTextPosition
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditStickerSubScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private var result: Pair<StickerEdit, Boolean>? = null
    private val frames = List(2) {
        ImageFrame(
            Bitmap.createBitmap(64, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }, 100
        )
    }

    @OptIn(ExperimentalComposeUiApi::class)
    private fun show(edit: StickerEdit = StickerEdit(), frames: List<ImageFrame>? = this.frames) {
        compose.setContent {
            // The keyboard would move the buttons at the moment they are tapped
            InterceptPlatformTextInput({ _, _ -> awaitCancellation() }) {
                EditStickerSubScreen(edit, frames, onDone = { a, b -> result = a to b })
            }
        }
        if (!frames.isNullOrEmpty()) compose.waitUntil(5_000) {
            runCatching { compose.onNodeWithContentDescription("Preview").assertIsDisplayed() }
                .isSuccess
        }
    }

    private fun setSlider(name: String, value: Float) =
        compose.onNodeWithContentDescription(name).performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(value) }

    @Test
    fun settingsArePassedOn() {
        show()
        setSlider("Size", 150f)
        setSlider("Padding", 16f)
        setSlider("Border", 12f)
        compose.onNodeWithContentDescription("Black").performScrollTo().performClick()
        compose.onNodeWithText("Use padding and border for all stickers")
            .performScrollTo().performClick()
        compose.onNodeWithText("Done").performClick()
        assertEquals(
            StickerEdit(zoom = 1.5f, padding = 16, borderWidth = 12, borderColor = Color.BLACK) to true,
            result
        )
    }

    @Test
    fun pickingAColorAddsABorder() {
        show()
        compose.onNodeWithContentDescription("White").performScrollTo().performClick()
        compose.onNodeWithText("Done").performClick()
        assertEquals(StickerEdit(borderWidth = 8) to false, result)
    }

    @Test
    fun imageCanBeMovedAndReset() {
        show()
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Reset").assertIsNotEnabled()
        InstrumentationRegistry.getInstrumentation()
            .sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.onNodeWithContentDescription("Preview").performTouchInput {
            swipe(center, center + Offset(width / 4f, 0f))
        }
        compose.onNodeWithText("Done").performClick()
        val edit = result!!.first
        assertTrue("$edit", edit.offsetX in 0.15f..0.26f && edit.offsetY == 0f)

        reset()
        compose.onNodeWithText("Done").performClick()
        assertEquals(StickerEdit() to false, result)
    }

    @Test
    fun slidersFollowReset() {
        show()
        setSlider("Size", 150f)
        setSlider("Padding", 16f)
        reset()
        for ((name, value, range) in listOf(
            Triple("Size", 100f, 50f..300f), Triple("Padding", 0f, 0f..96f)
        )) {
            compose.onNodeWithContentDescription(name)
                .assertRangeInfoEquals(ProgressBarRangeInfo(value, range))
        }
    }

    @Test
    fun textCanBeAddedAndMoved() {
        show()
        compose.onNodeWithText("Text").performClick()
        compose.onNodeWithText("Text on the sticker").performTextInput("Hello")
        setSlider("Size", 100f)
        pickTextColor("Yellow")
        compose.onNodeWithContentDescription("Preview").performTouchInput {
            swipe(center, center - Offset(0f, height / 2f))
        }
        compose.onNodeWithText("Done").performClick()
        val edit = result!!.first
        assertEquals("Hello", edit.text.content)
        assertEquals(100, edit.text.size)
        assertEquals(0xFFFDD835.toInt(), edit.text.color)
        assertTrue("$edit", edit.text.centerY in 0.3f..0.5f && edit.text.centerX == 0.5f)
        // Only the text has been moved
        assertEquals(StickerEdit(), edit.copy(text = StickerText()))
    }

    @Test
    fun missingTextCanNotBeMoved() {
        val text = StickerText()
        assertEquals(text, text.transformedBy(Offset(0.5f, 0.5f), 2f))
    }

    @Test
    fun missingImageCanNotBeEdited() {
        show(frames = emptyList())
        compose.onNodeWithText("This sticker could not be loaded.").assertIsDisplayed()
        compose.onNodeWithText("Done").assertIsNotEnabled()
    }

    @Test
    fun imageCanNotGetLost() {
        val moved = StickerEdit().transformedBy(Offset(5f, -5f), 0.1f, 64, 32)
        assertEquals(0.5f, moved.zoom)
        // Half of its width, or a quarter of its height, reaches at least 10 % into the sticker
        assertEquals(0.65f, moved.offsetX, 0.001f)
        assertEquals(-0.525f, moved.offsetY, 0.001f)
        assertEquals(3f, StickerEdit().transformedBy(Offset.Zero, 100f, 1, 1).zoom)
    }

    private fun reset() {
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Reset").performClick()
    }

    private fun longAnimation() = List(30) { ImageFrame(frames[0].image, 500) }

    private fun setEnd(name: String, value: Float) = compose.onNodeWithContentDescription(name)
        .performSemanticsAction(SemanticsActions.SetProgress) { it(value) }

    @Test
    fun animationCanBeTrimmed() {
        show(frames = longAnimation())
        compose.onNodeWithText("Trim").performClick()
        compose.onNodeWithText("0.0 s to 10.0 s").assertIsDisplayed()
        compose.onNodeWithText("10.0 of 10 s").assertIsDisplayed()

        setEnd("Range start", 8_000f)
        compose.onNodeWithText("8.0 s to 10.0 s").assertIsDisplayed()
        setEnd("Range end", 14_000f)
        compose.onNodeWithText("6.0 of 10 s").assertIsDisplayed()
        compose.onNodeWithText("2×").performClick()
        compose.onNodeWithText("3.0 of 10 s").assertIsDisplayed()
        compose.onNodeWithText("Done").performClick()
        assertEquals(StickerEdit(trim = StickerTrim(8_000, 14_000, 2f)) to false, result)
    }

    @Test
    fun endsCanBeDragged() {
        show(frames = longAnimation())
        compose.onNodeWithText("Trim").performClick()
        val left = compose.onNodeWithContentDescription("Range start")
        left.performTouchInput { swipe(center, center + Offset(400f, 0f)) }
        compose.onNodeWithText("Done").performClick()
        val trim = result!!.first.trim
        assertTrue("$trim", trim.start in 3_000..9_000)
    }

    @Test
    fun stillImagesCanNotBeTrimmed() {
        show(frames = frames.take(1))
        compose.onNodeWithText("Text").assertIsDisplayed()
        compose.onNodeWithText("Trim").assertDoesNotExist()
    }

    @Test
    fun changesCanBeUndone() {
        show()
        compose.onNodeWithContentDescription("Undo").assertIsNotEnabled()
        setSlider("Size", 150f)
        setSlider("Padding", 16f)
        reset()
        fun edit(): StickerEdit {
            compose.onNodeWithText("Done").performClick()
            return result!!.first
        }
        assertEquals(StickerEdit(), edit())
        compose.onNodeWithContentDescription("Undo").performClick()
        assertEquals(StickerEdit(zoom = 1.5f, padding = 16), edit())
        compose.onNodeWithContentDescription("Undo").performClick()
        assertEquals(StickerEdit(zoom = 1.5f), edit())
        compose.onNodeWithContentDescription("Undo").performClick()
        assertEquals(StickerEdit(), edit())
        compose.onNodeWithContentDescription("Undo").assertIsNotEnabled()
    }

    /** The colors are in a row that only scrolls sideways itself. */
    private fun pickTextColor(name: String) {
        compose.onNodeWithText("Drag the text", substring = true).performScrollTo()
        compose.onNodeWithContentDescription(name).performScrollTo().performClick()
    }

    private fun openText(vararg texts: StickerText) {
        show(StickerEdit().withTexts(texts.toList()))
        compose.onNodeWithText("Text").performClick()
    }

    private fun texts(): List<StickerText> {
        compose.onNodeWithText("Done").performClick()
        return result!!.first.texts
    }

    @Test
    fun severalTextsCanBeAdded() {
        openText()
        compose.onNodeWithText("Add text").assertIsNotEnabled()
        val field = compose.onNodeWithText("Text on the sticker")
        field.performTextInput("One")
        compose.onNodeWithText("Comic").performScrollTo().performClick()
        compose.onNodeWithText("Add text").performScrollTo().performClick()
        field.performScrollTo().performTextInput("Two")
        pickTextColor("Outline: Red")
        val (one, two) = texts()
        assertEquals("One" to "Two", one.content to two.content)
        assertEquals(StickerFont.COMIC, two.font)
        assertEquals(null to 0xFFE53935.toInt(), one.outlineColor to two.outlineColor)
        assertTrue("$one $two", two.centerY < one.centerY)

        // A blank text is not kept
        field.performScrollTo()
        compose.onNodeWithText("Add text").performScrollTo().performClick()
        compose.onNodeWithText("New text").assertIsDisplayed()
        assertEquals(listOf(one, two), texts())
        compose.onNodeWithText("One").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Remove text").performScrollTo().performClick()
        assertEquals(listOf(two), texts())
    }

    @Test
    fun newTextDoesNotCoverTheOthers() {
        fun positionWith(vararg used: Float) =
            newTextPosition(used.map { StickerText("a", centerY = it) })
        assertEquals(0.15f, positionWith(0.8f))
        assertEquals(0.85f, positionWith(0.2f))
        assertEquals(0.5f, positionWith(0.8f, 0.2f))
    }

    @Test
    fun touchedTextIsMoved() {
        val one = StickerText("One", centerY = 0.8f)
        val two = StickerText("Two", centerY = 0.2f)
        openText(one, two)
        compose.onNodeWithContentDescription("Preview").performTouchInput {
            swipe(Offset(centerX, height * 0.2f), Offset(centerX, height * 0.5f))
        }
        val (first, second) = texts()
        assertEquals(one, first)
        assertTrue("$second", second.centerY in 0.4f..0.51f)
    }

    @Test
    fun textCanBeTurnedAtItsCorner() {
        openText(StickerText("Hello", centerY = 0.5f))
        val area = StickerRenderer.areaOf(StickerText("Hello", centerY = 0.5f))!!
        val preview = compose.onNodeWithContentDescription("Preview").fetchSemanticsNode().size
        // From the right bottom corner to the left bottom corner, seen from the center
        val x = area.width / 2 * preview.width
        val y = area.height / 2 * preview.height
        compose.onNodeWithContentDescription("Turn text").performTouchInput {
            swipe(center, center + Offset(-x - y, x - y), durationMillis = 400)
        }
        val turned = texts().single()
        assertEquals(90f, turned.rotation, 4f)
        // Turning does not move the text
        assertEquals(0.5f, turned.centerX, 0.001f)
        assertEquals(0.5f, turned.centerY, 0.001f)

        setSlider("Rotation", -45f)
        assertEquals(-45f, texts().single().rotation)
    }

    @Test
    fun rotationStaysInRange() {
        assertEquals(-170f, 190f.asRotation())
        assertEquals(170f, (-190f).asRotation())
        assertEquals(-10f, 710f.asRotation())
    }

    private fun finish(): StickerEdit {
        compose.onNodeWithText("Done").performClick()
        return result!!.first
    }

    @Test
    fun imageCanBeTurnedAndMirroredStepByStep() {
        show()
        repeat(2) { compose.onNodeWithText("Rotate").performClick() }
        compose.onNodeWithText("Mirror").performClick()
        assertEquals(ImageShape(2, isMirrored = true), finish().shape)
        // Also fast clicks are undone one by one
        repeat(2) { compose.onNodeWithContentDescription("Undo").performClick() }
        assertEquals(ImageShape(1), finish().shape)
    }

    @Test
    fun imageCanBeCropped() {
        show(StickerEdit(zoom = 2f, offsetX = 0.1f, padding = 8))
        compose.onNodeWithText("Crop").performClick()
        compose.onNodeWithText("Whole image").assertIsNotEnabled()
        // The image is twice as wide as high and in the middle
        compose.onNodeWithContentDescription("Original image").performTouchInput {
            val margin = 24.dp.toPx()
            val imageHeight = (width - 2 * margin) / 2
            swipe(Offset(margin, centerY - imageHeight / 2), center)
        }
        val edit = run { compose.onNodeWithText("Done").performClick(); finish() }
        assertEquals(0.5f, edit.shape.left, 0.02f)
        assertEquals(0.5f, edit.shape.top, 0.02f)
        assertEquals(1f to 1f, edit.shape.right to edit.shape.bottom)
        // The new part fills the space again
        assertEquals(StickerEdit(padding = 8), edit.copy(shape = ImageShape()))

        compose.onNodeWithText("Crop").performClick()
        compose.onNodeWithText("Whole image").performClick()
        compose.onNodeWithContentDescription("Cancel").performClick()
        assertEquals(edit, finish())
    }

    @Test
    fun partCanBeCutOutByHand() {
        show()
        compose.onNodeWithText("Cut out").performClick()
        compose.onNodeWithContentDescription("Original image").performTouchInput {
            val radius = width / 8f
            down(center + Offset(radius, 0f))
            for (step in 1..20) {
                val angle = 2 * PI * step / 20
                moveTo(center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * radius)
            }
            up()
        }
        compose.onNodeWithText("Done").performClick()
        val shape = finish().shape
        assertTrue("$shape", shape.outline.size >= 30 && shape.isValid)
        assertTrue("$shape", shape.left in 0.3f..0.4f && shape.right in 0.6f..0.7f)
    }

    private fun drawAcross(y: Float) =
        compose.onNodeWithContentDescription("Preview").performTouchInput {
            swipe(Offset(width * 0.2f, height * y), Offset(width * 0.8f, height * y))
        }

    @Test
    fun linesCanBeDrawnErasedAndUndone() {
        show()
        compose.onNodeWithText("Draw").performClick()
        compose.onNodeWithText("Clear drawing").performScrollTo().assertIsNotEnabled()
        setSlider("Width", 30f)
        compose.onNodeWithContentDescription("Blue").performScrollTo().performClick()
        drawAcross(0.3f)
        drawAcross(0.6f)
        compose.onNodeWithText("Eraser").performScrollTo().performClick()
        drawAcross(0.6f)
        val edit = finish()
        val (first, second, eraser) = edit.drawing
        assertEquals(listOf(30, 30, 30), edit.drawing.map { it.width })
        assertEquals(0xFF1E88E5.toInt(), first.color)
        assertEquals(listOf(false, false, true), edit.drawing.map { it.isEraser })
        assertEquals(0.2f, first.points[0], 0.01f)
        assertEquals(0.3f, first.points[1], 0.01f)
        assertEquals(0.8f, first.points[first.points.size - 2], 0.01f)
        assertEquals(0.6f, second.points[1], 0.01f)
        assertEquals(second.points, eraser.points)
        // The image has not been moved
        assertEquals(StickerEdit(), edit.copy(drawing = emptyList()))

        compose.onNodeWithText("Clear drawing").performScrollTo().performClick()
        assertEquals(StickerEdit(), finish())
        repeat(3) { compose.onNodeWithContentDescription("Undo").performClick() }
        assertEquals(listOf(first), finish().drawing)
    }

    @Test
    fun lineEndsWhereTheFingerIsLifted() {
        show()
        compose.onNodeWithText("Draw").performClick()
        compose.onNodeWithContentDescription("Preview").performTouchInput {
            down(Offset(width * 0.2f, height * 0.5f))
            moveTo(Offset(width * 0.5f, height * 0.5f))
            updatePointerTo(0, Offset(width * 0.5f, height * 0.8f))
            up()
        }
        val points = finish().drawing.single().points
        assertEquals(0.8f, points.last(), 0.01f)
    }

    @Test
    fun imageCanStillBeMovedAfterDrawing() {
        show()
        compose.onNodeWithText("Draw").performClick()
        drawAcross(0.5f)
        compose.onNodeWithText("Image").performClick()
        drawAcross(0.5f)
        val edit = finish()
        assertEquals(1, edit.drawing.size)
        assertTrue("$edit", edit.offsetX > 0.4f)
    }
}
