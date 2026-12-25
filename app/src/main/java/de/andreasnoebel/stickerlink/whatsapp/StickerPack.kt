package de.andreasnoebel.stickerlink.whatsapp

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "stickerpacks")
data class StickerPack(
    val name: String = "Example Sticker Pack",   // max 128 characters
    @PrimaryKey
    val identifier: String = "0",
    val publisher: String = "Sticker Link",
    val trayImageFile: String = "tray_icon.png",
    val imageDataVersion: String = "0",
    val androidPlayStoreLink: String = "",
    val iosAppStoreLink: String = "",
    val publisherEmail: String = "",
    val publisherWebsite: String = "",
    val privacyPolicyWebsite: String = "",
    val licenseAgreementWebsite: String = "",
    val avoidCache: Boolean = false,
    val animatedStickerPack: Boolean = false,
    val stickers: List<Sticker>,
    val totalSize: Long
)