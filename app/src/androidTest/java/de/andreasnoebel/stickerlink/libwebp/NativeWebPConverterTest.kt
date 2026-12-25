package de.andreasnoebel.stickerlink.libwebp

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NativeWebPConverterTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val converter = NativeWebPConverter()
    private val dir = File(context.cacheDir, "converter_test")
    private val output = File(dir, "output.webp")
    private var shortened = false

    @Before
    fun setUp() {
        dir.mkdirs()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun wideImageKeepsItsProportions() {
        assertTrue(convert(save(solid(400, 200, Color.RED), "wide.png")))
        assertCenteredWideSticker()
        // WhatsApp only accepts animations of up to 10 seconds
        assertEquals(listOf(9_992, 8), durations())
    }

    @Test
    fun wideAnimationIsCentered() {
        val frames = List(3) { solid(400, 200, Color.RED) }
        assertTrue(convert(animation(frames, 100)))
        assertCenteredWideSticker()
        // Images without changes are combined
        assertEquals(listOf(292, 8), durations())
    }

    @Test
    fun changedPartOfAnimationStaysInPlace() {
        // The second frame only covers the right half
        val input = File(dir, "animation.webp")
        input.writeBytes(
            WebPEncoder.assemble(
                200, 100,
                listOf(frame(solid(200, 100, Color.RED)), frame(solid(100, 100, Color.BLUE), 100))
            )
        )
        assertTrue(convert(input))

        val changed = frames()[1]
        assertTrue("$changed", changed.x in 224..256 && changed.x + changed.width == 512)
        assertTrue("$changed", changed.y in 96..128 && changed.y + changed.height in 384..416)
        WebPDecoder(output.readBytes()).use {
            it.forEachFrame { index, image ->
                assertTrue(Color.red(image.getPixel(230, 256)) > 200)
                val right = image.getPixel(280, 256)
                assertTrue(if (index == 0) Color.red(right) > 200 else Color.blue(right) > 200)
            }
        }
    }

    @Test
    fun oversizedAnimationIsCompressed() {
        val random = Random(1)
        val frames = List(40) { noise(128, 128, random) }
        val start = System.currentTimeMillis()
        assertTrue(convert(animation(frames, 40)))

        val result = durations()
        Log.i("ConverterTest", "${output.length() / 1024} KB, ${result.size} frames, " +
                "${System.currentTimeMillis() - start} ms")
        assertTrue(output.length() <= 500 * 1024)
        assertEquals(40 * 40, result.sum())
    }

    @Test
    fun animationThatCanNotBeReducedIsRejected() {
        val random = Random(1)
        // The frames are shown too long to leave some of them out
        val frames = List(20) { noise(512, 512, random) }
        assertEquals(false, convert(animation(frames, 400)))
        assertEquals(false, output.exists())
    }

    @Test
    fun animatedGifStaysAnimated() {
        val gif = TestGif(40, 20)
            .frame(TestGif.RED, duration = 200)
            .frame(TestGif.BLUE, duration = 300, x = 20, width = 20)
            .frame(TestGif.RED, duration = 0)
        assertTrue(convert(save(gif)))
        assertEquals(false, shortened)

        // Browsers show frames without a duration for 100 ms
        assertEquals(listOf(200, 300, 100), durations())
    }

    @Test
    fun repeatedImagesOfGifAreCombined() {
        val gif = TestGif(20, 20)
            .frame(TestGif.RED).frame(TestGif.RED).frame(TestGif.BLUE).frame(TestGif.BLUE)
        assertTrue(convert(save(gif)))
        assertEquals(listOf(200, 200), durations())
    }

    @Test
    fun gifWithoutChangesIsStillAnAnimation() {
        assertTrue(convert(save(TestGif(20, 20).frame(TestGif.RED).frame(TestGif.RED))))
        assertEquals(listOf(192, 8), durations())
    }

    @Test
    fun longGifIsCutOffAfterTenSeconds() {
        val gif = TestGif(20, 20)
        repeat(4) { gif.frame(if (it % 2 == 0) TestGif.RED else TestGif.BLUE, duration = 3_000) }
        assertTrue(convert(save(gif)))
        assertTrue(shortened)
        assertEquals(listOf(3_000, 3_000, 3_000, 1_000), durations())
    }

    @Test
    fun longWebPIsCutOffAfterTenSeconds() {
        val frames = listOf(Color.RED, Color.BLUE, Color.GREEN).map { solid(40, 40, it) }
        assertTrue(convert(animation(frames, 5_000)))
        assertTrue(shortened)
        assertEquals(listOf(5_000, 5_000), durations())

        assertTrue(convert(animation(frames.take(2), 5_000)))
        assertEquals(false, shortened)
    }

    private fun save(gif: TestGif) =
        File(dir, "animation.gif").also { it.writeBytes(gif.toByteArray()) }

    private fun assertCenteredWideSticker() {
        val sticker = BitmapFactory.decodeFile(output.path)
        assertEquals(512 to 512, sticker.width to sticker.height)
        assertEquals(0, Color.alpha(sticker.getPixel(256, 100)))
        assertEquals(0, Color.alpha(sticker.getPixel(256, 412)))
        for (y in listOf(140, 256, 372)) {
            assertTrue(Color.red(sticker.getPixel(256, y)) > 200)
        }
    }

    private fun convert(input: File, edit: StickerEdit = StickerEdit()): Boolean {
        var success = false
        converter.convert(
            input, output, edit,
            onSuccess = {
                success = true
                shortened = it
            },
            onError = {}
        )
        return success
    }

    private fun frames() = WebPFrame.read(output.readBytes())

    private fun durations() = frames().map { it.duration }

    private fun frame(image: Bitmap, left: Int = 0, duration: Int = 100): WebPEncoder.Frame {
        val area = Rect(0, 0, image.width, image.height)
        return WebPEncoder.Frame(WebPEncoder.encode(image, area, 90), left, 0, duration)
    }

    private fun animation(images: List<Bitmap>, duration: Int) =
        File(dir, "animation.webp").also {
            val frames = images.map { image -> frame(image, duration = duration) }
            it.writeBytes(WebPEncoder.assemble(images[0].width, images[0].height, frames))
        }

    private fun save(image: Bitmap, name: String) = File(dir, name).also {
        it.outputStream().use { stream -> image.compress(Bitmap.CompressFormat.PNG, 100, stream) }
    }

    private fun solid(width: Int, height: Int, color: Int) =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            .also { Canvas(it).drawColor(color) }

    private fun noise(width: Int, height: Int, random: Random) = Bitmap.createBitmap(
        IntArray(width * height) { random.nextInt() or 0xFF000000.toInt() },
        width, height, Bitmap.Config.ARGB_8888
    )

    @Test
    fun onlyTheChosenPartOfAGifIsUsed() {
        // Each image only contains a part of the picture
        val gif = TestGif(40, 20)
            .frame(TestGif.RED, duration = 1_000)
            .frame(TestGif.BLUE, duration = 1_000, x = 20, width = 20)
            .frame(TestGif.GREEN, duration = 1_000, width = 20)
            .frame(TestGif.WHITE, duration = 1_000)
        val trim = StickerTrim(start = 1_500, end = 2_500, speed = 0.5f)
        assertTrue(convert(save(gif), StickerEdit(trim = trim)))
        assertEquals(listOf(1_000, 1_000), durations())
        assertEquals(false, shortened)

        val images = mutableListOf<Pair<Int, Int>>()
        WebPDecoder(output.readBytes()).use {
            it.forEachFrame { _, image -> images += image.getPixel(100, 256) to image.getPixel(400, 256) }
        }
        val (first, second) = images
        assertTrue("$images", Color.red(first.first) > 200 && Color.blue(first.second) > 200)
        assertTrue("$images", Color.green(second.first) > 200 && Color.blue(second.second) > 200)
    }

    @Test
    fun endOfALongWebPCanBeUsed() {
        val frames = listOf(Color.RED, Color.BLUE, Color.GREEN).map { solid(40, 40, it) }
        val input = animation(frames, 5_000)
        assertTrue(convert(input, StickerEdit(trim = StickerTrim(start = 9_000))))
        assertEquals(listOf(1_000, 5_000), durations())
        // Everything fits if it is played faster
        assertTrue(convert(input, StickerEdit(trim = StickerTrim(speed = 2f))))
        assertEquals(false, shortened)
        assertEquals(listOf(2_500, 2_500, 2_500), durations())
    }

    @Test
    fun previewContainsTheWholeAnimation() {
        val gif = TestGif(20, 20)
        repeat(300) { gif.frame(if (it % 2 == 0) TestGif.RED else TestGif.BLUE) }
        val frames = converter.loadFrames(save(gif))
        assertEquals(30_000, frames.sumOf { it.duration })
        assertTrue("${frames.size}", frames.size in 60..120)
    }
}
