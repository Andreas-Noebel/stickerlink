package de.andreasnoebel.stickerlink.libwebp

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StickerRendererTest {

    private val square = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        .apply { eraseColor(Color.RED) }

    private fun Bitmap.assertColors(vararg expected: Triple<Int, Int, Int>) = expected.forEach {
        val (x, y, color) = it
        assertEquals("$x,$y", Integer.toHexString(color), Integer.toHexString(getPixel(x, y)))
    }

    @Test
    fun imageFillsTheStickerByDefault() = StickerRenderer.render(square).assertColors(
        Triple(0, 0, Color.RED), Triple(511, 511, Color.RED), Triple(256, 256, Color.RED)
    )

    @Test
    fun paddingStaysFree() = StickerRenderer.render(square, StickerEdit(padding = 20)).assertColors(
        Triple(256, 19, 0), Triple(256, 21, Color.RED), Triple(490, 256, Color.RED),
        Triple(492, 256, 0)
    )

    @Test
    fun enlargedImageIsCutOffAtThePadding() =
        StickerRenderer.render(square, StickerEdit(zoom = 2f, padding = 20, offsetX = 0.1f))
            .assertColors(Triple(256, 19, 0), Triple(256, 20, Color.RED), Triple(20, 20, Color.RED))

    @Test
    fun imageCanBeMovedAndReduced() =
        // 256 pixels wide, moved by a quarter of the sticker to the right
        StickerRenderer.render(square, StickerEdit(zoom = 0.5f, offsetX = 0.25f)).assertColors(
            Triple(254, 256, 0), Triple(258, 256, Color.RED), Triple(508, 256, Color.RED),
            Triple(400, 126, 0), Triple(400, 130, Color.RED)
        )

    @Test
    fun photoGetsAFrameInsideOfThePadding() = StickerRenderer.render(
        square, StickerEdit(padding = 16, borderWidth = 10, borderColor = Color.BLUE)
    ).assertColors(
        Triple(256, 14, 0), Triple(256, 17, Color.BLUE), Triple(256, 24, Color.BLUE),
        Triple(256, 27, Color.RED),
        // The corners are round
        Triple(17, 17, 0), Triple(256, 256, Color.RED)
    )

    @Test
    fun borderFollowsTheShape() {
        val ring = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        Canvas(ring).drawCircle(256f, 256f, 150f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.RED
            style = Paint.Style.STROKE
            strokeWidth = 60f
        })
        val sticker = StickerRenderer.render(ring, StickerEdit(borderWidth = 20))
        var red = 0
        var white = 0
        val row = IntArray(512).also { sticker.getPixels(it, 0, 512, 0, 256, 512, 1) }
        row.forEach { if (it == Color.RED) red++ else if (it == Color.WHITE) white++ }
        // Two crossings of the ring with a border on both sides, a little reduced to make room
        val scale = (512 - 40) / 512f
        assertEquals(2 * 60 * scale, red.toFloat(), 6f)
        assertEquals(4 * 20f, white.toFloat(), 8f)
        sticker.assertColors(Triple(256, 256, 0), Triple(2, 2, 0))
    }

    @Test
    fun transparentImageHasNoBorder() {
        val pixels = IntArray(512 * 512)
        StickerRenderer.render(empty, StickerEdit(borderWidth = 32))
            .getPixels(pixels, 0, 512, 0, 0, 512, 512)
        assertTrue(pixels.all { it == 0 })
    }

    @Test
    fun largestSettingsLeaveRoomForTheImage() =
        StickerRenderer.render(square, StickerEdit(zoom = 0.5f, padding = 96, borderWidth = 32))
            .assertColors(Triple(256, 256, Color.RED))

    private val empty = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)

    /** The area that is not transparent. */
    private fun Bitmap.contentBounds(): Rect {
        val pixels = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
        val used = pixels.indices.filter { pixels[it] != 0 }
        return Rect(
            used.minOf { it % width }, used.minOf { it / width },
            used.maxOf { it % width }, used.maxOf { it / width }
        )
    }

    private fun render(text: StickerText) = StickerRenderer.render(empty, StickerEdit(text = text))

    @Test
    fun textIsDrawnWithAnOutline() {
        val sticker = render(StickerText("III", size = 100, centerY = 0.5f, color = Color.YELLOW))
        val row = IntArray(512).also { sticker.getPixels(it, 0, 512, 0, 256, 512, 1) }
        assertTrue(row.count { it == Color.YELLOW } > 20)
        assertTrue(row.count { it == Color.BLACK } > 20)
        val bounds = sticker.contentBounds()
        assertEquals(256f, bounds.exactCenterX(), 6f)
        assertEquals(256f, bounds.exactCenterY(), 25f)

        val dark = render(StickerText("III", size = 100, centerY = 0.5f, color = Color.BLACK))
        dark.getPixels(row, 0, 512, 0, 256, 512, 1)
        assertTrue(row.count { it == Color.WHITE } > 20)
    }

    @Test
    fun longTextIsNotCutOff() {
        listOf(
            "Donaudampfschifffahrtsgesellschaft",
            "a text with many words ".repeat(5).take(100),
            "1\n2\n3\n4\n5\n6\n7\n8"
        ).forEach {
            val bounds = render(StickerText(it, size = 200, centerY = 0.9f)).contentBounds()
            assertTrue("$it: $bounds", bounds.left > 0 && bounds.right < 511)
            assertTrue("$it: $bounds", bounds.top > 0 && bounds.bottom < 511)
        }
    }

    @Test
    fun textStaysWithinTheSticker() {
        val moved = StickerRenderer.keepInside(StickerText("Hi", centerX = 5f, centerY = -5f))
        assertTrue("$moved", moved.centerX in 0.7f..0.95f && moved.centerY in 0.05f..0.2f)
        val inside = StickerText("Hi", centerX = 0.4f, centerY = 0.6f)
        assertEquals(inside, StickerRenderer.keepInside(inside))
    }

    @Test
    fun blankTextChangesNothing() = assertTrue(
        render(StickerText(" \n ")).sameAs(StickerRenderer.render(empty))
    )

    @Test
    fun settingsOfOlderVersionsAreAccepted() = assertEquals(
        StickerEdit(zoom = 1.5f, padding = 16),
        Json.decodeFromString<StickerEdit>("""{"zoom":1.5,"padding":16}""")
    )

    @Test
    fun textSurvivesSaving() {
        val edit = StickerEdit(text = StickerText("Hä? \"😀\"\n$#", 100, 0.2f, 0.3f, Color.RED))
        assertEquals(edit, Json.decodeFromString<StickerEdit>(Json.encodeToString(edit)))
    }

    @Test
    fun textCanBeTurned() {
        val text = StickerText("Hello you", size = 80, centerY = 0.5f)
        val flat = render(text).contentBounds()
        val upright = render(text.copy(rotation = 90f)).contentBounds()
        assertEquals(flat.width().toFloat(), upright.height().toFloat(), 6f)
        assertEquals(flat.height().toFloat(), upright.width().toFloat(), 6f)

        // A turned text at the edge is moved further into the sticker
        for (rotation in listOf(-90f, -30f, 45f, 180f)) {
            val bounds = render(text.copy(rotation = rotation, centerY = 1f)).contentBounds()
            assertTrue("$rotation: $bounds", bounds.left > 0 && bounds.right < 511)
            assertTrue("$rotation: $bounds", bounds.top > 0 && bounds.bottom < 511)
        }
    }

    @Test
    fun severalTextsAreDrawn() {
        val top = StickerText("III", size = 100, centerY = 0.2f, color = Color.YELLOW)
        val bottom = top.copy(centerY = 0.8f, color = Color.CYAN, outlineColor = Color.RED)
        val sticker = StickerRenderer.render(empty, StickerEdit().withTexts(listOf(top, bottom)))
        fun colorsIn(y: Int) = IntArray(512).also { sticker.getPixels(it, 0, 512, 0, y, 512, 1) }.toSet()
        assertTrue(colorsIn(102).containsAll(listOf(Color.YELLOW, Color.BLACK)))
        assertTrue(colorsIn(410).containsAll(listOf(Color.CYAN, Color.RED)))
    }

    @Test
    fun fontsAreDifferentAndContainUmlauts() {
        val texts = StickerFont.entries.map { StickerText("Größe", 90, centerY = 0.5f, font = it) }
        assertEquals(texts.size, texts.map { text ->
            val sticker = render(text)
            IntArray(512 * 512).also { sticker.getPixels(it, 0, 512, 0, 0, 512, 512) }.contentHashCode()
        }.toSet().size)
        // Older versions can not use a font without the ones of the device
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        // The device would draw missing letters with another font
        for (font in StickerFont.entries.filter { it.resource != null }) {
            for (letter in "ÄÖÜäöüß€!?") {
                val ownFont = Typeface.CustomFallbackBuilder(
                    FontFamily.Builder(
                        Font.Builder(
                            InstrumentationRegistry.getInstrumentation().targetContext.resources,
                            font.resource!!
                        ).build()
                    ).build()
                ).build()
                assertTrue("$font $letter", Paint().apply { typeface = ownFont }.hasGlyph("$letter"))
            }
        }
    }

    @Test
    fun areaOfATextIsKnown() {
        assertEquals(null, StickerRenderer.areaOf(StickerText(" ")))
        val area = StickerRenderer.areaOf(StickerText("Hello you", 80, centerY = 0.5f, rotation = 90f))!!
        assertTrue("$area", area.width > 2 * area.height)
        assertTrue(area.contains(0.5f, 0.5f + area.width / 2 - 0.01f))
        assertFalse(area.contains(0.5f + area.width / 2 - 0.01f, 0.5f))
        val (x, y) = area.corners()[2]
        assertEquals(0.5f - area.height / 2, x, 0.001f)
        assertEquals(0.5f + area.width / 2, y, 0.001f)
    }

    @Test
    fun olderVersionsStillFindTheFirstText() {
        val edit = StickerEdit().withTexts(
            listOf(StickerText("One", rotation = 5f, font = StickerFont.COMIC), StickerText("Two"))
        )
        val json = Json.encodeToString(edit)
        assertEquals(edit, Json.decodeFromString<StickerEdit>(json))
        assertTrue(json, json.startsWith("""{"text":{"content":"One""""))
    }

    @Test
    fun damagedTextsAreRecognized() {
        assertTrue(StickerEdit().withTexts(List(10) { StickerText("$it") }).isValid)
        assertFalse(StickerEdit().withTexts(List(11) { StickerText("$it") }).isValid)
        assertFalse(StickerEdit(moreTexts = listOf(StickerText("a", size = 0))).isValid)
        assertFalse(StickerEdit(text = StickerText("a", rotation = Float.NaN)).isValid)
    }

    /** Red, green / blue, yellow */
    private val quarters = Bitmap.createBitmap(100, 60, Bitmap.Config.ARGB_8888).apply {
        for (x in 0 until 100) for (y in 0 until 60) setPixel(
            x, y, if (y < 30) if (x < 50) Color.RED else Color.GREEN
            else if (x < 50) Color.BLUE else Color.YELLOW
        )
    }

    private fun Bitmap.cornerColors() = listOf(
        getPixel(3, 3), getPixel(width - 4, 3), getPixel(3, height - 4), getPixel(width - 4, height - 4)
    )

    @Test
    fun imageCanBeTurnedAndMirrored() {
        val turned = StickerRenderer.shape(quarters, ImageShape().turned())
        assertEquals(60 to 100, turned.width to turned.height)
        assertEquals(
            listOf(Color.BLUE, Color.RED, Color.YELLOW, Color.GREEN), turned.cornerColors()
        )
        val mirrored = StickerRenderer.shape(quarters, ImageShape().turned().mirrored())
        assertEquals(
            listOf(Color.RED, Color.BLUE, Color.GREEN, Color.YELLOW), mirrored.cornerColors()
        )
    }

    @Test
    fun croppedPartFillsTheSticker() {
        val part = ImageShape(left = 0.5f, top = 0.5f, right = 0.8f)
        val cropped = StickerRenderer.shape(quarters, part)
        assertEquals(30 to 30, cropped.width to cropped.height)
        assertEquals(List(4) { Color.YELLOW }, cropped.cornerColors())
        val sticker = StickerRenderer.render(quarters, StickerEdit(shape = part))
        assertEquals(List(4) { Color.YELLOW }, sticker.cornerColors())
    }

    @Test
    fun cutOutPartGetsABorderAroundIt() {
        val triangle = ImageShape(outline = listOf(0f, 0f, 1f, 0f, 0f, 1f))
        val sticker = StickerRenderer.render(
            quarters, StickerEdit(borderWidth = 12, borderColor = Color.BLACK, shape = triangle)
        )
        assertEquals(Color.RED, sticker.getPixel(150, 180))
        // Yellow has been cut off, and the border follows the new edge
        assertEquals(0, Color.alpha(sticker.getPixel(480, 380)))
        val diagonal = (100 until 400).map { sticker.getPixel(it, it) }
        assertTrue(Color.BLACK in diagonal && Color.YELLOW !in diagonal)
    }

    @Test
    fun unchangedImageIsNotCopied() =
        assertTrue(StickerRenderer.shape(quarters, ImageShape()) === quarters)

    @Test
    fun eraserOnlyRemovesTheDrawing() {
        val line = DrawnLine(listOf(0.1f, 0.5f, 0.9f, 0.5f), 40, Color.MAGENTA)
        val eraser = DrawnLine(listOf(0.7f, 0.2f, 0.7f, 0.8f), 40, isEraser = true)
        val dot = DrawnLine(listOf(0.7f, 0.5f), 10, Color.CYAN)
        val image = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        fun colorsOf(vararg lines: DrawnLine) =
            StickerRenderer.render(image, StickerEdit(drawing = lines.toList())).let {
                listOf(it.getPixel(100, 256), it.getPixel(358, 256), it.getPixel(256, 300))
            }
        assertEquals(listOf(Color.MAGENTA, Color.MAGENTA, Color.RED), colorsOf(line))
        assertEquals(listOf(Color.MAGENTA, Color.RED, Color.RED), colorsOf(line, eraser))
        // Lines after the eraser are visible again
        assertEquals(listOf(Color.MAGENTA, Color.CYAN, Color.RED), colorsOf(line, eraser, dot))
    }

    @Test
    fun textsAreAboveTheDrawing() {
        val line = DrawnLine(listOf(0f, 0.5f, 1f, 0.5f), 200, Color.MAGENTA)
        val sticker = StickerRenderer.render(
            empty, StickerEdit(drawing = listOf(line), text = StickerText("III", 100, centerY = 0.5f))
        )
        val row = IntArray(512).also { sticker.getPixels(it, 0, 512, 0, 256, 512, 1) }
        assertTrue(Color.WHITE in row && Color.BLACK in row && row.first() == Color.MAGENTA)
    }
}
