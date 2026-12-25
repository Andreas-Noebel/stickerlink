package de.andreasnoebel.stickerlink.api

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URL
import java.net.URLConnection

/** Finds and downloads images from links, also from links to a page about an image. */
object ImageLinks {

    private const val TIMEOUT = 15_000

    // The preview image is named at the start of a page
    private const val MAX_PAGE_SIZE = 512 * 1024

    private val link = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)
    private val sevenTvPage = Regex(
        """https?://(?:www\.|old\.)?7tv\.app/emotes/(\w+).*""", RegexOption.IGNORE_CASE
    )
    private val metaTag = Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val imageProperty = Regex(
        """(?:property|name)\s*=\s*["']?(?:og:image(?::url|:secure_url)?|twitter:image)["'\s/>]""",
        RegexOption.IGNORE_CASE
    )
    private val content = Regex(
        """content\s*=\s*(?:"([^"]*)"|'([^']*)')""", RegexOption.IGNORE_CASE
    )

    /** Returns the first link of a text. Apps often share a title together with the link. */
    fun findIn(text: String): String? = link.find(text)?.value
        ?.trimEnd('.', ',', ';', ':', '!', '?', '\'')
        ?.let { if ('(' in it) it else it.trimEnd(')') }

    /** Pages of 7TV don't work without JavaScript, but the image has a known address. */
    fun directLink(url: String): String {
        val emote = sevenTvPage.matchEntire(url)?.groupValues?.get(1)
        return when {
            emote != null -> "https://cdn.7tv.app/emote/$emote/4x.webp"
            // Android does not allow unencrypted connections
            else -> url.replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
        }
    }

    /** Downloads the image, or the preview image if the link leads to a page. */
    fun open(url: String): InputStream {
        val connection = connect(URL(directLink(url)))
        if (connection.contentType?.startsWith("text/html", ignoreCase = true) != true)
            return connection.getInputStream()
        val page = connection.getInputStream().use { it.readAtMost(MAX_PAGE_SIZE) }
        val image = findPreviewImage(String(page)) ?: throw IOException("Page without an image")
        val address = directLink(image.resolvedAgainst(connection.url))
        return connect(URL(address)).getInputStream()
    }

    private fun String.resolvedAgainst(page: URL): String {
        val address = URL(page, this)
        if (address.protocol !in listOf("http", "https")) throw IOException("Unsupported link")
        return address.toString()
    }

    internal fun findPreviewImage(html: String): String? = metaTag.findAll(html)
        .map { it.value }
        .filter { imageProperty.containsMatchIn(it) }
        .mapNotNull { tag -> content.find(tag)?.run { groupValues[1] + groupValues[2] } }
        .firstOrNull { it.isNotBlank() }
        ?.trim()?.replace("&amp;", "&")

    /** Images are imported one after another, so a server must not block the others forever. */
    private fun connect(url: URL): URLConnection = url.openConnection().apply {
        connectTimeout = TIMEOUT
        readTimeout = TIMEOUT
    }

    private fun InputStream.readAtMost(limit: Int): ByteArray {
        val result = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (result.size() < limit) {
            val count = read(buffer)
            if (count == -1) break
            result.write(buffer, 0, count)
        }
        return result.toByteArray()
    }
}
