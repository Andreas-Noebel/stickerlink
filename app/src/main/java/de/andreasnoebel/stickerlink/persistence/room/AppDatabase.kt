package de.andreasnoebel.stickerlink.persistence.room

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import de.andreasnoebel.stickerlink.whatsapp.StickerPack

@Database(
    entities = [StickerPack::class], version = 1
)

@TypeConverters(StickerTypeConverter::class)
abstract class AppDatabase: RoomDatabase() {

    abstract fun stickerPackDao() : StickerPackDAO

}