package de.andreasnoebel.stickerlink.persistence

import android.graphics.BitmapFactory
import android.util.Log
import de.andreasnoebel.stickerlink.libwebp.ConverterUtils
import de.andreasnoebel.stickerlink.libwebp.StickerEdit
import de.andreasnoebel.stickerlink.libwebp.StickerSource
import de.andreasnoebel.stickerlink.persistence.room.StickerPackDAO
import de.andreasnoebel.stickerlink.whatsapp.Sticker
import de.andreasnoebel.stickerlink.whatsapp.StickerPack
import de.andreasnoebel.stickerlink.whatsapp.StickerSound
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

/**
 * Saves sticker packs as a ZIP file, together with everything that is needed to edit them later.
 *
 * Files can come from other people, so nothing in them is trusted: names of files are only used to
 * find them within the ZIP file, and everything is checked before it is added.
 */
@Singleton
class PackArchive @Inject constructor(
    private val localStorageWrapper: LocalStorageWrapper,
    private val stickerPackDAO: StickerPackDAO
) {
    /**
     * @property imported identifiers of the new packs
     * @property existing number of packs that have been skipped, because they have not changed
     * @property failed number of packs that are damaged
     */
    data class ImportResult(val imported: List<String>, val existing: Int, val failed: Int)

    class InvalidArchiveException(message: String, cause: Throwable? = null) :
        IOException(message, cause)

    class NoPacksException : IOException("No packs to export")

    /** The file was made by a newer version of the app. */
    class NewerArchiveException : IOException("Unknown version of the format")

    @Serializable
    private data class Version(val version: Int)

    @Serializable
    private data class Manifest(val version: Int, val packs: List<Pack>)

    @Serializable
    private data class Pack(
        val identifier: String,
        val imageDataVersion: String,
        val name: String,
        val publisher: String = "",
        val publisherEmail: String = "",
        val publisherWebsite: String = "",
        val privacyPolicyWebsite: String = "",
        val licenseAgreementWebsite: String = "",
        val iosAppStoreLink: String = "",
        val androidPlayStoreLink: String = "",
        val trayIcon: String? = null,
        val stickers: List<PackSticker>
    )

    @Serializable
    private data class PackSticker(
        val image: String,
        val emojis: List<String> = emptyList(),
        val original: String? = null,
        val edit: StickerEdit? = null,
        val sound: String? = null
    )

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }
    private val importMutex = Mutex()

    /** @param identifiers of the packs, or null for all packs */
    suspend fun export(identifiers: List<String>?, output: OutputStream) =
        withContext(Dispatchers.IO) {
            val packs = stickerPackDAO.getAllStickerPacks()
                .filter { identifiers == null || it.identifier in identifiers }
            if (packs.isEmpty()) throw NoPacksException()
            ZipOutputStream(output).use { zip ->
                // The images are already compressed
                zip.setLevel(0)
                val exported = packs.mapIndexed { index, pack ->
                    exportPack(pack, "pack${index + 1}") { name, file ->
                        ensureActive()
                        zip.putNextEntry(ZipEntry(name))
                        file.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
                zip.putNextEntry(ZipEntry(MANIFEST))
                zip.write(json.encodeToString(Manifest(VERSION, exported)).encodeToByteArray())
                zip.closeEntry()
            }
        }

    private fun exportPack(
        pack: StickerPack, directory: String, add: (name: String, file: File) -> Unit
    ): Pack {
        val trayIcon = localStorageWrapper.getTrayIconFile(pack)?.let {
            "$directory/tray_icon.png".also { name -> add(name, it) }
        }
        val stickers = pack.stickers.mapIndexedNotNull { index, sticker ->
            val file = localStorageWrapper.getStickerFile(pack.identifier, sticker.imageFileName)
            if (!file.exists()) return@mapIndexedNotNull null
            val image = "$directory/sticker${index + 1}.webp".also { add(it, file) }
            val source = localStorageWrapper.getSource(pack.identifier, sticker.imageFileName)
            val original = source?.let {
                "$directory/original${index + 1}".also { name -> add(name, it.original) }
            }
            val sound = sticker.soundFileName
                ?.let { localStorageWrapper.getStickerFile(pack.identifier, it) }
                ?.takeIf { it.exists() }
                ?.let {
                    "$directory/sound${index + 1}${StickerSound.EXTENSION}"
                        .also { name -> add(name, it) }
                }
            PackSticker(image, sticker.emoji, original, source?.edit, sound)
        }
        return Pack(
            identifier = pack.identifier,
            imageDataVersion = pack.imageDataVersion,
            name = pack.name,
            publisher = pack.publisher,
            publisherEmail = pack.publisherEmail,
            publisherWebsite = pack.publisherWebsite,
            privacyPolicyWebsite = pack.privacyPolicyWebsite,
            licenseAgreementWebsite = pack.licenseAgreementWebsite,
            iosAppStoreLink = pack.iosAppStoreLink,
            androidPlayStoreLink = pack.androidPlayStoreLink,
            trayIcon = trayIcon,
            stickers = stickers
        )
    }

    suspend fun import(input: InputStream): ImportResult = withContext(Dispatchers.IO) {
        importMutex.withLock {
            val file = localStorageWrapper.saveToTempFile(input)
            try {
                ZipFile(file).use { zip -> importPacks(zip) }
            } catch (e: ZipException) {
                throw InvalidArchiveException("Not a ZIP file", e)
            } finally {
                file.delete()
            }
        }
    }

    private suspend fun importPacks(zip: ZipFile): ImportResult {
        val imported = mutableListOf<String>()
        var existing = 0
        var failed = 0
        for (pack in readManifest(zip).packs) {
            try {
                val identifier = importPack(zip, pack)
                if (identifier == null) existing++ else imported += identifier
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Pack could not be imported", e)
                failed++
            }
        }
        return ImportResult(imported, existing, failed)
    }

    private fun readManifest(zip: ZipFile): Manifest {
        val text = extract(zip, MANIFEST, MAX_MANIFEST_SIZE).run {
            readText().also { delete() }
        }
        return try {
            // The rest of the file can be completely different in newer versions
            if (json.decodeFromString<Version>(text).version > VERSION) throw NewerArchiveException()
            json.decodeFromString<Manifest>(text)
        } catch (e: SerializationException) {
            throw InvalidArchiveException("Damaged description", e)
        } catch (e: IllegalArgumentException) {
            throw InvalidArchiveException("Damaged description", e)
        }
    }

    /** Returns null if the same pack already exists. */
    private suspend fun importPack(zip: ZipFile, pack: Pack): String? {
        if (pack.stickers.isEmpty() || pack.stickers.size > MAX_STICKERS)
            throw InvalidArchiveException("Wrong number of stickers")
        val sameIdentifier = stickerPackDAO.findStickerPack(pack.identifier)
        if (sameIdentifier?.imageDataVersion == pack.imageDataVersion) return null

        // Keeping the identifier connects a restored pack with the one in WhatsApp
        val isUsable = sameIdentifier == null && VALID_IDENTIFIER.matches(pack.identifier)
        val identifier = if (isUsable) pack.identifier else newIdentifier()
        // Could be left from an import that has been interrupted
        localStorageWrapper.deleteStickerPack(identifier)
        try {
            val stickers = pack.stickers.mapIndexed { index, sticker ->
                importSticker(zip, sticker, identifier, "image$index.webp")
                    .copy(soundFileName = importSound(zip, sticker.sound, identifier, index))
            }
            importTrayIcon(zip, pack.trayIcon, identifier, stickers.first())
            stickerPackDAO.insert(
                StickerPack(
                    identifier = identifier,
                    imageDataVersion = pack.imageDataVersion.toLongOrNull()?.toString() ?: "1",
                    name = pack.name.limited().ifBlank { "StickerLink" },
                    publisher = pack.publisher.limited(),
                    publisherEmail = pack.publisherEmail.limited(),
                    publisherWebsite = pack.publisherWebsite.limited(),
                    privacyPolicyWebsite = pack.privacyPolicyWebsite.limited(),
                    licenseAgreementWebsite = pack.licenseAgreementWebsite.limited(),
                    iosAppStoreLink = pack.iosAppStoreLink.limited(),
                    androidPlayStoreLink = pack.androidPlayStoreLink.limited(),
                    animatedStickerPack = true,
                    stickers = stickers,
                    totalSize = stickers.size.toLong()
                )
            )
        } catch (e: Throwable) {
            localStorageWrapper.deleteStickerPack(identifier)
            throw e
        }
        return identifier
    }

    private fun importSticker(
        zip: ZipFile, sticker: PackSticker, identifier: String, fileName: String
    ): Sticker {
        val image = extract(zip, sticker.image, MAX_STICKER_SIZE)
        if (!image.isImage("image/webp", STICKER_SIZE)) {
            image.delete()
            throw InvalidArchiveException("Not a sticker: ${sticker.image}")
        }
        localStorageWrapper.moveToStickerPack(image, identifier, fileName)

        // The sticker can be used without its original, so problems with it are not important
        if (sticker.original != null && sticker.edit?.isValid == true) {
            try {
                val original = extract(zip, sticker.original, MAX_ORIGINAL_SIZE)
                if (original.isImage()) localStorageWrapper
                    .saveSource(identifier, fileName, StickerSource(original, sticker.edit))
                original.delete()
            } catch (e: IOException) {
                Log.w(TAG, "Original could not be imported", e)
            }
        }
        val emojis = sticker.emojis.filter(Sticker::isUsable).take(Sticker.MAX_EMOJIS)
        return Sticker(fileName, emojis, 1)
    }

    /** The sticker can be used without its sound, so a wrong one is left out. */
    private fun importSound(zip: ZipFile, name: String?, identifier: String, index: Int): String? {
        if (name == null) return null
        val sound = try {
            extract(zip, name, StickerSound.MAX_SIZE)
        } catch (e: IOException) {
            Log.w(TAG, "Sound could not be imported", e)
            return null
        }
        if (!StickerSound.isValid(sound.readBytes())) {
            Log.w(TAG, "Not a sound for WhatsApp: $name")
            sound.delete()
            return null
        }
        val fileName = "sound$index${StickerSound.EXTENSION}"
        localStorageWrapper.moveToStickerPack(sound, identifier, fileName)
        return fileName
    }

    private fun importTrayIcon(
        zip: ZipFile, name: String?, identifier: String, firstSticker: Sticker
    ) {
        val trayIcon = try {
            name?.let { extract(zip, it, MAX_TRAY_ICON_SIZE) }
                ?.takeIf { it.isImage("image/png", TRAY_ICON_SIZE) }
        } catch (_: IOException) {
            null
        } ?: localStorageWrapper.createEmptyTempFile().also {
            val sticker = localStorageWrapper.getStickerFile(identifier, firstSticker.imageFileName)
            ConverterUtils.scaleToTrayIcon(sticker, it)
        }
        localStorageWrapper.moveToStickerPack(trayIcon, identifier, "tray_icon.png")
    }

    private suspend fun newIdentifier(): String {
        val used = stickerPackDAO.getIdentifiers().toSet()
        val seconds = System.currentTimeMillis() / 1000
        return generateSequence(1) { it + 1 }.map { "stickerlink_${seconds}_$it" }
            .first { it !in used }
    }

    private fun extract(zip: ZipFile, name: String, maxSize: Long): File {
        val entry = zip.getEntry(name) ?: throw InvalidArchiveException("Missing file: $name")
        // The size in the ZIP file can be wrong, so it is limited while reading
        return localStorageWrapper.saveToTempFile(zip.getInputStream(entry), maxSize)
    }

    private fun File.isImage(type: String? = null, size: Int? = null): Boolean {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, options)
        return options.outMimeType != null && (type == null || options.outMimeType == type)
                && (size == null || options.outWidth == size && options.outHeight == size)
    }

    private fun String.limited() = take(MAX_TEXT_LENGTH)

    private companion object {
        const val TAG = "PackArchive"
        const val VERSION = 1
        const val MANIFEST = "stickerlink.json"
        val VALID_IDENTIFIER = Regex("[A-Za-z0-9_]{1,64}")

        // Limits given by WhatsApp
        const val MAX_STICKERS = 30
        const val MAX_STICKER_SIZE = 500 * 1024L
        const val STICKER_SIZE = 512
        const val MAX_TRAY_ICON_SIZE = 50 * 1024L
        const val TRAY_ICON_SIZE = 96
        const val MAX_TEXT_LENGTH = 128

        const val MAX_MANIFEST_SIZE = 10L * 1024 * 1024
        const val MAX_ORIGINAL_SIZE = 100L * 1024 * 1024
    }
}
