package de.andreasnoebel.stickerlink.whatsapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StickerSoundTest {

    @Test
    fun durationLeavesOutSkippedSamples() =
        assertEquals(1000L, StickerSound.durationMs(oggOpus(samples = 48_312, skipped = 312)))

    @Test
    fun limitsOfWhatsAppAreChecked() {
        assertTrue(StickerSound.isValid(oggOpus(480_312)))
        assertFalse(StickerSound.isValid(oggOpus(480_312 + 48)))
        assertFalse(StickerSound.isValid(oggOpus(312)))
        assertTrue(StickerSound.isValid(oggOpus(48_312, padding = 200 * 1024)))
        assertFalse(StickerSound.isValid(oggOpus(48_312, padding = 256 * 1024)))
    }

    @Test
    fun otherFilesHaveNoDuration() {
        assertNull(StickerSound.durationMs(ByteArray(0)))
        assertNull(StickerSound.durationMs(ByteArray(1000)))
        assertNull(StickerSound.durationMs("OggS".encodeToByteArray() + ByteArray(1000)))
    }

    /** Two pages with the parts that are checked. The second one is the end of the sound. */
    private fun oggOpus(samples: Long, skipped: Int = 312, padding: Int = 0): ByteArray {
        val header = ByteArray(47)
        "OggS".encodeToByteArray().copyInto(header)
        "OpusHead".encodeToByteArray().copyInto(header, 28)
        header[38] = skipped.toByte()
        header[39] = (skipped shr 8).toByte()
        val end = ByteArray(27)
        "OggS".encodeToByteArray().copyInto(end)
        repeat(8) { end[6 + it] = (samples shr (8 * it)).toByte() }
        return header + ByteArray(padding) + end
    }
}
