package de.andreasnoebel.stickerlink.persistence

import android.content.Context
import android.util.Log
import de.andreasnoebel.stickerlink.libwebp.StickerSource
import de.andreasnoebel.stickerlink.sound.SoundSource
import de.andreasnoebel.stickerlink.whatsapp.StickerPack
import de.andreasnoebel.stickerlink.whatsapp.StickerSound
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID

class LocalStorageWrapper(context: Context) {

    // Contains the actual imported stickers which are in the database end exposed by the content provider
    private val stickerAssetsDir = File(context.filesDir, "stickers_asset")

    // The imported images, so that stickers can be edited later. They can be large and stickers also
    // work without them, so they would only use up the limited space of the backup.
    private val originalsDir = File(context.noBackupFilesDir, "sticker_originals")

    // Resources of the current sticker creation process
    private val stickerStagingDir = File(context.cacheDir, "sticker_staging")

    // Temp folder for various tasks (conversion, downloads)
    private val tempDir = File(context.cacheDir, "tmp")

    init {
        stickerAssetsDir.mkdirs()
        stickerStagingDir.mkdirs()
        tempDir.deleteRecursively()
        tempDir.mkdirs()
    }

    fun moveToStickerPack(source: File, packIdentifier: String, name: String?): File {
        val destination = File(stickerAssetsDir, "${packIdentifier}/${name ?: source.name}")
        destination.parentFile?.mkdirs()
        source.renameToBWithFallback(destination)
        return destination
    }

    fun saveToTempFile(inputStream: InputStream): File {
        val outputFile = createEmptyTempFile()
        val outputStream = outputFile.outputStream()
        inputStream.use { input -> outputStream.use { output -> input.copyTo(output) } }
        inputStream.close()
        outputStream.close()
        return outputFile
    }

