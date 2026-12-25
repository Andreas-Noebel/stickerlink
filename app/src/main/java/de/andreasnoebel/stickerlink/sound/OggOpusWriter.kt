package de.andreasnoebel.stickerlink.sound

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Puts Opus packets into an Ogg file, see [RFC 7845](https://www.rfc-editor.org/rfc/rfc7845). */
object OggOpusWriter {
    const val SAMPLES_PER_PACKET = 960
    private const val PACKETS_PER_PAGE = 50
    private const val MAX_SEGMENTS = 255
    private const val SEGMENT_SIZE = 255

    private const val FIRST_PAGE = 2
    private const val LAST_PAGE = 4

    /** There is only one stream in the file, so the number does not matter. */
    private const val SERIAL_NUMBER = 1

    /**
     * @param packets with one channel and [SAMPLES_PER_PACKET] each
     * @param samples length of the sound
     * @param skipped number of samples at the start that are not part of the sound
     */
    fun write(packets: Array<ByteArray>, samples: Int, skipped: Int): ByteArray {
        val output = ByteArrayOutputStream()
        var pageNumber = 0
        fun addPage(content: List<ByteArray>, position: Long, type: Int = 0) =
            output.write(page(content, position, type, pageNumber++))

        addPage(listOf(identification(skipped)), 0, FIRST_PAGE)
        addPage(listOf(comment()), 0)

        val end = skipped.toLong() + samples
        var written = 0
        while (written < packets.size) {
            var segments = 0
            val content = packets.drop(written).take(PACKETS_PER_PAGE).takeWhile {
                segments += segmentCount(it)
                segments <= MAX_SEGMENTS
            }
            written += content.size
            // The last packet is filled up with silence, which this position cuts off
            if (written == packets.size) addPage(content, end, LAST_PAGE)
            else addPage(content, written.toLong() * SAMPLES_PER_PACKET)
        }
        return output.toByteArray()
    }

    private fun identification(skipped: Int) = littleEndian(19) {
        put("OpusHead".encodeToByteArray())
        put(1) // Version
        put(1) // Channels
        putShort(skipped.toShort())
        putInt(OpusEncoder.SAMPLE_RATE)
        putShort(0) // Change of the volume
        put(0) // Mono or stereo
    }

    private fun comment(): ByteArray {
        val encoder = "StickerLink".encodeToByteArray()
        return littleEndian(16 + encoder.size) {
            put("OpusTags".encodeToByteArray())
            putInt(encoder.size)
            put(encoder)
            putInt(0) // Number of further comments
        }
    }

    private fun page(content: List<ByteArray>, position: Long, type: Int, number: Int): ByteArray {
        // A segment that is not full marks the end of a packet
        val sizes = content.flatMap { packet ->
            List(packet.size / SEGMENT_SIZE) { SEGMENT_SIZE } + packet.size % SEGMENT_SIZE
        }
        val page = littleEndian(27 + sizes.size + content.sumOf { it.size }) {
            put("OggS".encodeToByteArray())
            put(0) // Version
            put(type.toByte())
            putLong(position)
            putInt(SERIAL_NUMBER)
            putInt(number)
            putInt(0) // Checksum, added below
            put(sizes.size.toByte())
            sizes.forEach { put(it.toByte()) }
            content.forEach { put(it) }
        }
        ByteBuffer.wrap(page).order(ByteOrder.LITTLE_ENDIAN).putInt(22, checksum(page))
        return page
    }

    private fun segmentCount(packet: ByteArray) = packet.size / SEGMENT_SIZE + 1

    private fun littleEndian(size: Int, write: ByteBuffer.() -> Unit): ByteArray =
        ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN).apply(write).array()

    private val CHECKSUM_TABLE = IntArray(256) { index ->
        var value = index shl 24
        repeat(8) { value = if (value < 0) (value shl 1) xor 0x04C11DB7 else value shl 1 }
        value
    }

    /** Not the same as [java.util.zip.CRC32], which uses the bits in reverse order. */
    private fun checksum(data: ByteArray): Int = data.fold(0) { value, byte ->
        (value shl 8) xor CHECKSUM_TABLE[(value ushr 24) xor (byte.toInt() and 0xFF)]
    }
}
