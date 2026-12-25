package de.andreasnoebel.stickerlink.persistence.room

import androidx.room.TypeConverter
import de.andreasnoebel.stickerlink.whatsapp.Sticker

object StickerTypeConverter {

    private const val SEPARATOR = "$"

    @TypeConverter
    fun stickerListToString(stickerList: List<Sticker>): String{
        return stickerList.joinToString(SEPARATOR) { Sticker.toDataString(it) }
    }

    @TypeConverter
    fun stringToStickerList(s: String): List<Sticker> {
        return s.split(SEPARATOR).map { Sticker.fromDataString(it) }.toList()
    }

}