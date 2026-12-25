package de.andreasnoebel.stickerlink.sound

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.andreasnoebel.stickerlink.whatsapp.StickerSound
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

/** The test files contain a tone with 500 Hz for one second, and then one with 1000 Hz. */
@RunWith(AndroidJUnit4::class)
class SoundConverterTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val directory = File(instrumentation.targetContext.cacheDir, "sound_test")
        .apply { mkdirs() }

    @After
    fun tearDown() {
        directory.deleteRecursively()
    }

    @Test
    fun differentFormatsAreConverted() {
        val names = listOf(
            "stereo.mp3", "mono.m4a", "stereo.ogg", "low_rate.flac", "high_rate.flac", "mono.opus",
            "video.mp4"
        )
        for (name in names) {
            val result = SoundConverter.convert(asset(name))
            assertTrue(name, StickerSound.isValid(result))
            // Some formats add a bit of silence
            assertEquals(name, 2000.0, StickerSound.durationMs(result)!!.toDouble(), 80.0)
            val samples = decode(result)
            assertEquals(name, 500.0, frequency(samples, 0.3, 0.7), 5.0)
            assertEquals(name, 1000.0, frequency(samples, 1.3, 1.7), 5.0)
            assertEquals(name, -16.0, SoundProcessing.loudness(samples), 0.7)
        }
    }

    @Test
    fun onlyTheSelectedPartIsUsed() {
        for (name in listOf("stereo.mp3", "mono.m4a", "stereo.ogg", "low_rate.flac", "mono.opus")) {
            val result = SoundConverter.convert(asset(name), startMs = 1200, endMs = 1700)
            assertEquals(name, 500.0, StickerSound.durationMs(result)!!.toDouble(), 2.0)
            assertEquals(name, 1000.0, frequency(decode(result), 0.1, 0.4), 5.0)
        }
    }

    @Test
    fun longSoundsAreCut() {
        val result = SoundConverter.convert(wave(seconds = 15))
        assertEquals(SoundConverter.MAX_DURATION_MS, StickerSound.durationMs(result))
        assertTrue("${result.size} bytes", result.size < 100 * 1024)
        assertEquals(700.0, frequency(decode(result), 9.0, 9.8), 5.0)
    }

    @Test
    fun filesWithoutSoundAreAnError() {
        val text = File(directory, "text.mp3").apply { writeText("This is no sound") }
        val damaged = File(directory, "damaged.m4a").apply {
            writeBytes(asset("mono.m4a").readBytes().copyOf(2000))
        }
        for (file in listOf(asset("silent_video.mp4"), text, damaged, File(directory, "missing"))) {
            assertThrows(file.name, IOException::class.java) { SoundConverter.convert(file) }
        }
        assertThrows(IOException::class.java) {
            SoundConverter.convert(asset("stereo.mp3"), startMs = 5000)
        }
    }

    private fun asset(name: String) = File(directory, name).also { file ->
        instrumentation.context.assets.open("sounds/$name").use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
    }

    private fun decode(sound: ByteArray): FloatArray {
        val file = File(directory, "result.opus").apply { writeBytes(sound) }
        return SoundDecoder.decode(file, 0, 20_000).also { assertEquals(48_000, it.sampleRate) }
            .samples
    }

    /** Counts how often the wave rises above zero. */
    private fun frequency(samples: FloatArray, start: Double, end: Double): Double {
        val part = samples.copyOfRange((start * 48_000).toInt(), (end * 48_000).toInt())
        return (1 until part.size).count { part[it - 1] < 0 && part[it] >= 0 } / (end - start)
    }

    private fun wave(seconds: Int): File {
        val rate = 16_000
        val size = seconds * rate * 2
        val buffer = ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".encodeToByteArray()).putInt(36 + size).put("WAVEfmt ".encodeToByteArray())
            putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
            put("data".encodeToByteArray()).putInt(size)
            repeat(seconds * rate) {
                putShort((sin(2 * PI * 700 * it / rate) * 8000).toInt().toShort())
            }
        }
        return File(directory, "long.wav").apply { writeBytes(buffer.array()) }
    }
}
