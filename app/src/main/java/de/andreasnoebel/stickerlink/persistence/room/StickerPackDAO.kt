package de.andreasnoebel.stickerlink.persistence.room

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import de.andreasnoebel.stickerlink.whatsapp.StickerPack

@Dao
abstract class StickerPackDAO {

    /** The oldest pack comes first. */
    @Query(
        """
            SELECT * FROM stickerpacks ORDER BY rowid
        """
    )
    abstract suspend fun getAllStickerPacks(): List<StickerPack>

    @Query(
        """
            SELECT * FROM stickerpacks
        """
    )
    abstract fun getAllStickerPacksBlocking(): List<StickerPack>

    @Query(
        """
            SELECT identifier FROM stickerpacks
        """
    )
    abstract suspend fun getIdentifiers(): List<String>

    @Query(
        """
            SELECT * FROM stickerpacks WHERE identifier=:id
        """
    )
    abstract suspend fun getStickerPack(id: String): StickerPack

    @Query(
        """
            SELECT * FROM stickerpacks WHERE identifier=:id
        """
    )
    abstract suspend fun findStickerPack(id: String): StickerPack?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insert(entity: StickerPack): Long

    @Update(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun update(entity: StickerPack)

    @Delete
    abstract suspend fun delete(entity: StickerPack): Int

}