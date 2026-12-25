package de.andreasnoebel.stickerlink.sound

import de.andreasnoebel.stickerlink.whatsapp.StickerSound
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class OggOpusWriterTest {

    private class Page(val type: Int, val position: Long, val number: Int, val packets: List<Int>)

    @Test
    fun positionsHaveNoGaps() {
        val file = OggOpusWriter.write(packets(120, 100), 120 * 960 - 1_000, 312)
        val pages = read(file)
        assertEquals(listOf(2, 0, 0, 0, 4), pages.map { it.type })
        assertEquals(pages.indices.toList(), pages.map { it.number })
        assertEquals(
            listOf(0L, 0L, 50 * 960L, 100 * 960L, 120 * 960L - 688), pages.map { it.position }
        )
        assertEquals((120 * 960L - 1_000) / 48, StickerSound.durationMs(file))
        assertTrue(StickerSound.isValid(file))
    }

    @Test
    fun allPacketSizesArePossible() {
        val sizes = listOf(1, 254, 255, 256, 510, 1275) + List(100) { 1275 }
        val file = OggOpusWriter.write(
            Array(sizes.size) { ByteArray(sizes[it]) }, sizes.size * 960 - 312, 312
        )
        val pages = read(file).drop(2)
        assertEquals(sizes, pages.flatMap { it.packets })
        var packets = 0
        for (page in pages) {
            packets += page.packets.size
            assertEquals(packets * 960L, page.position)
        }
    }

    private fun packets(count: Int, size: Int) = Array(count) { ByteArray(size) }

    private fun read(file: ByteArray): List<Page> {
        val buffer = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN)
        val pages = mutableListOf<Page>()
        while (buffer.hasRemaining()) {
            val start = buffer.position()
            assertEquals("OggS", String(file, start, 4))
            val segments = List(file[start + 26].toInt() and 0xFF) {
                file[start + 27 + it].toInt() and 0xFF
            }
            val packets = mutableListOf(0)
            for (segment in segments) {
                packets[packets.lastIndex] += segment
                if (segment < 255) packets += 0
            }
            pages += Page(
                file[start + 5].toInt(), buffer.getLong(start + 6), buffer.getInt(start + 18),
                packets.dropLast(1)
            )
            buffer.position(start + 27 + segments.size + segments.sum())
        }
        return pages
    }
}
