package de.andreasnoebel.stickerlink.whatsapp

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.text.TextUtils
import android.util.Log
import androidx.room.Room
import de.andreasnoebel.stickerlink.BuildConfig
import de.andreasnoebel.stickerlink.persistence.room.AppDatabase
import java.io.File
import java.io.FileNotFoundException
import java.util.Objects


class StickerContentProvider : ContentProvider() {

    companion object {
        private const val METADATA = "metadata"
        private const val STICKERS = "stickers"
        private const val STICKERS_ASSET = "stickers_asset"

        /**
        Do not change the strings listed below, as these are used by WhatsApp.
        And changing these will break the interface between sticker app and WhatsApp.
         */
        private const val METADATA_CODE = 1
        private const val METADATA_CODE_FOR_SINGLE_PACK = 2
        private const val STICKERS_CODE = 3
        private const val STICKERS_ASSET_CODE = 4

        private const val STICKER_PACK_IDENTIFIER_IN_QUERY = "sticker_pack_identifier"
        private const val STICKER_PACK_NAME_IN_QUERY = "sticker_pack_name"
        private const val STICKER_PACK_PUBLISHER_IN_QUERY = "sticker_pack_publisher"
        private const val STICKER_PACK_ICON_IN_QUERY = "sticker_pack_icon"
        private const val ANDROID_APP_DOWNLOAD_LINK_IN_QUERY = "android_play_store_link"
        private const val IOS_APP_DOWNLOAD_LINK_IN_QUERY = "ios_app_download_link"
        private const val PUBLISHER_EMAIL = "sticker_pack_publisher_email"
        private const val PUBLISHER_WEBSITE = "sticker_pack_publisher_website"
        private const val PRIVACY_POLICY_WEBSITE = "sticker_pack_privacy_policy_website"
        private const val LICENSE_AGREEMENT_WEBSITE = "sticker_pack_license_agreement_website"
        private const val IMAGE_DATA_VERSION = "image_data_version"
        private const val AVOID_CACHE = "whatsapp_will_not_cache_stickers"
        private const val ANIMATED_STICKER_PACK = "animated_sticker_pack"

        private const val STICKER_FILE_NAME_IN_QUERY = "sticker_file_name"
        private const val STICKER_FILE_EMOJI_IN_QUERY = "sticker_emoji"

        // Ignored by WhatsApp before version 2.26.48.10
        private const val STICKER_SOUND_FILE_NAME_IN_QUERY = "sticker_sound_file_name"

        private const val TAG = "Provider"
    }

    private lateinit var appDatabase: AppDatabase

    private val matcher = UriMatcher(UriMatcher.NO_MATCH)
    private val authority: String = "${BuildConfig.APPLICATION_ID}.${BuildConfig.CONTENT_PROVIDER}"

    override fun onCreate(): Boolean {

        val con = context ?: return false
        check(authority.startsWith(Objects.requireNonNull(con).packageName)) {
            "Your authority ($authority) for the content provider should start with your package name: ${context!!.packageName}"
        }


        appDatabase = Room.databaseBuilder(con, AppDatabase::class.java, "database-name")
            .allowMainThreadQueries().build()


        matcher.addURI(authority, METADATA, METADATA_CODE)
        matcher.addURI(authority, "$METADATA/*", METADATA_CODE_FOR_SINGLE_PACK)
        matcher.addURI(authority, "$STICKERS/*", STICKERS_CODE)
        matcher.addURI(authority, "$STICKERS_ASSET/*/*", STICKERS_ASSET_CODE)

        return true
    }


