package de.andreasnoebel.stickerlink.persistence

import android.content.Context
import de.andreasnoebel.stickerlink.R
import de.andreasnoebel.stickerlink.libwebp.StickerSource
import de.andreasnoebel.stickerlink.persistence.room.AppDatabase
import de.andreasnoebel.stickerlink.sound.StickerAudio
import de.andreasnoebel.stickerlink.ui.create.StickerCreationViewModel
import de.andreasnoebel.stickerlink.whatsapp.Sticker
import de.andreasnoebel.stickerlink.whatsapp.StickerPack
import de.andreasnoebel.stickerlink.whatsapp.StickerSound
import java.io.File
import javax.inject.Inject

class StickerPackManager @Inject constructor(
    private val localStorageWrapper: LocalStorageWrapper,
    private val appDatabase: AppDatabase,
    private val context: Context
) {
    suspend fun createStickerPack(
        stickerPackName: String,
        trayIconFile: File,
        stickers: List<File>,
        sources: Map<File, StickerSource>,
        emojis: Map<File, List<String>>,
        sounds: Map<File, StickerAudio>,
        metadata: StickerCreationViewModel.Metadata,
        onSuccess: (StickerPack) -> Unit
    ) {

        val stickerPackId = "stickerlink_${System.currentTimeMillis() / 1000}"

        // Thumbnail
        importStickerTray(stickerPackId, trayIconFile)

        // Sticker
        stickers.forEachIndexed { index, uri ->
            importSticker(stickerPackId, index.toString(), uri, sources[uri])
        }

        val stickerPack = StickerPack(
            identifier = stickerPackId,
            name = stickerPackName,
            totalSize = stickers.size.toLong(),
            stickers = List(stickers.size) { index ->
                Sticker(
                    imageFileName = "image${index}.webp",
                    emojis[stickers[index]].orEmpty(),
                    1,
                    sounds[stickers[index]]?.let { importSound(stickerPackId, index.toString(), it) }
                )
            },
            animatedStickerPack = true,
            publisher = metadata.publisher,
            publisherEmail = metadata.publisherEmail,
            publisherWebsite = metadata.publisherWebsite,
            privacyPolicyWebsite = metadata.privacyPolicy,
            licenseAgreementWebsite = metadata.license,
            iosAppStoreLink = metadata.iosLink,
            androidPlayStoreLink = metadata.androidLink,
            imageDataVersion = (System.currentTimeMillis() / 1000).toString(),
        )
        appDatabase.stickerPackDao().insert(stickerPack)
        localStorageWrapper.clearStagingDir()
        onSuccess(stickerPack)

    }

    /**
     * @param stickerFiles in the new order
     * @param loadedStickers the stickers when editing started. Sharing opens a second window, so
     * stickers may have been added or removed there in the meantime.
     */
    suspend fun updateStickerPack(
        stickerPackId: String,
        updatedName: String,
        trayIconFile: File,
        stickerFiles: List<File>,
        loadedStickers: Set<File>,
        sources: Map<File, StickerSource>,
        emojis: Map<File, List<String>>,
        sounds: Map<File, StickerAudio>,
        metadata: StickerCreationViewModel.Metadata,
        onSuccess: () -> Unit
    ) {

        var source = getStickerPackByID(stickerPackId)
        if (updatedName != source.name) {
            source = source.copy(name = updatedName)
        }
        if (trayIconFile.toString() != source.trayImageFile) {
            File(source.trayImageFile).delete()
            importStickerTray(stickerPackId, trayIconFile)
        }

        val sourceStickerFiles = getStickerFiles(source)
        val stickersToKeep = stickerFiles.filter { it.exists() }
        val addedElsewhere = sourceStickerFiles
            .filter { it !in loadedStickers && it !in stickersToKeep && it.exists() }
            .take((StickerCreationViewModel.MAX_STICKERS - stickersToKeep.size).coerceAtLeast(0))
        val newStickerFiles = stickersToKeep + addedElsewhere
        val removedStickers = sourceStickerFiles.filter { it !in newStickerFiles }
        val existingStickers = sourceStickerFiles.zip(source.stickers).toMap()

        // The order of the files is the order of the pack
        val updatedStickers = newStickerFiles.mapIndexed { index, file ->
            val stickerId = "${System.currentTimeMillis()}_$index"
            val sound = sounds[file]?.let { importSound(stickerPackId, stickerId, it) }
            existingStickers[file]?.let {
                it.copy(
                    emoji = emojis[file] ?: it.emoji,
                    // Nothing is known about the sounds of stickers that were added elsewhere
                    soundFileName = if (file in stickersToKeep) sound else it.soundFileName
                )
            } ?: run {
                val stickerFileName = "image$stickerId.webp"
                importSticker(stickerPackId, stickerId, file, sources[file])
                Sticker(
                    imageFileName = stickerFileName,
                    emoji = emojis[file].orEmpty(),
                    size = 1L,
                    soundFileName = sound
                )
            }
        }

        source = source.copy(stickers = updatedStickers)

        source = source.copy(
            totalSize = source.stickers.size.toLong(),
            imageDataVersion = (System.currentTimeMillis() / 1000).toString()
        )
        removedStickers.forEach { it.delete() }

        source = source.copy(
            publisher = metadata.publisher,
            publisherEmail = metadata.publisherEmail,
            publisherWebsite = metadata.publisherWebsite,
            privacyPolicyWebsite = metadata.privacyPolicy,
            licenseAgreementWebsite = metadata.license,
            iosAppStoreLink = metadata.iosLink,
            androidPlayStoreLink = metadata.androidLink,
        )

        appDatabase.stickerPackDao().update(source)
        localStorageWrapper.deleteUnusedSources(source)
        localStorageWrapper.deleteUnusedSounds(source)
        onSuccess()

    }

    /** For example "My stickers 2", if a pack with the name "My stickers" already exists. */
    suspend fun suggestName(): String {
        val usedNames = appDatabase.stickerPackDao().getAllStickerPacks().map { it.name }.toSet()
        val name = context.getString(R.string.default_pack_name)
        return generateSequence(1) { it + 1 }
            .map { if (it == 1) name else "$name $it" }
            .first { it !in usedNames }
    }

    suspend fun getStickerPackByID(id: String): StickerPack {
        val stickerPack = appDatabase.stickerPackDao().getStickerPack(id)
        return stickerPack
    }


    private fun importStickerTray(identifier: String, source: File) {
        localStorageWrapper.moveToStickerPack(
            source,
            identifier,
            "tray_icon.png"
        )
    }

    private fun importSticker(
        identifier: String, id: String, file: File, source: StickerSource?
    ) {
        val name = "image$id.webp"
        source?.let { localStorageWrapper.saveSource(identifier, name, it) }
        localStorageWrapper.moveToStickerPack(file, identifier, name)
    }

    /** Returns the name of the file. Sounds that are already part of the pack stay as they are. */
    private fun importSound(identifier: String, id: String, sound: StickerAudio): String {
        val existing = localStorageWrapper.getStickerFile(identifier, sound.file.name)
        if (sound.file == existing) return existing.name
        val name = "sound$id${StickerSound.EXTENSION}"
        sound.file.copyTo(localStorageWrapper.getStickerFile(identifier, name), overwrite = true)
        sound.source?.let { localStorageWrapper.saveSoundSource(identifier, name, it) }
        return name
    }

    fun getStickerSounds(stickerPack: StickerPack): Map<File, StickerAudio> =
        getStickerFiles(stickerPack).zip(stickerPack.stickers).mapNotNull { (file, sticker) ->
            val name = sticker.soundFileName ?: return@mapNotNull null
            val sound = localStorageWrapper.getStickerFile(stickerPack.identifier, name)
            if (!sound.exists()) return@mapNotNull null
            file to StickerAudio(
                sound, localStorageWrapper.getSoundSource(stickerPack.identifier, name)
            )
        }.toMap()

    /** The originals of the stickers, as far as they are available. */
    fun getStickerSources(stickerPack: StickerPack): Map<File, StickerSource> =
        getStickerFiles(stickerPack).mapNotNull { file ->
            localStorageWrapper.getSource(stickerPack.identifier, file.name)?.let { file to it }
        }.toMap()

    fun getStickerEmojis(stickerPack: StickerPack): Map<File, List<String>> =
        getStickerFiles(stickerPack).zip(stickerPack.stickers.map { it.emoji }).toMap()

    fun getStickerTrayFile(stickerPack: StickerPack): File {
        val stickerPackDir = stickerPack.getDirectory(context)
        val trayIconUri = File(stickerPackDir, stickerPack.trayImageFile)
        return trayIconUri
    }

    fun getStickerFiles(stickerPack: StickerPack): List<File> {
        val stickerPackDir = stickerPack.getDirectory(context)
        val stickerFiles = stickerPack.stickers.map { File(stickerPackDir, it.imageFileName) }
        return stickerFiles
    }

    private fun StickerPack.getDirectory(context: Context): File {
        return File(context.filesDir, "stickers_asset/${this.identifier}")
    }

}