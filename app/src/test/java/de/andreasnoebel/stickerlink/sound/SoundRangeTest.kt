package de.andreasnoebel.stickerlink.sound

import org.junit.Assert.assertEquals
import org.junit.Test

class SoundRangeTest {

    private val range = SoundRange(2_000, 8_000)
    private val all = 0L..20_000L

    @Test
    fun endsCanBeMoved() {
        assertEquals(SoundRange(3_000, 8_000), range.withEnds(3_000, 8_000, all))
        assertEquals(SoundRange(2_000, 5_000), range.withEnds(2_000, 5_000, all))
    }

    @Test
    fun otherEndFollowsIfThePartIsTooLong() {
        assertEquals(SoundRange(5_100, 15_000), range.withEnds(2_000, 15_000, all))
        assertEquals(
            SoundRange(1_000, 10_900), SoundRange(9_000, 15_000).withEnds(1_000, 15_000, all)
        )
    }

    @Test
    fun otherEndFollowsIfThePartIsTooShort() {
        assertEquals(SoundRange(9_000, 9_100), range.withEnds(9_000, 8_000, all))
        assertEquals(SoundRange(900, 1_000), range.withEnds(2_000, 1_000, all))
    }

    @Test
    fun partStaysWithinTheBounds() {
        val bounds = 1_000L..12_000L
        assertEquals(SoundRange(1_000, 8_000), range.withEnds(0, 8_000, bounds))
        assertEquals(SoundRange(2_100, 12_000), range.withEnds(2_000, 15_000, bounds))
        assertEquals(SoundRange(11_900, 12_000), range.withEnds(15_000, 8_000, bounds))
    }

    @Test
    fun veryShortSoundsAreUsedCompletely() {
        val range = SoundRange.startOf(60)
        assertEquals(SoundRange(0, 60), range)
        assertEquals(range, range.withEnds(30, 60, 0L..60L))
        assertEquals(range, range.withEnds(0, 30, 0L..60L))
        assertEquals(SoundRange(0, 9_900), SoundRange.startOf(60_000))
    }
}
