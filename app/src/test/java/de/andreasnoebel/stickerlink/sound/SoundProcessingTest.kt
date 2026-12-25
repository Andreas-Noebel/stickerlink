package de.andreasnoebel.stickerlink.sound

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin

class SoundProcessingTest {

    @Test
    fun resamplingKeepsToneAndLength() {
        for (rate in listOf(8_000, 22_050, 44_100, 96_000)) {
            val result = SoundProcessing.resample(tone(440.0, rate), rate, 48_000)
            assertEquals(48_000f, result.size.toFloat(), 1f)
            val expected = tone(440.0, 48_000)
            for (i in 1_000 until 47_000) assertEquals(expected[i], result[i], 0.01f)
        }
    }

    @Test
    fun resamplingRemovesTonesThatDoNotFit() {
        val result = SoundProcessing.resample(tone(30_000.0, 96_000), 96_000, 48_000)
        assertTrue(result.drop(1_000).dropLast(1_000).all { abs(it) < 0.01f })
    }

    /** The standard defines the loudness of this tone. */
    @Test
    fun loudnessFollowsTheStandard() =
        assertEquals(-3.01, SoundProcessing.loudness(tone(997.0, 48_000)), 0.05)

    @Test
    fun soundsGetTheSameVolume() {
        for (volume in listOf(0.02f, 0.2f, 1f)) for (seconds in listOf(0.1, 3.0)) {
            val result = SoundProcessing.normalize(tone(997.0, 48_000, volume, seconds))
            assertEquals(-16.0, SoundProcessing.loudness(result), 0.1)
        }
    }

    @Test
    fun pausesDoNotMakeTheSoundLouder() {
        val sound = tone(997.0, 48_000, 0.2f)
        assertEquals(
            // 7 whole blocks, and 3 blocks that contain the end of the sound
            SoundProcessing.loudness(sound) + 10 * log10((7 + 0.75 + 0.5 + 0.25) / 10),
            SoundProcessing.loudness(sound + FloatArray(96_000)), 0.01
        )
    }

    @Test
    fun shortPeaksAreNotCutOff() {
        val sound = tone(997.0, 48_000, 0.001f).also { it[24_000] = 0.9f }
        assertTrue(SoundProcessing.normalize(sound).all { abs(it) <= 0.85f })
    }

    @Test
    fun silenceStaysSilent() {
        assertArrayEquals(FloatArray(500), SoundProcessing.normalize(FloatArray(500)), 0f)
        assertEquals(0, SoundProcessing.normalize(FloatArray(0)).size)
    }

    @Test
    fun edgesAreFaded() {
        val result = SoundProcessing.fadeEdges(FloatArray(1_000) { 1f })
        assertEquals(0f, result.first(), 0f)
        assertEquals(1f, result[500], 0f)
        assertEquals(0f, result.last(), 0f)
        assertEquals(1, SoundProcessing.fadeEdges(FloatArray(1)).size)
    }

    private fun tone(frequency: Double, rate: Int, volume: Float = 1f, seconds: Double = 1.0) =
        FloatArray((rate * seconds).toInt()) {
            (sin(2 * PI * frequency * it / rate) * volume).toFloat()
        }
}
