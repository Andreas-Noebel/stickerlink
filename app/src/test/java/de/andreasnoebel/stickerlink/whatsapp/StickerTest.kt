package de.andreasnoebel.stickerlink.whatsapp

import de.andreasnoebel.stickerlink.persistence.room.StickerTypeConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StickerTest {

    @Test
    fun emojisAndSoundsSurviveSaving() {
        val stickers = listOf(
            Sticker("a.webp", emptyList(), 1),
            Sticker("b.webp", listOf("😀"), 1),
            Sticker("c.webp", listOf("👩🏽‍💻", "🇩🇪", "*️⃣"), 1),
            Sticker("d.webp", listOf("😀"), 1, "sound3.opus"),
            Sticker("e.webp", emptyList(), 1, "sound4.opus")
        )
        val text = StickerTypeConverter.stickerListToString(stickers)
        assertEquals(stickers, StickerTypeConverter.stringToStickerList(text))
    }

    @Test
    fun packsOfOlderVersionsKeepTheirEmojis() = assertEquals(
        listOf(Sticker("image0.webp", listOf("❤️"), 1), Sticker("image1.webp", listOf("⭐"), 1)),
        StickerTypeConverter.stringToStickerList("image0.webp#1#❤️\$image1.webp#1#⭐")
    )

    @Test
    fun whatsAppAlwaysGetsAnEmoji() {
        assertEquals(listOf("⭐"), Sticker("a", emptyList(), 1).emojiForWhatsApp)
        assertEquals(listOf("😀", "🐱"), Sticker("a", listOf("😀", "🐱"), 1).emojiForWhatsApp)
    }

    @Test
    fun emojiThatWouldBreakTheDataIsNotUsable() {
        assertFalse(Sticker.isUsable("#️⃣"))
        assertTrue(Sticker.isUsable("😀"))
    }

    @Test
    fun soundCannotPointToOtherFiles() {
        assertFalse(Sticker.isUsable("sound:a.opus"))
        assertEquals(
            Sticker("a.webp", listOf("😀"), 1),
            Sticker.fromDataString("a.webp#1#😀#sound:../../secret.opus")
        )
    }
}
