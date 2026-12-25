package de.andreasnoebel.stickerlink.libwebp

import de.andreasnoebel.stickerlink.libwebp.StickerTrim.Frame
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StickerTrimTest {

    private val long = List(30) { 1_000 }

    @Test
    fun shortAnimationsAreUsedCompletely() {
        assertEquals(listOf(Frame(0, 200), Frame(1, 300)), StickerTrim().select(listOf(200, 300)))
    }

    @Test
    fun atMostTenSecondsAreUsed() {
        assertEquals(List(10) { Frame(it, 1_000) }, StickerTrim().select(long))
        assertEquals(20, StickerTrim(speed = 2f).select(long).size)
        assertEquals(10_000, StickerTrim(speed = 0.5f).select(long).sumOf { it.duration })
        assertEquals(Frame(29, 1_000), StickerTrim(start = 25_500).select(long).last())
    }

    @Test
    fun imagesAtTheEdgesAreShownShorter() {
        assertEquals(
            listOf(Frame(1, 400), Frame(2, 1_000), Frame(3, 700)),
            StickerTrim(1_600, 3_700).select(long)
        )
    }

    @Test
    fun veryShortImagesAreCombined() {
        // 11 ms at twice the speed are less than WhatsApp allows
        val frames = StickerTrim(speed = 2f).select(List(101) { 11 })
        assertTrue("$frames", frames.all { it.duration >= 8 })
        assertEquals(556, frames.sumOf { it.duration })
        // The rest of the last image is not lost
        assertEquals(listOf(Frame(0, 105)), StickerTrim(0, 105).select(listOf(100, 100)))
    }

    @Test
    fun nothingIsLeftAfterTheEnd() {
        assertEquals(emptyList<Frame>(), StickerTrim(start = 5_000).select(listOf(100, 100)))
        assertEquals(0, StickerTrim(start = 5_000).durationIn(200))
    }

    @Test
    fun otherEndFollowsIfThePartIsTooLong() {
        val trim = StickerTrim()
        assertEquals(StickerTrim(5_000, 10_000), trim.withRange(5_000, 10_000, 30_000))
        assertEquals(StickerTrim(5_000, 15_000), trim.withRange(0, 15_000, 30_000))
        assertEquals(StickerTrim(2_000, null), StickerTrim(5_000).withRange(2_000, 15_000, 30_000))
        assertEquals(StickerTrim(10_000, null, 2f), StickerTrim(0, null, 2f).withRange(0, 30_000, 30_000))
    }

    @Test
    fun onlyAnEndThatWasNotChosenDependsOnTheSpeed() {
        assertEquals(20_000, StickerTrim().copy(speed = 2f).endIn(30_000))
        val chosen = StickerTrim().withRange(0, 15_000, 30_000)
        assertEquals(15_000, chosen.copy(speed = 2f).endIn(30_000))
        assertEquals(10_000, chosen.copy(speed = 0.5f).endIn(30_000))
    }

    @Test
    fun partCanNotBecomeTooShort() {
        assertEquals(StickerTrim(9_800, 10_000), StickerTrim().withRange(9_990, 10_000, 30_000))
        assertEquals(StickerTrim(0, 200), StickerTrim().withRange(0, 10, 30_000))
        assertEquals(StickerTrim(), StickerTrim().withRange(50, 100, 100))
        // Back to the whole animation
        assertEquals(StickerTrim(), StickerTrim(0, 500).withRange(0, 1_000, 1_000))
    }

    @Test
    fun stickersFromOlderVersionsAreNotTrimmed() {
        val edit = Json.decodeFromString<StickerEdit>("""{"zoom": 1.5}""")
        assertEquals(StickerEdit(zoom = 1.5f), edit)
        assertEquals(StickerTrim(), edit.trim)
    }

    @Test
    fun damagedValuesAreRecognized() {
        assertTrue(StickerEdit(trim = StickerTrim(100, 200, 2f)).isValid)
        for (trim in listOf(
            StickerTrim(-1), StickerTrim(100, 100), StickerTrim(speed = 0f),
            StickerTrim(speed = Float.NaN), StickerTrim(Int.MAX_VALUE)
        )) assertFalse("$trim", StickerEdit(trim = trim).isValid)
    }
}