    /** Throws an exception if there are more than [maxSize] bytes. */
    fun saveToTempFile(inputStream: InputStream, maxSize: Long): File {
        val file = createEmptyTempFile()
        try {
            inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var size = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count == -1) break
                        size += count
                        if (size > maxSize) throw IOException("File is too large")
                        output.write(buffer, 0, count)
                    }
                }
            }
        } catch (e: IOException) {
            file.delete()
            throw e
        }
        return file
    }

    fun createEmptyTempFile(): File{
        val tempFileName = createUniqueFileName()
        val outputFile = File(tempDir, tempFileName)
        return outputFile
    }

    fun getTrayIconFile(stickerPack: StickerPack): File? {
        val iconFile = File(stickerAssetsDir, "${stickerPack.identifier}/${stickerPack.trayImageFile}")
        if (!iconFile.exists()) {
            Log.e(TAG, "getTrayIconFile: $iconFile not found")
            return null
        } else {
            return iconFile
        }
    }

    fun getStickerFile(packIdentifier: String, fileName: String) =
        File(stickerAssetsDir, "$packIdentifier/$fileName")

    fun getStickerImageFiles(stickerPack: StickerPack): List<File>? {
        val stickerFiles = stickerPack.stickers.map {
            val file = File(stickerAssetsDir, "${stickerPack.identifier}/${it.imageFileName}")
            if (!file.exists()) {
                Log.e(TAG, "getStickerImageFiles: $file not found")
                return null
            }
            file
        }
        return stickerFiles
    }

    fun deleteStickerPack(stickerPack: StickerPack) = deleteStickerPack(stickerPack.identifier)

    fun deleteStickerPack(packIdentifier: String) {
        File(stickerAssetsDir, packIdentifier).deleteRecursively()
        File(originalsDir, packIdentifier).deleteRecursively()
    }

    /** Keeps a copy of the original. A sticker without one can still be used, so errors are ignored. */
    fun saveSource(packIdentifier: String, stickerFileName: String, source: StickerSource) {
        val original = originalFile(packIdentifier, stickerFileName)
        val edit = editFile(packIdentifier, stickerFileName)
        try {
            original.parentFile?.mkdirs()
            source.original.copyTo(original, overwrite = true)
            edit.writeText(Json.encodeToString(source.edit))
        } catch (e: IOException) {
            Log.w(TAG, "Original of $stickerFileName could not be saved", e)
            original.delete()
            edit.delete()
        }
    }

    /** Returns null for stickers from older versions of the app and after restoring a backup. */
    fun getSource(packIdentifier: String, stickerFileName: String): StickerSource? {
        val original = originalFile(packIdentifier, stickerFileName).takeIf { it.exists() }
            ?: return null
        return try {
            StickerSource(
                original,
                Json.decodeFromString(editFile(packIdentifier, stickerFileName).readText())
            )
        } catch (e: Exception) {
            Log.w(TAG, "Settings of $stickerFileName could not be read", e)
            null
        }
    }

    /** The same as [saveSource]. Large files, like videos, are not kept. */
    fun saveSoundSource(packIdentifier: String, soundFileName: String, source: SoundSource) {
        if (source.original.length() > MAX_SOUND_ORIGINAL_SIZE) return
        val original = originalFile(packIdentifier, soundFileName)
        val range = editFile(packIdentifier, soundFileName)
        try {
            original.parentFile?.mkdirs()
            source.original.copyTo(original, overwrite = true)
            range.writeText(Json.encodeToString(source.range))
        } catch (e: IOException) {
            Log.w(TAG, "Original of $soundFileName could not be saved", e)
            original.delete()
            range.delete()
        }
    }

    fun getSoundSource(packIdentifier: String, soundFileName: String): SoundSource? {
        val original = originalFile(packIdentifier, soundFileName).takeIf { it.exists() }
            ?: return null
        return try {
            SoundSource(
                original, Json.decodeFromString(editFile(packIdentifier, soundFileName).readText())
            )
        } catch (e: Exception) {
            Log.w(TAG, "Range of $soundFileName could not be read", e)
            null
        }
    }

    fun deleteUnusedSounds(stickerPack: StickerPack) {
        val used = stickerPack.stickers.mapNotNull { it.soundFileName }.toSet()
        File(stickerAssetsDir, stickerPack.identifier).listFiles().orEmpty()
            .filter { it.name.endsWith(StickerSound.EXTENSION) && it.name !in used }
            .forEach { it.delete() }
    }

    fun deleteUnusedSources(stickerPack: StickerPack) {
        val used = stickerPack.stickers.flatMap { listOfNotNull(it.imageFileName, it.soundFileName) }
            .flatMap {
                listOf(
                    originalFile(stickerPack.identifier, it), editFile(stickerPack.identifier, it)
                )
            }.toSet()
        File(originalsDir, stickerPack.identifier).listFiles().orEmpty()
            .filter { it !in used }.forEach { it.delete() }
    }

    fun getOriginalsSizeInBytes(): Long =
        originalsDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    private fun originalFile(packIdentifier: String, stickerFileName: String) =
        File(originalsDir, "$packIdentifier/$stickerFileName.original")

    private fun editFile(packIdentifier: String, stickerFileName: String) =
        File(originalsDir, "$packIdentifier/$stickerFileName.json")

    fun getCacheSizeInBytes(): Long {
        return stickerStagingDir.parentFile?.walkTopDown()?.filter { it.isFile }
            ?.map { it.length() }?.sum() ?: 0
    }

    fun clearCacheDir(){
        stickerStagingDir.parentFile?.deleteRecursively()
        stickerStagingDir.mkdirs()
        tempDir.mkdirs()
    }

    fun clearStagingDir(){
        stickerStagingDir.deleteRecursively()
        stickerStagingDir.mkdirs()
    }

    private fun createUniqueFileName(): String {
        return "${System.currentTimeMillis() / 1000}_${UUID.randomUUID()}"
    }

    private fun File.renameToBWithFallback(destination: File) {
        val renamed = this.renameTo(destination)
        if (!renamed) {
            val inputStream = this.inputStream()
            val outputStream = destination.outputStream()
            inputStream.use { input -> outputStream.use { output -> input.copyTo(output) } }
            inputStream.close()
            outputStream.close()
            this.delete()
        }
    }

    companion object {
        const val TAG = "LocalStorageWrapper"
        private const val MAX_SOUND_ORIGINAL_SIZE = 20 * 1024 * 1024L
    }

}