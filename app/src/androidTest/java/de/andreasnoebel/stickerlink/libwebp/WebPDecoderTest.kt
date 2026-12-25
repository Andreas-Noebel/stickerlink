package de.andreasnoebel.stickerlink.libwebp

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import kotlin.math.abs

/** Also covers [WebPEncoder], as everything it creates is read again. */
@RunWith(AndroidJUnit4::class)
class WebPDecoderTest {

    private fun solid(size: Int, color: Int) =
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

    private fun frame(size: Int, color: Int, left: Int, duration: Int) = WebPEncoder.Frame(
        WebPEncoder.encode(solid(size, color), Rect(0, 0, size, size), 90), left, 0, duration
    )

    private val animation = WebPEncoder.assemble(
        64, 64, listOf(frame(64, Color.RED, 0, 120), frame(32, Color.BLUE, 32, 0))
    )

    private fun assertColor(expected: Int, actual: Int) = listOf<(Int) -> Int>(
        Color::alpha, Color::red, Color::green, Color::blue
    ).forEach {
        assertTrue(
            "${Integer.toHexString(expected)} ${Integer.toHexString(actual)}",
            abs(it(expected) - it(actual)) < 12
        )
    }

    @Test
    fun framesAreCompleteImages() = WebPDecoder(animation).use { decoder ->
        assertEquals(64 to 64, decoder.width to decoder.height)
        assertEquals(listOf(120, 0), decoder.durations)
        // The second pass has to start from the beginning again
        repeat(2) {
            var frames = 0
            decoder.forEachFrame { index, image ->
                assertColor(Color.RED, image.getPixel(10, 10))
                assertColor(if (index == 0) Color.RED else Color.BLUE, image.getPixel(50, 10))
                assertColor(Color.RED, image.getPixel(50, 50))
                frames++
            }
            assertEquals(2, frames)
        }
    }

    @Test
    fun opacityIsKept() {
        val color = Color.argb(128, 200, 40, 40)
        val file = WebPEncoder.assemble(64, 64, listOf(frame(64, color, 0, 100)))
        WebPDecoder(file).use {
            it.forEachFrame { _, image -> assertColor(color, image.getPixel(30, 30)) }
        }
    }

    @Test
    fun damagedFilesAreRejected() {
        listOf(ByteArray(0), "no image".toByteArray(), animation.copyOf(animation.size / 2))
            .forEach { assertThrows(IOException::class.java) { WebPDecoder(it) } }
    }

    @Test
    fun invalidAreasAreRejected() {
        val image = solid(32, Color.RED)
        listOf(Rect(0, 0, 33, 32), Rect(-2, 0, 10, 10), Rect(5, 5, 5, 5)).forEach {
            assertThrows(IOException::class.java) { WebPEncoder.encode(image, it, 50) }
        }
        // Behind the edge of the animation
        assertThrows(IOException::class.java) {
            WebPEncoder.assemble(16, 16, listOf(frame(32, Color.RED, 0, 100)))
        }
    }

    @Test
    fun onlyAnimationsAreRecognized() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("decoder_test", null, context.cacheDir)
        try {
            file.writeBytes(animation)
            assertTrue(WebPDecoder.isAnimation(file))
            file.writeBytes(frame(32, Color.RED, 0, 0).data)
            assertFalse(WebPDecoder.isAnimation(file))
            file.writeBytes(ByteArray(3))
            assertFalse(WebPDecoder.isAnimation(file))
        } finally {
            file.delete()
        }
    }
}
