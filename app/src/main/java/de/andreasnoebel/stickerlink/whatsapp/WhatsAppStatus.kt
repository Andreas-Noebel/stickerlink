package de.andreasnoebel.stickerlink.whatsapp

import android.content.Context

fun interface WhatsAppStatus {
    /** Whether the pack was added to WhatsApp, or null if WhatsApp is not installed. */
    fun isAdded(stickerPackIdentifier: String): Boolean?
}

class InstalledWhatsAppStatus(private val context: Context) : WhatsAppStatus {
    override fun isAdded(stickerPackIdentifier: String): Boolean? =
        if (WhitelistCheck.isWhatsAppInstalled(context)) {
            WhitelistCheck.isWhitelisted(context, stickerPackIdentifier)
        } else {
            null
        }
}