    private fun getStickerPackInfo(uri: Uri, stickerPackList: List<StickerPack>): Cursor {
        val cursor = MatrixCursor(
            arrayOf(
                STICKER_PACK_IDENTIFIER_IN_QUERY,
                STICKER_PACK_NAME_IN_QUERY,
                STICKER_PACK_PUBLISHER_IN_QUERY,
                STICKER_PACK_ICON_IN_QUERY,
                ANDROID_APP_DOWNLOAD_LINK_IN_QUERY,
                IOS_APP_DOWNLOAD_LINK_IN_QUERY,
                PUBLISHER_EMAIL,
                PUBLISHER_WEBSITE,
                PRIVACY_POLICY_WEBSITE,
                LICENSE_AGREEMENT_WEBSITE,
                IMAGE_DATA_VERSION,
                AVOID_CACHE,
                ANIMATED_STICKER_PACK
            )
        )
        for (stickerPack in stickerPackList) {
            val builder = cursor.newRow()
            builder.add(stickerPack.identifier)
            builder.add(stickerPack.name)
            // Packs can come from older versions, which did not check them
            builder.add(MetadataKind.PUBLISHER.clean(stickerPack.publisher))
            builder.add(stickerPack.trayImageFile)
            builder.add(MetadataKind.PLAY_STORE.clean(stickerPack.androidPlayStoreLink))
            builder.add(MetadataKind.APP_STORE.clean(stickerPack.iosAppStoreLink))
            builder.add(MetadataKind.EMAIL.clean(stickerPack.publisherEmail))
            builder.add(MetadataKind.LINK.clean(stickerPack.publisherWebsite))
            builder.add(MetadataKind.LINK.clean(stickerPack.privacyPolicyWebsite))
            builder.add(MetadataKind.LINK.clean(stickerPack.licenseAgreementWebsite))
            builder.add(stickerPack.imageDataVersion)
            builder.add(if (stickerPack.avoidCache) 1 else 0)
            builder.add(if (stickerPack.animatedStickerPack) 1 else 0)
        }
        cursor.setNotificationUri(context?.contentResolver, uri)
        return cursor
    }

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?
    ): Cursor {
        Log.d(TAG, "query: $uri")
        val code = matcher.match(uri)

        when (code) {
            METADATA_CODE -> {
                Log.d(TAG, "getPackForAllStickerPacks")
                return getPackForAllStickerPacks(uri)
            }

            METADATA_CODE_FOR_SINGLE_PACK -> {
                Log.d(TAG, "getCursorForSingleStickerPack")
                return getCursorForSingleStickerPack(uri)
            }

            STICKERS_CODE -> {
                Log.d(TAG, "getStickersForAStickerPack")
                return getStickersForAStickerPack(uri)
            }

            else -> {
                throw IllegalArgumentException("Unknown URI: $uri")
            }
        }
    }

    override fun getType(uri: Uri): String {
        Log.d(TAG, "getType: $uri")
        return when (matcher.match(uri)) {
            METADATA_CODE -> "vnd.android.cursor.dir/vnd.$authority.$METADATA"
            METADATA_CODE_FOR_SINGLE_PACK -> "vnd.android.cursor.item/vnd.$authority.$METADATA"
            STICKERS_CODE -> "vnd.android.cursor.dir/vnd.$authority.$STICKERS"
            STICKERS_ASSET_CODE -> {
                val name = uri.lastPathSegment.orEmpty()
                when {
                    name.endsWith(".png") -> "image/png"
                    name.endsWith(StickerSound.EXTENSION) -> "audio/ogg"
                    else -> "image/webp"
                }
            }
            else -> throw java.lang.IllegalArgumentException("Unknown URI: $uri")
        }
    }

    private fun getStickerPackList(): List<StickerPack> {
        val databaseOutput = appDatabase.stickerPackDao().getAllStickerPacksBlocking()
        return databaseOutput
    }

    private fun getPackForAllStickerPacks(uri: Uri): Cursor {
        return getStickerPackInfo(uri, getStickerPackList())
    }

    private fun getStickersForAStickerPack(uri: Uri): Cursor {
        val identifier = uri.lastPathSegment
        val cursor = MatrixCursor(
            arrayOf(
                STICKER_FILE_NAME_IN_QUERY,
                STICKER_FILE_EMOJI_IN_QUERY,
                STICKER_SOUND_FILE_NAME_IN_QUERY
            )
        )
        for (stickerPack in getStickerPackList()) {
            if (identifier.equals(stickerPack.identifier)) {
                for (sticker in stickerPack.stickers) {
                    cursor.addRow(
                        arrayOf(
                            sticker.imageFileName,
                            TextUtils.join(",", sticker.emojiForWhatsApp),
                            // WhatsApp would reject the pack because of a missing file
                            sticker.soundFileName?.takeIf {
                                stickerFile(stickerPack.identifier, it).exists()
                            }
                        )
                    )
                }
            }
        }
        cursor.setNotificationUri(context?.contentResolver, uri)
        return cursor
    }

    private fun getCursorForSingleStickerPack(uri: Uri): Cursor {
        val identifier = uri.lastPathSegment
        val stickerPackList = getStickerPackList()
        for (stickerPack in stickerPackList) {
            if (identifier == stickerPack.identifier) {
                Log.d(TAG, "getCursorForSingleStickerPack: Found Direct Identifier")
                return getStickerPackInfo(uri, listOf(stickerPack))
            }
        }
        Log.d(TAG, "getCursorForSingleStickerPack: No Match :(")
        return getStickerPackInfo(uri, ArrayList())
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor {
        Log.d(TAG, "openAssetFile: $uri $mode")
        val file = findStickerFile(uri) ?: throw FileNotFoundException("No sticker file for: $uri")
        return AssetFileDescriptor(
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY), 0,
            AssetFileDescriptor.UNKNOWN_LENGTH
        )
    }

    /**
     * Only returns files that belong to a sticker pack in the database, so that a crafted uri can not
     * be used to read other files of the app.
     */
    private fun findStickerFile(uri: Uri): File? {
        if (matcher.match(uri) != STICKERS_ASSET_CODE) return null
        val (_, identifier, fileName) = uri.pathSegments
        val stickerPack = getStickerPackList().find { it.identifier == identifier } ?: return null
        val isPartOfPack = fileName == stickerPack.trayImageFile ||
                stickerPack.stickers.any { it.imageFileName == fileName || it.soundFileName == fileName }
        if (!isPartOfPack) return null
        return stickerFile(identifier, fileName)
    }

    private fun stickerFile(identifier: String, fileName: String) =
        File(context?.filesDir, "$STICKERS_ASSET/$identifier/$fileName")

    // Other apps can call these functions, so they must not crash the app
    override fun insert(p0: Uri, p1: ContentValues?): Uri? = null

    override fun delete(p0: Uri, p1: String?, p2: Array<out String>?): Int = 0

    override fun update(p0: Uri, p1: ContentValues?, p2: String?, p3: Array<out String>?): Int = 0
}
