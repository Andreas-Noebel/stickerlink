package de.andreasnoebel.stickerlink.libwebp

import androidx.test.ext.junit.runners.AndroidJUnit4
import de.andreasnoebel.stickerlink.libwebp.TestGif.Companion.BLUE
import de.andreasnoebel.stickerlink.libwebp.TestGif.Companion.GREEN
import de.andreasnoebel.stickerlink.libwebp.TestGif.Companion.PALETTE
import de.andreasnoebel.stickerlink.libwebp.TestGif.Companion.RED
import de.andreasnoebel.stickerlink.libwebp.TestGif.Companion.WHITE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.nio.ByteBuffer

@RunWith(AndroidJUnit4::class)
class GifDecoderTest {

    /** Returns the colors of all pixels for each frame, transparent ones as null. */
    private fun decode(gif: TestGif): List<List<Int?>> {
        val frames = mutableListOf<List<Int?>>()
        GifDecoder(ByteBuffer.wrap(gif.toByteArray())).forEachFrame { _, pixels ->
            frames += pixels.map {
                if (it == 0) null else PALETTE.indexOf(it and 0xFFFFFF)
            }
        }
        return frames
    }

    @Test
    fun framesAreDrawnOnTopOfEachOther() {
        val frames = decode(TestGif(2, 1).frame(RED).frame(BLUE, x = 1, width = 1))
        assertEquals(listOf(listOf(RED, RED), listOf(RED, BLUE)), frames)
    }

    @Test
    fun transparentPixelsKeepWhatIsBelow() {
        val frames = decode(
            TestGif(2, 1).frame(RED)
                .frame(0, transparentColor = GREEN, pixels = listOf(GREEN, BLUE))
        )
        assertEquals(listOf(RED, BLUE), frames[1])
    }

    @Test
    fun framesCanBeRemovedAgain() {
        val cleared = decode(
            TestGif(3, 1).frame(RED)
                .frame(BLUE, x = 1, width = 1, disposal = 2).frame(GREEN, x = 2, width = 1)
        )
        assertEquals(listOf(RED, null, GREEN), cleared[2])

        val restored = decode(
            TestGif(3, 1).frame(RED)
                .frame(BLUE, x = 1, width = 1, disposal = 3).frame(GREEN, x = 2, width = 1)
        )
        assertEquals(listOf(RED, RED, GREEN), restored[2])
    }

    @Test
    fun interlacedRowsAreSorted() {
        // Rows are stored in the order 0, 4, 2, 1, 3
        val frames = decode(
            TestGif(1, 5).frame(0, interlaced = true, pixels = listOf(RED, GREEN, BLUE, WHITE, RED))
        )
        assertEquals(listOf(RED, WHITE, BLUE, RED, GREEN), frames[0])
    }

    @Test
    fun frameOutsideOfTheImageIsCut() {
        val frames = decode(TestGif(2, 2).frame(RED).frame(BLUE, x = 1, y = 1, width = 5, height = 5))
        assertEquals(listOf(RED, RED, RED, BLUE), frames[1])
    }

    @Test
    fun incompleteAndForeignDataIsRejected() {
        val gif = TestGif(20, 20).frame(RED).frame(BLUE).toByteArray()
        val hugeGif = TestGif(60_000, 60_000).frame(RED, width = 1, height = 1).toByteArray()
        listOf(gif.copyOf(gif.size - 50), gif.copyOf(9), "no gif at all".toByteArray(), hugeGif)
            .forEach {
                assertThrows(IOException::class.java) { GifDecoder(ByteBuffer.wrap(it)) }
            }
        // Only the terminator is missing
        assertEquals(2, GifDecoder(ByteBuffer.wrap(gif.copyOf(gif.size - 1))).frameAmount)
    }
}
